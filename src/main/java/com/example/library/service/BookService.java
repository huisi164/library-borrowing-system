package com.example.library.service;

import com.example.library.dao.BookDao;
import com.example.library.dao.impl.JdbcBookDao;
import com.example.library.dto.BookForm;
import com.example.library.dto.BookPage;
import com.example.library.entity.Book;
import com.example.library.entity.BookStock;
import com.example.library.entity.Publication;
import com.example.library.entity.Role;
import com.example.library.exception.BusinessException;
import com.example.library.exception.DataAccessException;
import com.example.library.exception.NotFoundException;
import com.example.library.exception.ValidationException;
import java.util.List;

/**
 * 图书管理与检索的业务规则。管理员调整在馆数量，待取和借阅状态由柜台事务维护。
 */
public final class BookService {
    public static final int MAX_KEYWORD_LENGTH = 100;
    public static final int MAX_TITLE_LENGTH = 200;
    public static final int MAX_AUTHOR_LENGTH = 100;
    public static final int MAX_TOTAL_COPIES = 10_000;

    public static final String MSG_BOOK_NOT_FOUND = "图书不存在";
    public static final String MSG_ALREADY_INACTIVE = "该图书已下架，无需重复操作";
    public static final String MSG_HAS_BORROW_HISTORY = "该书存在待取或借阅记录，无法删除，可改为下架";
    public static final String MSG_DEACTIVATE_CONFLICT = "操作冲突，请刷新后重试";

    private final BookDao bookDao;

    public BookService() {
        this(new JdbcBookDao());
    }

    public BookService(BookDao bookDao) {
        this.bookDao = bookDao;
    }

    public List<Book> searchForReader(String rawKeyword) {
        return bookDao.searchActive(normalizeKeyword(rawKeyword));
    }

    public List<Book> searchForAdmin(String rawKeyword) {
        return bookDao.searchAll(normalizeKeyword(rawKeyword));
    }

    public BookPage searchForReader(String keyword, String page) {
        return searchForReader(keyword, page, null);
    }

    public BookPage searchForReader(String keyword, String page, String categoryId) {
        return bookDao.searchPage(normalizeKeyword(keyword), true, parsePage(page), category(categoryId));
    }

    public BookPage searchForAdmin(String keyword, String page) {
        return searchForAdmin(keyword, page, null);
    }

    public BookPage searchForAdmin(String keyword, String page, String categoryId) {
        return bookDao.searchPage(normalizeKeyword(keyword), false, parsePage(page), category(categoryId));
    }

    public BookPage searchForAdmin(String keyword, String page, String categoryId, String shelf) {
        return bookDao.searchPage(normalizeKeyword(keyword), shelf(shelf), parsePage(page), category(categoryId));
    }

    static String shelf(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        if ("on".equals(raw) || "off".equals(raw)) return raw;
        throw new ValidationException("请选择有效的上架状态", "shelf");
    }

    private static Publication publication(BookForm form, Publication original) {
        return PublicationRules.parse(form.getIsbn(), form.getPublisher(), form.getPublishedOn(),
                form.getMinScore(), original);
    }

    static Long category(String raw) {
        return raw == null || raw.isEmpty() ? null : CatalogService.positive(raw, "分类编号");
    }

    static long parsePage(String page) {
        if (page == null) {
            return 1;
        }
        if (page.matches("[0-9]+")) {
            try {
                long number = Long.parseLong(page);
                if (number > 0) {
                    return number;
                }
            } catch (NumberFormatException e) {
                throw new ValidationException("页码过大", "page");
            }
        }
        throw new ValidationException("页码必须是正整数", "page");
    }

    public Book requireBook(long bookId) {
        Book book = bookDao.findById(bookId);
        if (book == null) {
            throw new NotFoundException(MSG_BOOK_NOT_FOUND);
        }
        return book;
    }

    public byte[] cover(long id, Role role) {
        return bookDao.findCover(id, role != Role.ADMIN);
    }

    public void create(BookForm form) {
        String title = requiredText(form.getTitle(), "书名", MAX_TITLE_LENGTH, "title");
        String author = requiredText(form.getAuthor(), "作者", MAX_AUTHOR_LENGTH, "author");
        int totalCopies = parseTotalCopies(form.getTotalCopies());
        int inserted = bookDao.insert(new Book(0, title, author, totalCopies, totalCopies, true,
                category(form.getCategoryId()), null, false, publication(form, Publication.DEFAULT)),
                BookCover.normalize(form.getCoverUpload()));
        if (inserted != 1) {
            throw new DataAccessException("新增图书失败");
        }
    }

    public BookStock stock(long id) {
        return bookDao.stock(id);
    }

