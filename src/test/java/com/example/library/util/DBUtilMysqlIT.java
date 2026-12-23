package com.example.library.util;

import com.example.library.dao.impl.DeskDao;
import com.example.library.tool.DemoDatabaseGuard;
import java.sql.Connection;
import java.util.HashSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DBUtilMysqlIT {
    @Test void reusesSessionsWithoutLeakingTransactionState() throws Exception {
        String name = UUID.randomUUID().toString();
        var sessions = new HashSet<Long>();
        int isolation;
        try (Connection c = DBUtil.getConnection()) {
            DemoDatabaseGuard.requireExpected(c);
            isolation = c.getTransactionIsolation();
        }

        // 顺序借用次数超过池容量，不要求每次都拿到上一条物理连接。
        for (int i = 0; i < 12; i++) {
            try (Connection c = DBUtil.getConnection()) {
                assertTrue(c.getAutoCommit());
                assertEquals(isolation, c.getTransactionIsolation());
                c.setTransactionIsolation(isolation == Connection.TRANSACTION_READ_COMMITTED
                        ? Connection.TRANSACTION_REPEATABLE_READ : Connection.TRANSACTION_READ_COMMITTED);
                c.setAutoCommit(false);
                var db = DeskDao.join(c);
                sessions.add(db.number("SELECT CONNECTION_ID()"));
                assertEquals(0, db.number("SELECT COUNT(*) FROM categories WHERE name=?", name));
                // 故意不提交，归还时必须回滚。
                assertEquals(1, db.update("INSERT INTO categories(name) VALUES(?)", name));
            }
        }
        assertTrue(sessions.size() < 12, "未复用 MySQL 会话");
    }
}
