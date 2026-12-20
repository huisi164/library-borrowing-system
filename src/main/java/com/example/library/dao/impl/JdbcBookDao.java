package com.example.library.dao.impl;

import com.example.library.dao.BookDao;
import com.example.library.dto.BookPage;
import com.example.library.entity.Book;
import com.example.library.entity.BookStock;
import com.example.library.exception.NotFoundException;
import com.example.library.entity.Publication;
import com.example.library.exception.DataAccessException;
import com.example.library.exception.ValidationException;
import com.example.library.util.DBUtil;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * 图书与库存的 JDBC 实现。
 * 库存三方法使用传入的事务连接，由 C 的 Service 负责提交、回滚与关闭；查询与维护方法自己申请并关闭连接。
 */
public final class JdbcBookDao implements BookDao {
    private static final String COLUMNS = "b.id, title, author, total_copies, available_copies, is_active, "
            + "isbn, publisher, published_on, min_score, category_id, c.name AS category_name, b.cover_jpeg IS NOT NULL AS has_cover";
    private static final String SOURCE = " FROM books b LEFT JOIN categories c ON c.id = b.category_id";
    private static final String FIND_BY_ID = "SELECT " + COLUMNS + SOURCE + " WHERE b.id = ?";
    private static final String LOCK_BY_ID = "SELECT id FROM books WHERE id = ? FOR UPDATE";
    private static final String DECREMENT_AVAILABLE =
            "UPDATE books SET available_copies = available_copies - 1 "
                    + "WHERE id = ? AND is_active = 1 AND min_score > 0 AND available_copies > 0";
    private static final String INCREMENT_AVAILABLE =
            "UPDATE books SET available_copies = available_copies + 1 "
                    + "WHERE id = ? AND available_copies < total_copies";
    private static final String SEARCH_ACTIVE_HEAD =
            "SELECT " + COLUMNS + SOURCE + " WHERE is_active = 1";
    private static final String SEARCH_ALL_HEAD = "SELECT " + COLUMNS + SOURCE + " WHERE 1 = 1";
    private static final String KEYWORD_FILTER =
            " AND (title LIKE ? ESCAPE '!' OR author LIKE ? ESCAPE '!' "
                    + "OR publisher LIKE ? ESCAPE '!' OR isbn LIKE ? ESCAPE '!')";
    private static final String ORDER_TAIL = " ORDER BY b.id DESC";
    private static final String INSERT =
            "INSERT INTO books (title, author, total_copies, available_copies, is_active, category_id, cover_jpeg, isbn, publisher, published_on, min_score) "
                    + "VALUES (?, ?, ?, ?, 1, ?, ?, ?, ?, ?, ?)";
    private static final String UPDATE_META = "UPDATE books SET title = ?, author = ?, category_id = ?";
    private static final String DEACTIVATE = "UPDATE books SET is_active = 0 WHERE id = ? AND is_active = 1";
    private static final String COUNT_BORROW_HISTORY =
            "SELECT (SELECT COUNT(*) FROM borrow_records WHERE book_id = ?) "
                    + "+ (SELECT COUNT(*) FROM borrow_record_archive WHERE book_id = ?) "
                    + "+ (SELECT COUNT(*) FROM pickup_holds WHERE book_id = ?)";
    private static final String DELETE_BY_ID = "DELETE FROM books WHERE id = ?";

