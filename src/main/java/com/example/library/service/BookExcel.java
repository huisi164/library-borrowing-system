package com.example.library.service;

import com.example.library.dao.impl.JdbcBookDao;
import com.example.library.dao.impl.JdbcCategoryDao;
import com.example.library.dto.BookImport.Input;
import com.example.library.entity.Book;
import com.example.library.entity.Category;
import com.example.library.exception.ValidationException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/** XLSX 文件边界。上传兼容四列和八列模板，导出使用明确的数据类型。 */
public final class BookExcel {
    public static final int MAX_BYTES = 2 * 1024 * 1024;
    public static final int MAX_ROWS = 500;
    private static final List<String> FIELDS = List.of("书名", "作者", "分类", "总册数", "ISBN", "出版社", "出版日期", "最低分");
    private static final String OPTIONS = "分类选项";
    private final JdbcBookDao books = new JdbcBookDao();

    private static ValidationException invalid(String text) {
        return new ValidationException(text, "file");
    }

    // 限制压缩包展开后的总量，避免小文件占用过多堆内存。保留 POI 自带的压缩比检查。
    private static void inspectZip(byte[] file) throws IOException {
        int entries = 0;
        long total = 0;
        byte[] buffer = new byte[8192];
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(file))) {
            for (ZipEntry item; (item = zip.getNextEntry()) != null;) {
                if (++entries > 128) throw invalid("工作簿内容过多，请将数据复制到空白模板");
                if (item.getName().toLowerCase(Locale.ROOT).endsWith("vbaproject.bin")) {
                    throw invalid("请使用不含宏的 .xlsx 文件");
                }
                for (int n; (n = zip.read(buffer)) != -1;) {
                    total += n;
                    if (total > 12L * 1024 * 1024) throw invalid("文件展开后过大，请分批导入");
                }
            }
        }
        if (entries == 0) throw invalid("文件内容无效，请上传真正的 .xlsx 工作簿");
    }

    static List<Input> read(byte[] bytes) {
        if (bytes == null || bytes.length == 0) throw invalid("请选择非空的 .xlsx 文件");
        if (bytes.length > MAX_BYTES) throw invalid("Excel 文件不能超过 2 MB");
        try {
            inspectZip(bytes);
            try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
                if (workbook.isMacroEnabled()) throw invalid("请使用不含宏的 .xlsx 文件");
                int count = workbook.getNumberOfSheets();
                boolean template = count == 2 && workbook.isSheetHidden(1)
                        && OPTIONS.equals(workbook.getSheetName(1));
                if ((count != 1 && !template) || workbook.isSheetHidden(0) || workbook.isSheetVeryHidden(0)) {
                    throw invalid("请只保留一张图书数据表，或使用下载的模板");
                }
                Sheet sheet = workbook.getSheetAt(0);
                Row header = sheet.getRow(0);
                if (header == null) throw headerError();
                int columns = hasExtra(header, 4) ? FIELDS.size() : 4;
                if (hasExtra(header, columns)) throw headerError();
                for (int i = 0; i < columns; i++) {
                    Cell cell = header.getCell(i);
                    if (cell == null || cell.getCellType() != CellType.STRING
                            || !FIELDS.get(i).equals(cell.getStringCellValue().strip())) throw headerError();
                }
                List<Input> result = new ArrayList<>();
                for (Row row : sheet) {
                    if (row.getRowNum() == 0) continue;
                    String[] values = {"", "", "", "", "", "", "", ""};
                    String error = hasExtra(row, columns) ? "存在表头以外的数据，请使用新版模板" : "";
                    for (int i = 0; i < columns; i++) {
                        try {
                            values[i] = value(row.getCell(i), i);
                        } catch (ValidationException e) {
                            if (error.isEmpty()) error = e.getMessage();
                        }
                    }
                    if (error.isEmpty() && String.join("", values).isEmpty()) continue;
                    if (result.size() == MAX_ROWS) throw invalid("单次最多 500 条书目，请拆分文件");
                    result.add(new Input(row.getRowNum() + 1, values[0], values[1], values[2], values[3], error,
                            values[4], values[5], values[6], values[7]));
                }
                if (result.isEmpty()) throw invalid("没有图书数据，请从第 2 行开始填写");
                return result;
            }
        } catch (ValidationException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw invalid("无法读取工作簿，请使用未加密、格式完整的 .xlsx 文件");
        }
    }

    private static ValidationException headerError() {
        return invalid("第 1 行应依次为书名、作者、分类、总册数，可追加 ISBN、出版社、出版日期、最低分。请使用导入模板");
    }

    private static boolean hasExtra(Row row, int columns) {
        for (Cell cell : row) {
            if (cell.getColumnIndex() < columns || cell.getCellType() == CellType.BLANK) continue;
            if (cell.getCellType() != CellType.STRING || !cell.getStringCellValue().isBlank()) return true;
        }
        return false;
    }

    private static String value(Cell cell, int column) {
        if (cell == null || cell.getCellType() == CellType.BLANK) return "";
        String field = FIELDS.get(column);
        return switch (cell.getCellType()) {
            case STRING -> {
                String text = cell.getStringCellValue().strip();
                if (text.length() > 200) throw invalid(field + "内容过长");
                yield text;
            }
            case NUMERIC -> {
                if (column == 6 && DateUtil.isCellDateFormatted(cell))
                    yield cell.getLocalDateTimeCellValue().toLocalDate().toString();
                if (DateUtil.isCellDateFormatted(cell)) throw invalid(field + "不能用日期，请检查单元格格式");
                yield BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
            }
            case FORMULA -> throw invalid(field + "含公式，请粘贴为值");
            default -> throw invalid(field + "含错误值或不支持的数据类型");
        };
    }

    public void template(OutputStream output, boolean example) throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("图书导入");
            header(sheet, FIELDS, new int[]{42, 28, 24, 16, 24, 28, 18, 14});
            CellStyle text = workbook.createCellStyle();
            text.setDataFormat(workbook.createDataFormat().getFormat("@"));
            sheet.setDefaultColumnStyle(4, text);
            DataValidationHelper helper = sheet.getDataValidationHelper();
            DataValidation quantity = helper.createValidation(helper.createIntegerConstraint(
                    DataValidationConstraint.OperatorType.BETWEEN, "1", String.valueOf(BookService.MAX_TOTAL_COPIES)),
                    new CellRangeAddressList(1, MAX_ROWS, 3, 3));
            quantity.createErrorBox("总册数有误", "请输入 1 至 10000 的整数");
            quantity.setShowErrorBox(true);
            sheet.addValidationData(quantity);
            List<Category> categories = new JdbcCategoryDao().all();
            if (!categories.isEmpty()) {
                Sheet options = workbook.createSheet(OPTIONS);
                int i = 0;
                for (Category category : categories) options.createRow(i++).createCell(0).setCellValue(category.getName());
                workbook.setSheetHidden(1, true);
                Name range = workbook.createName();
                range.setNameName("BookCategories");
                range.setRefersToFormula("'" + OPTIONS + "'!$A$1:$A$" + i);
                DataValidation list = helper.createValidation(helper.createFormulaListConstraint("BookCategories"),
                        new CellRangeAddressList(1, MAX_ROWS, 2, 2));
                list.setEmptyCellAllowed(true);
                list.setShowErrorBox(true);
                list.createErrorBox("分类不存在", "请选择下拉列表中的分类，或留空");
                sheet.addValidationData(list);
            }
            if (example) {
                String category = categories.stream().map(Category::getName).filter("文学"::equals).findFirst().orElse("");
                writeRow(sheet.createRow(1), "图书馆的清晨", "沈知夏", category, 3);
                writeRow(sheet.createRow(2), "山谷来信", "许溪", "", 2);
                writeRow(sheet.createRow(3), "夜航笔记", "苏遥", "", 1);
            }
            workbook.write(output);
        }
    }

    public void export(String rawKeyword, String rawCategory, OutputStream output) throws IOException {
        export(rawKeyword, rawCategory, "", output);
    }

    public void export(String rawKeyword, String rawCategory, String rawShelf, OutputStream output) throws IOException {
        String shelf = BookService.shelf(rawShelf);
        String keyword = BookService.normalizeKeyword(rawKeyword);
        Long categoryId = BookService.category(rawCategory);
        // 流式写入，内存只保留最近 100 行。封面列只导出有无图片。
        try (SXSSFWorkbook workbook = new SXSSFWorkbook(100)) {
            workbook.setCompressTempFiles(true);
            Sheet sheet = workbook.createSheet("图书清单");
            List<String> fields = new ArrayList<>(FIELDS.subList(0, 4));
            fields.addAll(List.of("可借册数", "状态", "图书编号", "封面"));
            fields.addAll(FIELDS.subList(4, FIELDS.size()));
            header(sheet, fields, new int[]{42, 28, 24, 16, 16, 14, 24, 12, 24, 28, 18, 14});
            books.forEachMatching(keyword, categoryId, shelf, book -> append(sheet, book));
            sheet.setAutoFilter(new CellRangeAddress(0, sheet.getLastRowNum(), 0, fields.size() - 1));
            workbook.write(output);
        }
    }

    static void append(Sheet sheet, Book book) {
        Row row = sheet.createRow(sheet.getLastRowNum() + 1);
        writeRow(row, book.getTitle(), book.getAuthor(), book.getCategoryName(), book.getTotalCopies());
        row.createCell(4).setCellValue(book.getAvailableCopies());
        row.createCell(5).setCellValue(book.isActive() ? "在架" : "已下架");
        row.createCell(6).setCellValue(Long.toString(book.getId()));
        row.createCell(7).setCellValue(book.isCoverPresent() ? "有" : "无");
        row.createCell(8).setCellValue(book.getIsbn());
        row.createCell(9).setCellValue(book.getPublisher());
        if (book.getPublishedOn() != null) row.createCell(10).setCellValue(book.getPublishedOn().toString());
        row.createCell(11).setCellValue(book.getMinScore());
    }

    private static void writeRow(Row row, String title, String author, String category, int copies) {
        row.setHeightInPoints(22);
        // 文本单元格始终按字符串写入，即使书名以等号开头也不会成为公式。
        row.createCell(0).setCellValue(title);
        row.createCell(1).setCellValue(author);
        row.createCell(2).setCellValue(category == null ? "" : category);
        row.createCell(3).setCellValue(copies);
    }

    private static void header(Sheet sheet, List<String> labels, int[] widths) {
        Workbook workbook = sheet.getWorkbook();
        CellStyle style = workbook.createCellStyle();
        style.setFillForegroundColor(IndexedColors.DARK_TEAL.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        Font font = workbook.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        Row row = sheet.createRow(0);
        row.setHeightInPoints(28);
        for (int i = 0; i < labels.size(); i++) {
            sheet.setColumnWidth(i, widths[i] * 256);
            Cell cell = row.createCell(i);
            cell.setCellValue(labels.get(i));
            cell.setCellStyle(style);
        }
        sheet.createFreezePane(0, 1);
    }
}
