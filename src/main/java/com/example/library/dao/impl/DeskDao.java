package com.example.library.dao.impl;

import com.example.library.exception.DataAccessException;
import com.example.library.util.DBUtil;
import java.sql.*;
import java.util.*;

/** 一次业务操作复用同一连接，所有用户输入只通过占位符传入。 */
public final class DeskDao {
    private final Connection connection;
    private DeskDao(Connection connection) { this.connection = connection; }

    /** 借用调用方的事务，本类不提交、回滚或关闭该连接。 */
    public static DeskDao join(Connection connection) throws SQLException {
        if (connection.getAutoCommit()) throw new SQLException("需要显式开启事务");
        return new DeskDao(connection);
    }

    /** 供库存、信誉与通知服务加入当前事务。只允许外层 transact 控制事务生命周期。 */
    public Connection connection() { return connection; }

    public interface Work<T> { T run(DeskDao db) throws SQLException; }

    public static <T> T transact(Work<T> work) {
        try (Connection c = DBUtil.getConnection()) {
            c.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            c.setAutoCommit(false);
            try {
                T result = work.run(new DeskDao(c));
                c.commit();
                return result;
            } catch (RuntimeException | SQLException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new DataAccessException("处理请求失败，请重试", e);
        }
    }

    private static void bind(PreparedStatement p, Object... args) throws SQLException {
        for (int i = 0; i < args.length; i++) p.setObject(i + 1, args[i]);
    }

    public int update(String sql, Object... args) throws SQLException {
        try (PreparedStatement p = connection.prepareStatement(sql)) {
            bind(p, args);
            return p.executeUpdate();
        }
    }

    public List<Map<String,Object>> rows(String sql, Object... args) throws SQLException {
        try (PreparedStatement p = connection.prepareStatement(sql)) {
            bind(p, args);
            try (ResultSet rs = p.executeQuery()) {
                List<Map<String,Object>> rows = new ArrayList<>();
                ResultSetMetaData meta = rs.getMetaData();
                while (rs.next()) {
                    Map<String,Object> row = new LinkedHashMap<>();
                    for (int i = 1; i <= meta.getColumnCount(); i++)
                        row.put(meta.getColumnLabel(i).toLowerCase(Locale.ROOT), rs.getObject(i));
                    rows.add(row);
                }
                return rows;
            }
        }
    }

    public Map<String,Object> one(String sql, Object... args) throws SQLException {
        var result = rows(sql, args);
        return result.isEmpty() ? null : result.get(0);
    }

    public long number(String sql, Object... args) throws SQLException {
        var row = one(sql, args);
        return row == null ? 0 : ((Number) row.values().iterator().next()).longValue();
    }
}
