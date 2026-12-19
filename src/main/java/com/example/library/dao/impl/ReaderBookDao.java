package com.example.library.dao.impl;

import com.example.library.entity.Book;
import com.example.library.exception.DataAccessException;
import com.example.library.util.DBUtil;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 只读本页。过期单的删除与库存释放由借阅事务负责。 */
public final class ReaderBookDao {
    public enum State { BORROWED, WAITING }

    public Map<Long, State> states(long uid, List<Book> page) {
        if (page.isEmpty()) return Map.of();
        String marks = String.join(",", Collections.nCopies(page.size(), "?"));
        String sql = "SELECT b.id, "
                + "EXISTS(SELECT 1 FROM borrow_records r WHERE r.user_id=? AND r.book_id=b.id AND r.returned_at IS NULL), "
                + "EXISTS(SELECT 1 FROM pickup_holds h WHERE h.user_id=? AND h.book_id=b.id "
                + "AND h.expires_at > UTC_TIMESTAMP() + INTERVAL 8 HOUR) "
                + "FROM books b WHERE b.id IN (" + marks + ")";
        Map<Long, State> result = new HashMap<>();
        try (Connection conn = DBUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, uid);
            ps.setLong(2, uid);
            int index = 3;
            for (Book book : page) ps.setLong(index++, book.getId());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    if (rs.getBoolean(2)) result.put(rs.getLong(1), State.BORROWED);
                    else if (rs.getBoolean(3)) result.put(rs.getLong(1), State.WAITING);
                }
            }
            return result;
        } catch (SQLException e) {
            throw new DataAccessException("查询本人书单状态失败", e);
        }
    }
}
