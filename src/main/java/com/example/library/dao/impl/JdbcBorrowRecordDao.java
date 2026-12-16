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
    private static final String MARK_RETURNED_SQL =
            "UPDATE borrow_records SET returned_at = ? WHERE id = ? AND returned_at IS NULL";
    private static final String BASE_QUERY =
            "SELECT r.id, r.user_id, r.book_id, u.username, b.title AS book_title, b.author AS book_author, "
                    + "r.borrowed_at, r.due_date, r.returned_at "
                    + "FROM borrow_records r "
                    + "JOIN users u ON u.id = r.user_id "
                    + "JOIN books b ON b.id = r.book_id ";
    private static final String ORDER_BY = " ORDER BY r.borrowed_at DESC, r.id DESC";
    private static final String FIND_BY_USER_SQL = BASE_QUERY + "WHERE r.user_id = ?" + ORDER_BY;
    private static final String FIND_ALL_SQL = BASE_QUERY + ORDER_BY;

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
    public List<BorrowRecordRow> findByUser(long userId) {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(FIND_BY_USER_SQL)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return mapRows(rs);
            }
        } catch (SQLException e) {
            throw new DataAccessException("查询借阅记录失败", e);
        }
    }

    @Override
    public List<BorrowRecordRow> findAll() {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(FIND_ALL_SQL);
             ResultSet rs = ps.executeQuery()) {
            return mapRows(rs);
        } catch (SQLException e) {
            throw new DataAccessException("查询借阅记录失败", e);
        }
    }

    private List<BorrowRecordRow> mapRows(ResultSet rs) throws SQLException {
        List<BorrowRecordRow> rows = new ArrayList<>();
        while (rs.next()) {
            Timestamp borrowed = rs.getTimestamp("borrowed_at");
            Date due = rs.getDate("due_date");
            Timestamp returned = rs.getTimestamp("returned_at");
            rows.add(new BorrowRecordRow(
                    rs.getLong("id"),
                    rs.getLong("user_id"),
                    rs.getLong("book_id"),
                    rs.getString("username"),
                    rs.getString("book_title"),
                    rs.getString("book_author"),
                    borrowed == null ? null : borrowed.toLocalDateTime(),
                    due == null ? null : due.toLocalDate(),
                    returned == null ? null : returned.toLocalDateTime()));
        }
        return rows;
    }
}
