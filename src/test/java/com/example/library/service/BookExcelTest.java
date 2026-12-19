package com.example.library.service;

import com.example.library.dao.impl.JdbcBookImportDao.Existing;
import com.example.library.dto.BookImport;
import com.example.library.dto.BookImport.Input;
import com.example.library.entity.Book;
import com.example.library.entity.Category;
import com.example.library.exception.BusinessException;
import com.example.library.exception.ValidationException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.function.Consumer;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BookExcelTest {
    private static final Category FICTION = new Category(2, "科幻");

    private static byte[] workbook(Consumer<Sheet> fill) throws IOException {
        try (XSSFWorkbook book = new XSSFWorkbook()) {
            Sheet sheet = book.createSheet("图书导入");
            Row header = sheet.createRow(0);
            int column = 0;
            for (String label : List.of("书名", "作者", "分类", "总册数")) header.createCell(column++).setCellValue(label);
            fill.accept(sheet);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            book.write(bytes);
            return bytes.toByteArray();
        }
    }

    private static Row sample(Sheet sheet, int i) {
        Row row = sheet.createRow(i);
        row.createCell(0).setCellValue(" 测试书 " + i + " ");
        row.createCell(1).setCellValue("作者");
        row.createCell(2).setCellValue("科幻");
        row.createCell(3).setCellValue(3);
        return row;
    }

    @Test
    void readsChineseAndKeepsPhysicalRowNumbers() throws IOException {
        List<Input> rows = BookExcel.read(workbook(s -> {
            s.createRow(1);
            sample(s, 2);
            sample(s, 5).getCell(3).setCellValue(" 0002 ");
        }));
        BookImport batch = BookImportService.check(rows, List.of(FICTION), List.of());
        assertTrue(batch.ready());
        assertEquals(5, batch.copies());
        assertEquals(6, batch.lines().get(1).number());
        assertEquals("测试书 2", batch.lines().get(0).title());
        assertEquals(2L, batch.lines().get(0).categoryId());
    }

    @Test
    void rejectsWrongHeaderEmptyCorruptOrOversizeWorkbook() throws IOException {
        for (byte[] bad : List.of(new byte[0], new byte[]{1, 2, 3}, new byte[BookExcel.MAX_BYTES + 1],
                workbook(s -> {}), workbook(s -> s.getRow(0).getCell(1).setCellValue("作者编号")),
                workbook(s -> s.getWorkbook().createSheet("其他数据")))) {
            assertThrows(ValidationException.class, () -> BookExcel.read(bad));
        }
    }

    @Test
    void marksFormulaAndUnsupportedColumnsWithCorrectRow() throws IOException {
        List<Input> rows = BookExcel.read(workbook(s -> {
            sample(s, 1).getCell(3).setCellFormula("1+1");
            sample(s, 2).createCell(4).setCellValue("额外信息");
            sample(s, 3).getCell(3).setCellValue(1.2);
            sample(s, 4);
        }));
        BookImport batch = BookImportService.check(rows, List.of(FICTION), List.of());
        assertFalse(batch.ready());
        assertEquals(3, batch.errors());
        assertTrue(batch.lines().get(0).message().contains("公式"));
        assertEquals(1, batch.additions());
        assertThrows(BusinessException.class, () -> new BookImportService().confirm(batch));
    }

    @Test
    void rejectsMoreThanFiveHundredRows() throws IOException {
        byte[] data = workbook(s -> {
            for (int i = 1; i <= 501; i++) sample(s, i);
        });
        assertThrows(ValidationException.class, () -> BookExcel.read(data));
    }

    @Test
    void skipsFileAndCatalogDuplicatesButAllowsDifferentAuthors() {
        BookImport batch = BookImportService.check(List.of(
                new Input(2, "JAVA", "甲", "", "3", ""),
                new Input(3, "Java", "乙", "", "2", ""),
                new Input(4, " java ", "乙", "", "9", "")),
                List.of(), List.of(new Existing("Java", "甲")));
        assertTrue(batch.ready());
        assertEquals(2, batch.skipped());
        assertEquals(2, batch.copies());
        assertTrue(batch.lines().get(2).message().contains("3"));
        assertNull(batch.lines().get(1).categoryId());
    }

    @Test
    void allDuplicatesHaveNoConfirmableAction() {
        BookImport batch = BookImportService.check(List.of(new Input(2, "书", "人", "", "1", "")),
                List.of(), List.of(new Existing("书", "人")));
        assertFalse(batch.ready());
        assertEquals(1, batch.skipped());
    }

    @Test
    void validatesNamesCategoriesAndCopies() {
        BookImport batch = BookImportService.check(List.of(
                new Input(2, "　", "甲", "", "1", ""),
                new Input(3, "书", "甲".repeat(101), "", "1", ""),
                new Input(4, "书", "甲", "缺失", "1", ""),
                new Input(5, "书", "甲", "", "0", ""),
                new Input(6, "书", "乙", "", "10001", ""),
                new Input(7, "书", "丙", "", "10000", "")), List.of(), List.of());
        assertEquals(5, batch.errors());
        assertEquals(1, batch.additions());
        assertFalse(batch.ready());
    }

    @Test
    void staleCategoryOrNewDuplicateStopsConfirmation() {
        var lines = BookImportService.check(List.of(new Input(6, "书", "甲", "科幻", "1", "")),
                List.of(FICTION), List.of()).lines();
        assertDoesNotThrow(() -> BookImportService.verifyUnchanged(lines, List.of(FICTION), List.of()));
        assertThrows(BusinessException.class, () -> BookImportService.verifyUnchanged(lines,
                List.of(new Category(2, "历史")), List.of()));
        assertThrows(BusinessException.class, () -> BookImportService.verifyUnchanged(lines,
                List.of(FICTION), List.of(new Existing("书", "甲"))));
    }

    @Test
    void exportKeepsTextAsTextAndInventoryNumeric() throws IOException {
        byte[] data = workbook(s -> BookExcel.append(s, new Book(Long.MAX_VALUE, "=1+1", "作者",
                3, 2, false, null, null, true)));
        try (XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(data))) {
            Row row = book.getSheetAt(0).getRow(1);
            assertEquals(CellType.STRING, row.getCell(0).getCellType());
            assertEquals("=1+1", row.getCell(0).getStringCellValue());
            assertEquals(3, row.getCell(3).getNumericCellValue());
            assertEquals(2, row.getCell(4).getNumericCellValue());
            assertEquals("已下架", row.getCell(5).getStringCellValue());
            assertEquals(Long.toString(Long.MAX_VALUE), row.getCell(6).getStringCellValue());
            assertEquals("有", row.getCell(7).getStringCellValue());
        }
    }
}
