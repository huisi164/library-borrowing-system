package com.example.library.service;

import com.example.library.dao.impl.JdbcBookImportDao;
import com.example.library.dao.impl.JdbcBookImportDao.Existing;
import com.example.library.dao.impl.JdbcCategoryDao;
import com.example.library.dto.BookImport;
import com.example.library.dto.BookImport.Input;
import com.example.library.dto.BookImport.Line;
import com.example.library.dto.BookImport.Status;
import com.example.library.entity.Category;
import com.example.library.entity.Publication;
import com.example.library.exception.BusinessException;
import com.example.library.exception.DataAccessException;
import com.example.library.exception.ValidationException;
import com.example.library.util.DBUtil;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.*;

/** 只导入新书目，任何错误都阻止整批写入。 */
public final class BookImportService {
    private final JdbcBookImportDao books = new JdbcBookImportDao();
    private final JdbcCategoryDao categories = new JdbcCategoryDao();

    private record Key(String title, String author) {
        Key {
            title = title.strip().toLowerCase(Locale.ROOT);
            author = author.strip().toLowerCase(Locale.ROOT);
        }
    }

    public BookImport preview(byte[] bytes) {
        List<Input> rows = BookExcel.read(bytes);
        List<String> codes = rows.stream().map(Input::isbn).map(Publication::compact)
                .filter(s -> !s.isEmpty()).distinct().toList();
        List<String> titles = rows.stream().map(Input::title)
                .filter(t -> !t.isBlank() && t.length() <= BookService.MAX_TITLE_LENGTH).distinct().toList();
        try (Connection conn = DBUtil.getConnection()) {
            return check(rows, categories.all(conn, false), books.existing(conn, titles, codes, false));
        } catch (SQLException e) {
            throw new DataAccessException("核对图书信息失败", e);
        }
    }

    static BookImport check(List<Input> rows, List<Category> categories, List<Existing> existing) {
        Map<String, Long> ids = new HashMap<>();
        for (Category category : categories) ids.put(category.getName(), category.getId());
        Set<String> codes = new HashSet<>();
        for (Existing book : existing) if (book.isbn() != null) codes.add(book.isbn());
        Set<Key> catalog = new HashSet<>();
        for (Existing book : existing) catalog.add(new Key(book.title(), book.author()));
        Map<Key, Integer> first = new HashMap<>();
        List<Line> result = new ArrayList<>();
        for (Input row : rows) {
            String title = row.title().strip();
            String author = row.author().strip();
            String category = row.category().strip();
            String copies = row.copies().strip();
            Long categoryId = ids.get(category);
            Publication data = Publication.DEFAULT;
            Status status = Status.ADD;
            String message = "新增";
            try {
                if (!row.error().isEmpty()) throw new ValidationException(row.error(), "file");
                BookService.requiredText(title, "书名", BookService.MAX_TITLE_LENGTH, "title");
                BookService.requiredText(author, "作者", BookService.MAX_AUTHOR_LENGTH, "author");
                copies = Integer.toString(BookService.parseTotalCopies(copies));
                if (!category.isEmpty() && categoryId == null) {
                    throw new ValidationException("找不到该分类，请先创建或留空", "category");
                }
                data = PublicationRules.parse(row.isbn(), row.publisher(), row.publishedOn(),
                        row.minScore().isBlank() ? null : row.minScore(), Publication.DEFAULT);
                Key key = new Key(title, author);
                Integer earlier = first.putIfAbsent(key, row.number());
                if (catalog.contains(key)) {
                    status = Status.SKIP;
                    message = "馆内已存在，跳过";
                } else if (earlier != null) {
                    status = Status.SKIP;
                    message = "与第 " + earlier + " 行重复，跳过";
                } else if (data.isbn() != null && !codes.add(data.isbn())) {
                    throw new ValidationException("ISBN 与馆藏或本批书目重复", "isbn");
                }
            } catch (ValidationException e) {
                status = Status.ERROR;
                message = e.getMessage();
            }
            result.add(new Line(row.number(), title, author, category, categoryId, copies, status, message, data));
        }
        return new BookImport(result);
    }

    /** 只写用户预览过的新增行。预览后若书目或分类发生冲突，回滚并请管理员重查。 */
    public void confirm(BookImport batch) {
        if (!batch.ready()) throw new BusinessException("没有可确认的批次，请重新检查文件");
        List<Line> additions = batch.lines().stream().filter(Line::add).toList();
        List<String> titles = additions.stream().map(Line::title).distinct().toList();
        try (Connection conn = DBUtil.getConnection()) {
            conn.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            conn.setAutoCommit(false);
            try {
                List<Category> current = categories.all(conn, true);
                List<Existing> found = books.existing(conn, titles,
                        additions.stream().map(l -> l.data().isbn()).filter(Objects::nonNull).toList(), true);
                verifyUnchanged(additions, current, found);
                books.insert(conn, additions);
                conn.commit();
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) throw new BusinessException("ISBN 已存在，本批未导入，请重新检查");
            throw new DataAccessException("批量导入图书失败", e);
        }
    }

    static void verifyUnchanged(List<Line> additions, List<Category> current, List<Existing> existing) {
        Set<Category> categories = new HashSet<>(current);
        Set<String> codes = new HashSet<>();
        for (Existing book : existing) if (book.isbn() != null) codes.add(book.isbn());
        Set<Key> catalog = new HashSet<>();
        for (Existing book : existing) catalog.add(new Key(book.title(), book.author()));
        for (Line line : additions) {
            String isbn = line.data().getIsbn();
            if ((line.categoryId() != null && !categories.contains(new Category(line.categoryId(), line.category())))
                    || !catalog.add(new Key(line.title(), line.author()))
                    || (isbn != null && !codes.add(isbn))) {
                throw new BusinessException("第 " + line.number() + " 行的书目、ISBN 或分类已变化，本批未导入，请重新检查文件");
            }
        }
    }
}