    public void update(long bookId, BookForm form) {
        Book original = requireBook(bookId);
        String title = requiredText(form.getTitle(), "书名", MAX_TITLE_LENGTH, "title");
        String author = requiredText(form.getAuthor(), "作者", MAX_AUTHOR_LENGTH, "author");
        // 连接配置为 useAffectedRows=false：原值保存同样返回 1，返回 0 只可能是记录已不存在。
        Long categoryId = form.getCategoryId() == null ? original.getCategoryId() : category(form.getCategoryId());
        if (form.isRemoveCover() && form.getCoverUpload() != null) {
            throw new ValidationException("请在上传新封面和移除原封面中选择一项", "cover");
        }
        byte[] jpeg = BookCover.normalize(form.getCoverUpload());
        Publication data = publication(form, original.getPublication());
        String onsite = form.getOnsiteCopies();
        int rows;
        if (onsite == null && form.getStockSnapshot() == null) {
            // 旧版和仅上传封面的表单不提交在馆数量，不能据此改动库存。
            rows = bookDao.updateMeta(bookId, title, author, categoryId, jpeg, form.isRemoveCover(), data);
        } else {
            if (onsite == null || !onsite.matches("[0-9]{1,5}")) {
                throw new ValidationException("在馆册数须为 0 至 10000 的整数。", "onsiteCopies");
            }
            rows = bookDao.updateWithStock(bookId, title, author, categoryId, jpeg, form.isRemoveCover(),
                    data, form.getStockSnapshot(), Integer.parseInt(onsite));
        }
        if (rows != 1) throw new NotFoundException(MSG_BOOK_NOT_FOUND);
    }

    public void activate(long bookId) {
        if (bookDao.activate(bookId) != 1) {
            if (requireBook(bookId).isActive()) throw new BusinessException("该图书已在架，无需重复操作");
            throw new BusinessException(MSG_DEACTIVATE_CONFLICT);
        }
    }

    public void deactivate(long bookId) {
        Book book = requireBook(bookId);
        if (!book.isActive()) {
            throw new BusinessException(MSG_ALREADY_INACTIVE);
        }
        if (bookDao.deactivate(bookId) != 1) {
            // 影响 0 行说明状态在本次判断之后被其他请求改写，或记录刚被删除，重新查库再给提示。
            Book current = bookDao.findById(bookId);
            if (current == null) {
                throw new NotFoundException(MSG_BOOK_NOT_FOUND);
            }
            if (!current.isActive()) {
                throw new BusinessException(MSG_ALREADY_INACTIVE);
            }
            throw new BusinessException(MSG_DEACTIVATE_CONFLICT);
        }
    }

    /**
     * 物理删除图书：只允许删除没有任何借阅历史的图书。
     * 先查历史给出友好提示，再以 DELETE 兜底；并发借出触发外键 RESTRICT 时同样翻译成提示。
     */
    public void delete(long bookId) {
        requireBook(bookId);
        if (bookDao.countBorrowHistory(bookId) > 0) {
            throw new BusinessException(MSG_HAS_BORROW_HISTORY);
        }
        try {
            if (bookDao.deleteById(bookId) != 1) {
                throw new NotFoundException(MSG_BOOK_NOT_FOUND);
            }
        } catch (DataAccessException e) {
            if (isForeignKeyViolation(e)) {
                throw new BusinessException(MSG_HAS_BORROW_HISTORY);
            }
            throw e;
        }
    }

    /** MySQL 外键限制（1451）说明删除瞬间还有借阅记录指向这本图书。 */
    private static boolean isForeignKeyViolation(Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (current instanceof java.sql.SQLException sql && sql.getErrorCode() == 1451) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    static String normalizeKeyword(String rawKeyword) {
        // strip() 按 Unicode 空白处理，能去掉全角空格（U+3000），trim() 只处理码位 ≤ 0x20 的字符。
        String keyword = rawKeyword == null ? "" : rawKeyword.strip();
        if (keyword.length() > MAX_KEYWORD_LENGTH) {
            throw new ValidationException("搜索关键词不能超过 " + MAX_KEYWORD_LENGTH + " 个字符", "q");
        }
        return keyword;
    }

    static String requiredText(String raw, String label, int maxLength, String field) {
        String value = raw == null ? "" : raw.strip();
        if (value.isBlank()) {
            throw new ValidationException(label + "不能为空", field);
        }
        if (value.length() > maxLength) {
            throw new ValidationException(label + "不能超过 " + maxLength + " 个字符", field);
        }
        return value;
    }

    static int parseTotalCopies(String raw) {
        String value = raw == null ? "" : raw.strip();
        if (!value.matches("[0-9]+")) {
            throw new ValidationException("总册数必须是正整数", "totalCopies");
        }
        long parsed;
        try {
            parsed = Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw new ValidationException("总册数超出可用范围", "totalCopies");
        }
        if (parsed <= 0) {
            throw new ValidationException("总册数必须大于 0", "totalCopies");
        }
        if (parsed > MAX_TOTAL_COPIES) {
            throw new ValidationException("总册数不能超过 " + MAX_TOTAL_COPIES + " 册", "totalCopies");
        }
        return (int) parsed;
    }
}
