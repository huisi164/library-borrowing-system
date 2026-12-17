package com.example.library.tool;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * 并发验收前的实际数据库保护：通过 JDBC 元数据与 SELECT DATABASE() 双重确认当前连接
 * 精确指向 library_demo_db，而不是仅检查 URL 字符串里是否包含相似子串。
 */
public final class DemoDatabaseGuard {
    public static final String EXPECTED_DATABASE = "library_demo_db";

    private DemoDatabaseGuard() {}

    public static String requireExpected(Connection conn) throws SQLException {
        String catalog = conn.getCatalog();
        if (catalog == null || !EXPECTED_DATABASE.equals(catalog)) {
            throw new IllegalStateException("实际数据库不匹配：期望 " + EXPECTED_DATABASE
                    + "，getCatalog() 返回 " + catalog + "，已停止且未执行任何写入");
        }
        String selected;
        try (Statement statement = conn.createStatement();
             ResultSet rs = statement.executeQuery("SELECT DATABASE()")) {
            selected = rs.next() ? rs.getString(1) : null;
        }
        if (selected == null || !EXPECTED_DATABASE.equals(selected)) {
            throw new IllegalStateException("实际数据库不匹配：期望 " + EXPECTED_DATABASE
                    + "，SELECT DATABASE() 返回 " + selected + "，已停止且未执行任何写入");
        }
        return selected;
    }
}
