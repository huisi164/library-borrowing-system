package com.example.library.listener;

import com.example.library.util.DBUtil;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Collections;
import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;
import javax.servlet.annotation.WebListener;

@WebListener
public final class StartupListener implements ServletContextListener {
    @Override
    public void contextInitialized(ServletContextEvent event) {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            try (Connection conn = DBUtil.getConnection()) {
                event.getServletContext().log("Library DB ready: " + conn.getCatalog()
                        + ", MySQL " + conn.getMetaData().getDatabaseProductVersion());
            }
        } catch (ClassNotFoundException | SQLException | IllegalStateException e) {
            event.getServletContext().log("数据库启动检查失败", e);
            throw new IllegalStateException("数据库启动检查失败", e);
        }
    }

    @Override
    public void contextDestroyed(ServletContextEvent event) {
        com.mysql.cj.jdbc.AbandonedConnectionCleanupThread.checkedShutdown();
        for (Driver driver : Collections.list(DriverManager.getDrivers())) {
            if (driver.getClass().getClassLoader() == getClass().getClassLoader()) {
                try {
                    DriverManager.deregisterDriver(driver);
                } catch (SQLException e) {
                    event.getServletContext().log("注销 JDBC 驱动失败", e);
                }
            }
        }
    }
}