    @Override
    public Book findById(long bookId) {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(FIND_BY_ID)) {
            ps.setLong(1, bookId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return readBook(rs);
            }
        } catch (SQLException e) {
            throw new DataAccessException("查询图书失败", e);
        }
    }

    @Override
    public byte[] findCover(long bookId, boolean activeOnly) {
        String sql = "SELECT cover_jpeg FROM books WHERE id = ?" + (activeOnly ? " AND is_active = 1" : "");
        try (Connection conn = DBUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, bookId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getBytes(1) : null;
            }
        } catch (SQLException e) {
            throw new DataAccessException("读取封面失败", e);
        }
    }

    @Override
    public boolean lockById(Connection conn, long bookId) {
        try (PreparedStatement ps = conn.prepareStatement(LOCK_BY_ID)) {
            ps.setLong(1, bookId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new DataAccessException("锁定图书失败", e);
        }
    }

    @Override
    public int decrementAvailable(Connection conn, long bookId) {
        try (PreparedStatement ps = conn.prepareStatement(DECREMENT_AVAILABLE)) {
            ps.setLong(1, bookId);
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException("扣减库存失败", e);
        }
    }

    @Override
    public int incrementAvailable(Connection conn, long bookId) {
        try (PreparedStatement ps = conn.prepareStatement(INCREMENT_AVAILABLE)) {
            ps.setLong(1, bookId);
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException("恢复库存失败", e);
        }
    }

    @Override
    public List<Book> searchActive(String keyword) {
        return search(SEARCH_ACTIVE_HEAD, keyword);
    }

    @Override
    public List<Book> searchAll(String keyword) {
        return search(SEARCH_ALL_HEAD, keyword);
    }

    @Override
    public int insert(Book book, byte[] coverJpeg) {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(INSERT)) {
            ps.setString(1, book.getTitle());
            ps.setString(2, book.getAuthor());
            ps.setInt(3, book.getTotalCopies());
            ps.setInt(4, book.getTotalCopies());
            ps.setObject(5, book.getCategoryId(), java.sql.Types.BIGINT);
            ps.setBytes(6, coverJpeg);
            bindPublication(ps, 7, book.getPublication());
            return ps.executeUpdate();
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) throw new ValidationException("ISBN 已存在，请核对书目", "isbn");
            if (e.getErrorCode() == 1452) throw missingCategory();
            throw new DataAccessException("新增图书失败", e);
        }
    }

    @Override
    public int updateMeta(long bookId, String title, String author, Long categoryId, byte[] coverJpeg, boolean removeCover) {
        return updateMeta(bookId, title, author, categoryId, coverJpeg, removeCover, null);
    }

    private static void bindPublication(PreparedStatement ps, int index, Publication data) throws SQLException {
        ps.setString(index++, data.isbn());
        ps.setString(index++, data.publisher());
        ps.setObject(index++, data.publishedOn(), java.sql.Types.DATE);
        ps.setInt(index, data.minScore());
    }

    @Override
    public int updateMeta(long bookId, String title, String author, Long categoryId, byte[] coverJpeg,
                          boolean removeCover, Publication publication) {
        try (Connection conn = DBUtil.getConnection()) {
            return update(conn, bookId, title, author, categoryId, coverJpeg, removeCover, publication, null);
        } catch (SQLException e) {
            throw new DataAccessException("更新图书失败", e);
        }
    }

    @Override
    public BookStock stock(long bookId) {
        return DeskDao.transact(db -> stock(db, bookId));
    }

    private BookStock stock(DeskDao db, long id) throws SQLException {
        var row = db.one("""
                SELECT total_copies, available_copies,
                       (SELECT COUNT(*) FROM borrow_records WHERE book_id=b.id AND returned_at IS NULL) borrowed,
                       (SELECT COUNT(*) FROM pickup_holds WHERE book_id=b.id) held
                FROM books b WHERE id=?
                """, id);
        if (row == null) throw new NotFoundException("图书不存在");
        return new BookStock(((Number)row.get("total_copies")).intValue(),
                ((Number)row.get("available_copies")).intValue(),
                ((Number)row.get("borrowed")).intValue(), ((Number)row.get("held")).intValue());
    }

    @Override
    public int updateWithStock(long id, String title, String author, Long categoryId, byte[] cover,
                               boolean removeCover, Publication publication, String expected, int onsite) {
        return DeskDao.transact(db -> {
            // 柜台和预约事务也先锁这本书才能修改相关记录。锁内重读，防止旧表单覆盖新借还。
            if (!lockById(db.connection(), id)) throw new NotFoundException("图书不存在");
            BookStock next = stock(db, id).resize(expected, onsite);
            return update(db.connection(), id, title, author, categoryId, cover, removeCover, publication, next);
        });
    }

    private int update(Connection conn, long bookId, String title, String author, Long categoryId,
                       byte[] coverJpeg, boolean removeCover, Publication publication, BookStock stock) {
        // 未操作封面时不写该列，避免覆盖其他管理员刚上传的图片。
        boolean changeCover = removeCover || coverJpeg != null;
        String extra = publication == null ? "" : ", isbn = ?, publisher = ?, published_on = ?, min_score = ?";
        if (stock != null) extra += ", total_copies = ?, available_copies = ?";
        String sql = UPDATE_META + extra + (changeCover ? ", cover_jpeg = ?" : "") + " WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, title);
            ps.setString(2, author);
            ps.setObject(3, categoryId, java.sql.Types.BIGINT);
            int index = 4;
            if (publication != null) {
                bindPublication(ps, index, publication);
                index += 4;
            }
            if (stock != null) {
                ps.setInt(index++, stock.total());
                ps.setInt(index++, stock.available());
            }
            if (changeCover) ps.setBytes(index++, coverJpeg);
            ps.setLong(index, bookId);
            return ps.executeUpdate();
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) throw new ValidationException("ISBN 已存在，请核对书目", "isbn");
            if (e.getErrorCode() == 1452) throw missingCategory();
            throw new DataAccessException("更新图书失败", e);
        }
    }

    @Override
    public int deactivate(long bookId) {
        return changeShelf(bookId, DEACTIVATE);
    }

    @Override
    public int activate(long bookId) {
        return changeShelf(bookId, "UPDATE books SET is_active = 1 WHERE id = ? AND is_active = 0");
    }

    private int changeShelf(long bookId, String sql) {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, bookId);
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException("更新上架状态失败", e);
        }
    }

    @Override
    public long countBorrowHistory(long bookId) {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(COUNT_BORROW_HISTORY)) {
            ps.setLong(1, bookId);
            ps.setLong(2, bookId);
            ps.setLong(3, bookId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        } catch (SQLException e) {
            throw new DataAccessException("查询借阅历史失败", e);
        }
    }

    @Override
    public int deleteById(long bookId) {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(DELETE_BY_ID)) {
            ps.setLong(1, bookId);
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException("删除图书失败", e);
        }
    }

    @Override
    public BookPage searchPage(String keyword, boolean activeOnly, long requestedPage, Long categoryId) {
        return searchPage(keyword, activeOnly ? "on" : "", requestedPage, categoryId);
    }

    private static String matching(String keyword, String shelf, Long categoryId) {
        String head = switch (shelf) {
            case "on" -> SEARCH_ACTIVE_HEAD;
            case "off" -> SEARCH_ALL_HEAD + " AND is_active = 0";
            case "" -> SEARCH_ALL_HEAD;
            default -> throw new IllegalArgumentException("未知上架状态");
        };
        return filteredSql(head, keyword) + (categoryId == null ? "" : " AND category_id = ?");
    }

    @Override
    public BookPage searchPage(String keyword, String shelf, long requestedPage, Long categoryId) {
        String query = matching(keyword, shelf, categoryId);
        try (Connection conn = DBUtil.getConnection()) {
            // 统计和取数使用同一快照，避免并发下架时末页数据与总数不符。
            conn.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            conn.setAutoCommit(false);
            try {
                long total;
                String countSql = "SELECT COUNT(*) FROM (" + query + ") AS matching_books";
                try (PreparedStatement count = conn.prepareStatement(countSql)) {
                    bindFilters(count, keyword, categoryId);
                    try (ResultSet rows = count.executeQuery()) {
                        rows.next();
                        total = rows.getLong(1);
                    }
                }
                long pages = BookPage.pageCount(total);
                long number = Math.min(requestedPage, pages);
                long offset = (number - 1) * BookPage.SIZE;
                List<Book> books = selectBooks(conn, query, keyword, categoryId, offset);
                conn.commit();
                return new BookPage(books, total, number, pages);
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new DataAccessException("分页检索图书失败", e);
        }
    }

    /** 导出以当前筛选条件读取全部页，逐行交付，避免加载所有书目和封面。 */
    public void forEachMatching(String keyword, Long categoryId, java.util.function.Consumer<Book> consumer) {
        forEachMatching(keyword, categoryId, "", consumer);
    }

    public void forEachMatching(String keyword, Long categoryId, String shelf, java.util.function.Consumer<Book> consumer) {
        String sql = matching(keyword, shelf, categoryId) + ORDER_TAIL;
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {
            ps.setFetchSize(Integer.MIN_VALUE); // Connector/J 流式读取
            bindFilters(ps, keyword, categoryId);
            try (ResultSet rows = ps.executeQuery()) {
                while (rows.next()) consumer.accept(readBook(rows));
            }
        } catch (SQLException e) {
            throw new DataAccessException("导出图书失败", e);
        }
    }

    private List<Book> search(String head, String keyword) {
        try (Connection conn = DBUtil.getConnection()) {
            return selectBooks(conn, filteredSql(head, keyword), keyword, null, null);
        } catch (SQLException e) {
            throw new DataAccessException("检索图书失败", e);
        }
    }

    private static ValidationException missingCategory() {
        return new ValidationException("分类已不存在，请重新选择", "categoryId");
    }

    private static String filteredSql(String head, String keyword) {
        return keyword == null || keyword.isEmpty() ? head : head + KEYWORD_FILTER;
    }

    /** 返回下一个可用的 JDBC 参数序号。 */
    private static int bindFilters(PreparedStatement ps, String keyword, Long categoryId) throws SQLException {
        int index = 1;
        if (keyword != null && !keyword.isEmpty()) {
            String pattern = "%" + escapeLike(keyword) + "%";
            ps.setString(index++, pattern);
            ps.setString(index++, pattern);
            ps.setString(index++, pattern);
            String isbn = Publication.compact(keyword);
            ps.setString(index++, isbn.isEmpty() ? null : "%" + escapeLike(isbn) + "%");
        }
        if (categoryId != null) ps.setLong(index++, categoryId);
        return index;
    }

    private List<Book> selectBooks(Connection conn, String query, String keyword, Long categoryId, Long offset)
            throws SQLException {
        String sql = query + ORDER_TAIL;
        if (offset != null) {
            sql += " LIMIT ? OFFSET ?";
        }
        List<Book> books = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            int index = bindFilters(ps, keyword, categoryId);
            if (offset != null) {
                ps.setInt(index, BookPage.SIZE);
                ps.setLong(index + 1, offset);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    books.add(readBook(rs));
                }
            }
            return books;
        }
    }

    /** 先转义转义符本身，再转义 % 和 _，保证用户输入的 !、%、_ 按字面匹配。 */
    static String escapeLike(String keyword) {
        return keyword.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private static Book readBook(ResultSet rs) throws SQLException {
        return new Book(rs.getLong("id"), rs.getString("title"), rs.getString("author"),
                rs.getInt("total_copies"), rs.getInt("available_copies"), rs.getBoolean("is_active"),
                rs.getObject("category_id", Long.class), rs.getString("category_name"), rs.getBoolean("has_cover"),
                new Publication(rs.getString("isbn"), rs.getString("publisher"),
                        rs.getObject("published_on", java.time.LocalDate.class), rs.getInt("min_score")));
    }
}
