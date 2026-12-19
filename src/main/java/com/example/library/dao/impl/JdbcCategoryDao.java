package com.example.library.dao.impl;

import com.example.library.entity.Category;
import com.example.library.exception.BusinessException;
import com.example.library.exception.DataAccessException;
import com.example.library.util.DBUtil;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/** 分类下拉框和管理列表共用同一份字典。 */
public final class JdbcCategoryDao {
    public List<Category> all() {
        try (Connection conn = DBUtil.getConnection()) {
            return all(conn, false);
        } catch (SQLException e) {
            throw new DataAccessException("读取分类失败", e);
        }
    }

    public List<Category> all(Connection conn, boolean lock) throws SQLException {
        String sql = "SELECT id,name FROM categories ORDER BY id DESC" + (lock ? " FOR SHARE" : "");
        try (PreparedStatement ps = conn.prepareStatement(sql); ResultSet rows = ps.executeQuery()) {
            List<Category> result = new ArrayList<>();
            while (rows.next()) result.add(new Category(rows.getLong(1), rows.getString(2)));
            return result;
        }
    }

    public void create(String name) {
        write("INSERT INTO categories(name) VALUES (?)", name);
    }

    public void rename(long id, String name) {
        write("UPDATE categories SET name=? WHERE id=?", name, id);
    }

    public void delete(long id) {
        write("DELETE FROM categories WHERE id=?", id);
    }

    private void write(String sql, Object... values) {
        try (Connection conn = DBUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) ps.setObject(i + 1, values[i]);
            if (ps.executeUpdate() != 1) throw new BusinessException("分类已不存在");
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) throw new BusinessException("分类名称已存在");
            if (e.getErrorCode() == 1451) throw new BusinessException("该分类仍有关联图书，请先修改图书分类");
            throw new DataAccessException("保存分类失败", e);
        }
    }
}
