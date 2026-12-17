package com.example.library.dao.impl;

import com.example.library.dao.BookDao;
import com.example.library.dto.BookPage;
import com.example.library.entity.Book;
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
            + "category_id, c.name AS category_name";
    private static final String SOURCE = " FROM books b LEFT JOIN categories c ON c.id = b.category_id";
    private static final String FIND_BY_ID = "SELECT " + COLUMNS + SOURCE + " WHERE b.id = ?";
    private static final String LOCK_BY_ID = "SELECT id FROM books WHERE id = ? FOR UPDATE";
    private static final String DECREMENT_AVAILABLE =
            "UPDATE books SET available_copies = available_copies - 1 "
                    + "WHERE id = ? AND is_active = 1 AND available_copies > 0";
    private static final String INCREMENT_AVAILABLE =
            "UPDATE books SET available_copies = available_copies + 1 "
                    + "WHERE id = ? AND available_copies < total_copies";
    private static final String SEARCH_ACTIVE_HEAD =
            "SELECT " + COLUMNS + SOURCE + " WHERE is_active = 1";
    private static final String SEARCH_ALL_HEAD = "SELECT " + COLUMNS + SOURCE + " WHERE 1 = 1";
    private static final String KEYWORD_FILTER =
            " AND (title LIKE ? ESCAPE '!' OR author LIKE ? ESCAPE '!')";
    private static final String ORDER_TAIL = " ORDER BY b.id DESC";
    private static final String INSERT =
            "INSERT INTO books (title, author, total_copies, available_copies, is_active, category_id) "
                    + "VALUES (?, ?, ?, ?, 1, ?)";
    private static final String UPDATE_META = "UPDATE books SET title = ?, author = ?, category_id = ? WHERE id = ?";
    private static final String DEACTIVATE = "UPDATE books SET is_active = 0 WHERE id = ? AND is_active = 1";
    private static final String COUNT_BORROW_HISTORY =
            "SELECT (SELECT COUNT(*) FROM borrow_records WHERE book_id = ?) "
                    + "+ (SELECT COUNT(*) FROM borrow_record_archive WHERE book_id = ?)";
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
    public int insert(Book book) {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(INSERT)) {
            ps.setString(1, book.getTitle());
            ps.setString(2, book.getAuthor());
            ps.setInt(3, book.getTotalCopies());
            ps.setInt(4, book.getTotalCopies());
            ps.setObject(5, book.getCategoryId(), java.sql.Types.BIGINT);
            return ps.executeUpdate();
        } catch (SQLException e) {
            if (e.getErrorCode() == 1452) throw missingCategory();
            throw new DataAccessException("新增图书失败", e);
        }
    }

    @Override
    public int updateMeta(long bookId, String title, String author, Long categoryId) {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(UPDATE_META)) {
            ps.setString(1, title);
            ps.setString(2, author);
            ps.setObject(3, categoryId, java.sql.Types.BIGINT);
            ps.setLong(4, bookId);
            return ps.executeUpdate();
        } catch (SQLException e) {
            if (e.getErrorCode() == 1452) throw missingCategory();
            throw new DataAccessException("更新图书失败", e);
        }
    }

    @Override
    public int deactivate(long bookId) {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(DEACTIVATE)) {
            ps.setLong(1, bookId);
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException("下架图书失败", e);
        }
    }

    @Override
    public long countBorrowHistory(long bookId) {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(COUNT_BORROW_HISTORY)) {
            ps.setLong(1, bookId);
            ps.setLong(2, bookId);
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
        String head = activeOnly ? SEARCH_ACTIVE_HEAD : SEARCH_ALL_HEAD;
        String query = filteredSql(head, keyword) + (categoryId == null ? "" : " AND category_id = ?");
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
                rs.getObject("category_id", Long.class), rs.getString("category_name"));
    }
}
