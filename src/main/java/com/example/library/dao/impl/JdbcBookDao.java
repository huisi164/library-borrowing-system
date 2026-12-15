package com.example.library.dao.impl;

import com.example.library.dao.BookDao;
import com.example.library.entity.Book;
import com.example.library.exception.DataAccessException;
import com.example.library.util.DBUtil;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * 临时的图书库存 JDBC 实现，按 B 组员的库存 DAO 契约落地。
 * B 的 PR 合并后，如类和实现不同，以 B 的实现替换本类即可，Service 不需要改动。
 */
public final class JdbcBookDao implements BookDao {
    private static final String FIND_BY_ID =
            "SELECT id, title, author, total_copies, available_copies, is_active FROM books WHERE id = ?";
    private static final String LOCK_BY_ID = "SELECT id FROM books WHERE id = ? FOR UPDATE";
    private static final String DECREMENT_AVAILABLE =
            "UPDATE books SET available_copies = available_copies - 1 "
                    + "WHERE id = ? AND is_active = TRUE AND available_copies > 0";
    private static final String INCREMENT_AVAILABLE =
            "UPDATE books SET available_copies = available_copies + 1 "
                    + "WHERE id = ? AND available_copies < total_copies";

    @Override
    public Book findById(long bookId) {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(FIND_BY_ID)) {
            ps.setLong(1, bookId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return new Book(rs.getLong("id"), rs.getString("title"), rs.getString("author"),
                        rs.getInt("total_copies"), rs.getInt("available_copies"), rs.getBoolean("is_active"));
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
}
