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
    private final CounterListener counter = new CounterListener();

    @Override
    public void contextInitialized(ServletContextEvent event) {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            try (Connection conn = DBUtil.getConnection()) {
                // 只读检查，禁止服务启动时建库、重置或重跑迁移。
                try (var check = conn.prepareStatement("""
                        SELECT u.role,r.loan_code,r.credit,r.streak,b.cover_jpeg,b.isbn,b.publisher,b.published_on,
                               b.min_score,l.renewals,l.penalized,l.credit_settled,h.expires_at,m.event_key,
                               m.hidden,m.read_at,a.record_id,c.name,p.start_date
                        FROM users u,readers r,books b,borrow_records l,pickup_holds h,messages m,
                             borrow_record_archive a,categories c,loan_reports p WHERE 1=0
                        """)) {
                    check.executeQuery().close();
                }
                event.getServletContext().log("Library DB ready: " + conn.getCatalog()
                        + ", MySQL " + conn.getMetaData().getDatabaseProductVersion());
            }
            counter.contextInitialized(event);
        } catch (ClassNotFoundException | SQLException | IllegalStateException e) {
            event.getServletContext().log("数据库启动检查失败，请检查连接、权限与 05、06 迁移状态", e);
            throw new IllegalStateException("数据库启动检查失败", e);
        }
    }

    @Override
    public void contextDestroyed(ServletContextEvent event) {
        counter.contextDestroyed(event);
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
