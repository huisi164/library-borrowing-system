package com.example.library.dao.impl;

import com.example.library.dao.ReaderDao;
import com.example.library.dto.LoginUser;
import com.example.library.entity.Role;
import com.example.library.exception.BusinessException;
import com.example.library.exception.DataAccessException;
import com.example.library.util.DBUtil;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public final class JdbcReaderDao implements ReaderDao {
    private static final String FILTER = " FROM users JOIN readers ON user_id=id WHERE role='READER' AND username LIKE ? ESCAPE '!'";

    private static String pattern(String keyword) {
        return "%" + keyword.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }

    private static LoginUser reader(ResultSet rs) throws SQLException {
        return new LoginUser(rs.getLong("id"), rs.getString("username"), Role.READER);
    }

    @Override
    public LoginUser find(long id) {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT id,username FROM users JOIN readers ON user_id=id WHERE id=? AND role='READER'")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? reader(rs) : null;
            }
        } catch (SQLException e) {
            throw new DataAccessException("查询读者失败", e);
        }
    }

    @Override
    public long count(String keyword) {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*)" + FILTER)) {
            ps.setString(1, pattern(keyword));
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        } catch (SQLException e) {
            throw new DataAccessException("统计读者失败", e);
        }
    }

    @Override
    public List<LoginUser> page(String keyword, int size, long offset) {
        String sql = "SELECT id,username" + FILTER + " ORDER BY id DESC LIMIT ? OFFSET ?";
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, pattern(keyword));
            ps.setInt(2, size);
            ps.setLong(3, offset);
            List<LoginUser> result = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) result.add(reader(rs));
            }
            return result;
        } catch (SQLException e) {
            throw new DataAccessException("查询读者列表失败", e);
        }
    }

    private static RuntimeException writeFailure(SQLException e) {
        if (e.getErrorCode() == 1062 && e.getMessage() != null && e.getMessage().contains("uk_users_username")) {
            return new BusinessException("用户名已被使用，请换一个用户名。", e);
        }
        return new DataAccessException("保存读者失败", e);
    }

    @Override
    public void create(String username, String passwordHash) {
        String sql = "INSERT INTO users(username,password_hash,role) VALUES(?,?,'READER')";
        // 注册与管理员新增共用此事务，避免生成没有读者档案的账号。
        try (Connection conn = DBUtil.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
                 PreparedStatement profile = conn.prepareStatement("INSERT INTO readers(user_id) VALUES (?)")) {
                ps.setString(1, username);
                ps.setString(2, passwordHash);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (!keys.next()) throw new SQLException("没有取得读者编号");
                    profile.setLong(1, keys.getLong(1));
                    profile.executeUpdate();
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw writeFailure(e);
        }
    }

    @Override
    public boolean rename(long id, String username) {
        String sql = "UPDATE users SET username=? WHERE id=? AND role='READER'";
        try (Connection conn = DBUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            ps.setLong(2, id);
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            throw writeFailure(e);
        }
    }

    @Override
    public boolean delete(long id) {
        // 待取、借阅和归档表的 RESTRICT 外键同时防止并发借阅与删除互相覆盖。
        String sql = "DELETE FROM users WHERE id=? AND role='READER'";
        try (Connection conn = DBUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            return ps.executeUpdate() == 1;
        } catch (SQLException e) {
            if (e.getErrorCode() == 1451) throw new BusinessException("该读者有待领取、借阅或归档记录，无法删除。", e);
            throw new DataAccessException("删除读者失败", e);
        }
    }
}
