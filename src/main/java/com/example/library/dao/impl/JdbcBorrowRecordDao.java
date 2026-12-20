package com.example.library.dao.impl;

import com.example.library.dao.BorrowRecordDao;
import com.example.library.dto.BorrowRecordRow;
import com.example.library.entity.BorrowRecord;
import com.example.library.exception.DataAccessException;
import com.example.library.util.DBUtil;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public final class JdbcBorrowRecordDao implements BorrowRecordDao {
    private static final String INSERT_SQL =
            "INSERT INTO borrow_records (user_id, book_id, borrowed_at, due_date, returned_at) VALUES (?, ?, ?, ?, ?)";
    private static final String FIND_BOOK_ID_SQL = "SELECT book_id FROM borrow_records WHERE id = ?";
    private static final String FIND_RECORD_SQL =
            "SELECT id, user_id, book_id, borrowed_at, due_date, returned_at FROM borrow_records WHERE id = ?";
    private static final String LOCK_RECORD_SQL =
            "SELECT id, user_id, book_id, borrowed_at, due_date, returned_at "
                    + "FROM borrow_records WHERE id = ? FOR UPDATE";
    private static final String MARK_RETURNED_SQL =
            "UPDATE borrow_records SET returned_at = ?, reminder = NULL WHERE id = ? AND returned_at IS NULL";
    private static final String UPDATE_DUE_DATE_SQL =
            "UPDATE borrow_records SET due_date = ?, reminder = NULL WHERE id = ? AND returned_at IS NULL";
    private static final String ARCHIVE_SQL =
            "INSERT INTO borrow_record_archive "
                    + "(record_id, user_id, book_id, borrowed_at, due_date, returned_at, deleted_at) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?)";
    private static final String DELETE_RETURNED_SQL =
            "DELETE FROM borrow_records WHERE id = ? AND returned_at IS NOT NULL";
    private static final String SELECT_COLUMNS =
            "SELECT r.id, r.user_id, r.book_id, u.username, b.title AS book_title, b.author AS book_author, "
                    + "r.borrowed_at, r.due_date, r.returned_at, r.reminder ";
    private static final String FROM_JOIN =
            "FROM borrow_records r "
                    + "JOIN users u ON u.id = r.user_id "
                    + "JOIN books b ON b.id = r.book_id ";
    private static final String ORDER_BY = " ORDER BY r.borrowed_at DESC, r.id DESC";
    private static final String FIND_ROW_BY_ID_SQL = SELECT_COLUMNS + FROM_JOIN + "WHERE r.id = ?";

    @Override
    public int setReminder(long recordId, String message, LocalDate today) {
        // 在 UPDATE 中重新校验状态，防止另一位管理员已经办理归还或延期。
        String sql = "UPDATE borrow_records SET reminder=? WHERE id=? AND returned_at IS NULL AND due_date < ?";
        try (Connection conn = DBUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, message);
            ps.setLong(2, recordId);
            ps.setObject(3, today);
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException("保存催还留言失败", e);
        }
    }

    @Override
    public int insert(Connection conn, BorrowRecord record) {
        try (PreparedStatement ps = conn.prepareStatement(INSERT_SQL, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, record.getUserId());
            ps.setLong(2, record.getBookId());
            ps.setTimestamp(3, Timestamp.valueOf(record.getBorrowedAt()));
            ps.setDate(4, Date.valueOf(record.getDueDate()));
            if (record.getReturnedAt() == null) {
                ps.setNull(5, java.sql.Types.TIMESTAMP);
            } else {
                ps.setTimestamp(5, Timestamp.valueOf(record.getReturnedAt()));
            }
            int rows = ps.executeUpdate();
            if (rows == 1) {
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        record.setId(keys.getLong(1));
                    }
                }
            }
            return rows;
        } catch (SQLException e) {
            throw new DataAccessException("写入借阅记录失败", e);
        }
    }

    @Override
    public Long findBookId(Connection conn, long recordId) {
        try (PreparedStatement ps = conn.prepareStatement(FIND_BOOK_ID_SQL)) {
            ps.setLong(1, recordId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return rs.getLong("book_id");
            }
        } catch (SQLException e) {
            throw new DataAccessException("查询借阅记录失败", e);
        }
    }

    @Override
    public int markReturned(Connection conn, long recordId, LocalDateTime now) {
        try (PreparedStatement ps = conn.prepareStatement(MARK_RETURNED_SQL)) {
            ps.setTimestamp(1, Timestamp.valueOf(now));
            ps.setLong(2, recordId);
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException("标记归还失败", e);
        }
    }

    @Override
    public BorrowRecord findById(Connection conn, long recordId) {
        try (PreparedStatement ps = conn.prepareStatement(FIND_RECORD_SQL)) {
            ps.setLong(1, recordId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? readRecord(rs) : null;
            }
        } catch (SQLException e) {
            throw new DataAccessException("查询借阅记录失败", e);
        }
    }

    @Override
    public BorrowRecord lockById(Connection conn, long recordId) {
        try (PreparedStatement ps = conn.prepareStatement(LOCK_RECORD_SQL)) {
            ps.setLong(1, recordId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? readRecord(rs) : null;
            }
        } catch (SQLException e) {
            throw new DataAccessException("锁定借阅记录失败", e);
        }
    }

    @Override
    public int updateDueDate(Connection conn, long recordId, LocalDate dueDate) {
        try (PreparedStatement ps = conn.prepareStatement(UPDATE_DUE_DATE_SQL)) {
            ps.setDate(1, Date.valueOf(dueDate));
            ps.setLong(2, recordId);
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException("修改应还日期失败", e);
        }
    }

    @Override
    public int archive(Connection conn, BorrowRecord record, LocalDateTime deletedAt) {
        try (PreparedStatement ps = conn.prepareStatement(ARCHIVE_SQL)) {
            ps.setLong(1, record.getId());
            ps.setLong(2, record.getUserId());
            ps.setLong(3, record.getBookId());
            ps.setTimestamp(4, Timestamp.valueOf(record.getBorrowedAt()));
            ps.setDate(5, Date.valueOf(record.getDueDate()));
            ps.setTimestamp(6, Timestamp.valueOf(record.getReturnedAt()));
            ps.setTimestamp(7, Timestamp.valueOf(deletedAt));
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException("归档借阅记录失败", e);
        }
    }

    @Override
    public int deleteReturned(Connection conn, long recordId) {
        try (PreparedStatement ps = conn.prepareStatement(DELETE_RETURNED_SQL)) {
            ps.setLong(1, recordId);
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException("删除借阅记录失败", e);
        }
    }

    @Override
    public BorrowRecordRow findRowById(long recordId) {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(FIND_ROW_BY_ID_SQL)) {
            ps.setLong(1, recordId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        } catch (SQLException e) {
            throw new DataAccessException("查询借阅记录失败", e);
        }
    }

    @Override
    public long countForReader(long userId, String keyword, String status, LocalDate today) {
        QuerySpec query = buildQuery(userId, false, keyword, status, today);
        String sql = "SELECT COUNT(*) " + FROM_JOIN + query.where;
        return count(sql, query.params);
    }

    @Override
    public List<BorrowRecordRow> findPageForReader(long userId, String keyword, String status, LocalDate today,
                                                   long offset, int limit) {
        QuerySpec query = buildQuery(userId, false, keyword, status, today);
        return page(query, offset, limit);
    }

    @Override
    public long countForAdmin(String keyword, String status, LocalDate today) {
        QuerySpec query = buildQuery(null, true, keyword, status, today);
        String sql = "SELECT COUNT(*) " + FROM_JOIN + query.where;
        return count(sql, query.params);
    }

    @Override
    public List<BorrowRecordRow> findPageForAdmin(String keyword, String status, LocalDate today,
                                                  long offset, int limit) {
        QuerySpec query = buildQuery(null, true, keyword, status, today);
        return page(query, offset, limit);
    }

    private long count(String sql, List<Object> params) {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bind(ps, params, 1);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        } catch (SQLException e) {
            throw new DataAccessException("统计借阅记录失败", e);
        }
    }

    private List<BorrowRecordRow> page(QuerySpec query, long offset, int limit) {
        String sql = SELECT_COLUMNS + FROM_JOIN + query.where + ORDER_BY + " LIMIT ? OFFSET ?";
        List<BorrowRecordRow> rows = new ArrayList<>();
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            int next = bind(ps, query.params, 1);
            ps.setInt(next, limit);
            ps.setLong(next + 1, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(mapRow(rs));
                }
            }
            return rows;
        } catch (SQLException e) {
            throw new DataAccessException("查询借阅记录失败", e);
        }
    }

    /**
     * 生成 COUNT 与 LIMIT/OFFSET 共用的 WHERE 与参数，保证总数与单页使用完全相同的条件和权限范围。
     * reader 只按自身 userId 限定并按书名搜索；管理员可查全部，关键词匹配读者名或书名。
     */
    private static QuerySpec buildQuery(Long userId, boolean adminScope, String keyword, String status, LocalDate today) {
        StringBuilder where = new StringBuilder("WHERE 1 = 1 ");
        List<Object> params = new ArrayList<>();
        if (userId != null) {
            where.append("AND r.user_id = ? ");
            params.add(userId);
        }
        String trimmedKeyword = keyword == null ? "" : keyword;
        if (!trimmedKeyword.isEmpty()) {
            String pattern = "%" + escapeLike(trimmedKeyword) + "%";
            if (adminScope) {
                where.append("AND (u.username LIKE ? ESCAPE '!' OR b.title LIKE ? ESCAPE '!') ");
                params.add(pattern);
                params.add(pattern);
            } else {
                where.append("AND b.title LIKE ? ESCAPE '!' ");
                params.add(pattern);
            }
        }
        switch (status == null ? "all" : status) {
            case "returned":
                where.append("AND r.returned_at IS NOT NULL ");
                break;
            case "active":
                where.append("AND r.returned_at IS NULL AND r.due_date >= ? ");
                params.add(Date.valueOf(today));
                break;
            case "overdue":
                where.append("AND r.returned_at IS NULL AND r.due_date < ? ");
                params.add(Date.valueOf(today));
                break;
            case "all":
                break;
            default:
                throw new IllegalArgumentException("未知状态筛选：" + status);
        }
        return new QuerySpec(where.toString(), params);
    }

    /** 顺序必须是先转义转义符本身，再转义 % 和 _，保证用户输入按字面匹配。 */
    static String escapeLike(String keyword) {
        return keyword.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private static int bind(PreparedStatement ps, List<Object> params, int start) throws SQLException {
        int index = start;
        for (Object param : params) {
            if (param instanceof LocalDate date) {
                ps.setDate(index, Date.valueOf(date));
            } else {
                ps.setObject(index, param);
            }
            index++;
        }
        return index;
    }

    private static BorrowRecord readRecord(ResultSet rs) throws SQLException {
        BorrowRecord record = new BorrowRecord(
                rs.getLong("user_id"),
                rs.getLong("book_id"),
                toLocalDateTime(rs.getTimestamp("borrowed_at")),
                toLocalDate(rs.getDate("due_date")),
                toLocalDateTime(rs.getTimestamp("returned_at")));
        record.setId(rs.getLong("id"));
        return record;
    }

    private static BorrowRecordRow mapRow(ResultSet rs) throws SQLException {
        return new BorrowRecordRow(
                rs.getLong("id"),
                rs.getLong("user_id"),
                rs.getLong("book_id"),
                rs.getString("username"),
                rs.getString("book_title"),
                rs.getString("book_author"),
                toLocalDateTime(rs.getTimestamp("borrowed_at")),
                toLocalDate(rs.getDate("due_date")),
                toLocalDateTime(rs.getTimestamp("returned_at")), rs.getString("reminder"));
    }

    private static LocalDateTime toLocalDateTime(Timestamp value) {
        return value == null ? null : value.toLocalDateTime();
    }

    private static LocalDate toLocalDate(Date value) {
        return value == null ? null : value.toLocalDate();
    }

    private static final class QuerySpec {
        final String where;
        final List<Object> params;

        QuerySpec(String where, List<Object> params) {
            this.where = where;
            this.params = params;
        }
    }
}
