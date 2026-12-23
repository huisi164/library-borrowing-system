package com.example.library.dao.impl;

import com.example.library.dto.BookImport.Line;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 连接由业务层持有。预览不加锁，确认时锁定匹配范围并重新检查。 */
public final class JdbcBookImportDao {
    public record Existing(String title, String author, String isbn) {
        public Existing(String title, String author) { this(title, author, null); }
    }

    public List<Existing> existing(Connection conn, List<String> titles, List<String> codes, boolean lock) throws SQLException {
        if (titles.isEmpty() && codes.isEmpty()) return List.of();
        List<String> filters = new ArrayList<>();
        if (!titles.isEmpty()) filters.add("title IN (" + String.join(",", Collections.nCopies(titles.size(), "?")) + ")");
        if (!codes.isEmpty()) filters.add("isbn IN (" + String.join(",", Collections.nCopies(codes.size(), "?")) + ")");
        String sql = "SELECT title,author,isbn FROM books WHERE " + String.join(" OR ", filters)
                + (lock ? " FOR UPDATE" : "");
        List<Existing> result = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < titles.size(); i++) ps.setString(i + 1, titles.get(i));
            for (int i = 0; i < codes.size(); i++) ps.setString(titles.size() + i + 1, codes.get(i));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) result.add(new Existing(rs.getString(1), rs.getString(2), rs.getString(3)));
            }
        }
        return result;
    }

    public void insert(Connection conn, List<Line> lines) throws SQLException {
        String sql = "INSERT INTO books(title,author,category_id,total_copies,available_copies,is_active,isbn,publisher,published_on,min_score) "
                + "VALUES (?,?,?,?,?,1,?,?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (Line line : lines) {
                ps.setString(1, line.title());
                ps.setString(2, line.author());
                ps.setObject(3, line.categoryId(), Types.BIGINT);
                ps.setInt(4, line.quantity());
                ps.setInt(5, line.quantity());
                var data = line.data();
                ps.setString(6, data.getIsbn());
                ps.setString(7, data.getPublisher());
                ps.setObject(8, data.getPublishedOn(), Types.DATE);
                ps.setInt(9, data.getMinScore());
                ps.addBatch();
            }
            int[] results = ps.executeBatch();
            if (results.length != lines.size()) throw new SQLException("批量写入条数异常");
            for (int count : results) {
                if (count != 1 && count != Statement.SUCCESS_NO_INFO) throw new SQLException("图书写入失败");
            }
        }
    }
}
