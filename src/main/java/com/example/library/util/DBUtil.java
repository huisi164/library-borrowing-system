package com.example.library.util;

import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.SQLException;

public final class DBUtil {
    private static HikariDataSource pool;

    private DBUtil() {}

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("缺少环境变量 " + name);
        }
        return value;
    }

    private static synchronized HikariDataSource dataSource() {
        if (pool == null) {
            HikariDataSource source = new HikariDataSource();
            source.setJdbcUrl(required("LIBRARY_DB_URL"));
            source.setUsername(required("LIBRARY_DB_USER"));
            source.setPassword(required("LIBRARY_DB_PASSWORD"));
            source.setMinimumIdle(1);
            source.setMaximumPoolSize(10);
            pool = source;
        }
        return pool;
    }

    /** 调用方仍须关闭连接，池会在归还时恢复自动提交和事务隔离级别。 */
    public static Connection getConnection() throws SQLException {
        return dataSource().getConnection();
    }

    public static synchronized void closePool() {
        if (pool != null) pool.close();
    }
}
