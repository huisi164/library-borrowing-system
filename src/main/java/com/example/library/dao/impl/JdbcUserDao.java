package com.example.library.dao.impl;

import com.example.library.dao.UserDao;
import com.example.library.entity.Role;
import com.example.library.entity.User;
import com.example.library.exception.DataAccessException;
import com.example.library.util.DBUtil;
import java.sql.*;

public final class JdbcUserDao implements UserDao {
    @Override
    public User findByUsername(String username) {
        String sql = "SELECT id, username, password_hash, role FROM users WHERE username = ?";
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement statement = conn.prepareStatement(sql)) {
            statement.setString(1, username);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) return null;
                return new User(rows.getLong("id"), rows.getString("username"),
                        rows.getString("password_hash"), Role.valueOf(rows.getString("role")));
            }
        } catch (SQLException e) {
            throw new DataAccessException("查询用户失败", e);
        }
    }
}
