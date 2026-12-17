package com.example.library.dao.impl;

import com.example.library.dto.LoanReport;
import com.example.library.exception.BusinessException;
import com.example.library.exception.DataAccessException;
import com.example.library.util.DBUtil;
import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** 借阅记录归档和删除在同一事务中，单次查询只会读到其中一份。 */
public final class JdbcReportDao {
    private static final String HISTORY = """
            (SELECT user_id,borrowed_at,returned_at,due_date FROM borrow_records
             UNION ALL
             SELECT user_id,borrowed_at,returned_at,due_date FROM borrow_record_archive) h
            """;
    private static final String COUNTS = """
            COUNT(h.user_id), COUNT(DISTINCT h.user_id),
            COUNT(CASE WHEN h.returned_at IS NULL THEN h.user_id END),
            COUNT(CASE WHEN h.returned_at IS NULL AND h.due_date < ? THEN h.user_id END)
            """;

    public LoanReport overview(LocalDate today) {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT 0,'全部借阅',NULL,NULL," + COUNTS + " FROM " + HISTORY)) {
            ps.setObject(1, today);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return read(rs);
            }
        } catch (SQLException e) {
            throw new DataAccessException("查询借阅总览失败", e);
        }
    }

    public long count() {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM loan_reports");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getLong(1);
        } catch (SQLException e) {
            throw new DataAccessException("查询报表数量失败", e);
        }
    }

    // 先分页再关联。LEFT JOIN 保留没有借阅的区间，按日期比较包含结束日全天。
    public List<LoanReport> page(LocalDate today, int size, long offset) {
        String sql = "SELECT p.id,p.name,p.start_date,p.end_date," + COUNTS
                + " FROM (SELECT * FROM loan_reports ORDER BY id DESC LIMIT ? OFFSET ?) p LEFT JOIN "
                + HISTORY + " ON DATE(h.borrowed_at) BETWEEN p.start_date AND p.end_date "
                + "GROUP BY p.id,p.name,p.start_date,p.end_date ORDER BY p.id DESC";
        try (Connection conn = DBUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, today);
            ps.setInt(2, size);
            ps.setLong(3, offset);
            List<LoanReport> result = new ArrayList<>();
            try (ResultSet rows = ps.executeQuery()) {
                while (rows.next()) result.add(read(rows));
            }
            return result;
        } catch (SQLException e) {
            throw new DataAccessException("查询统计区间失败", e);
        }
    }

    private LoanReport read(ResultSet rs) throws SQLException {
        return new LoanReport(rs.getLong(1), rs.getString(2), rs.getObject(3, LocalDate.class),
                rs.getObject(4, LocalDate.class), rs.getLong(5), rs.getLong(6), rs.getLong(7), rs.getLong(8));
    }

    public void save(Long id, String name, LocalDate start, LocalDate end) {
        String sql = id == null ? "INSERT INTO loan_reports(name,start_date,end_date) VALUES (?,?,?)"
                : "UPDATE loan_reports SET name=?,start_date=?,end_date=? WHERE id=?";
        try (Connection conn = DBUtil.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setObject(2, start);
            ps.setObject(3, end);
            if (id != null) ps.setLong(4, id);
            if (ps.executeUpdate() != 1) throw new BusinessException("该报表已不存在");
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) throw new BusinessException("报表名称已存在");
            throw new DataAccessException("保存统计区间失败", e);
        }
    }

    public void delete(long id) {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM loan_reports WHERE id=?")) {
            ps.setLong(1, id);
            if (ps.executeUpdate() != 1) throw new BusinessException("该报表已不存在");
        } catch (SQLException e) {
            throw new DataAccessException("删除统计区间失败", e);
        }
    }
}
