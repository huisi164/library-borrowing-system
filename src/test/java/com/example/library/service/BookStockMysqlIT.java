package com.example.library.service;

import com.example.library.dao.impl.JdbcBookDao;
import com.example.library.util.DBUtil;
import java.sql.Connection;
import java.sql.Statement;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BookStockMysqlIT {
    private final JdbcBookDao books = new JdbcBookDao();

    @Test void lastCopyRollbackAndReturn() throws Exception {
        try (Connection c = DBUtil.getConnection(); Statement sql = c.createStatement()) {
            assertEquals("library_demo_db", c.getCatalog());
            sql.executeUpdate("INSERT INTO books(title,author,total_copies,available_copies) VALUES('库存测试','测试',1,1)",
                    Statement.RETURN_GENERATED_KEYS);
            long id;
            try (var keys = sql.getGeneratedKeys()) {
                assertTrue(keys.next());
                id = keys.getLong(1);
            }
            var pool = Executors.newFixedThreadPool(2);
            try {
                c.setAutoCommit(false);
                assertTrue(books.lockById(c, id));
                assertEquals(1, books.decrementAvailable(c, id));
                c.rollback();
                assertEquals(1, books.findById(id).getAvailableCopies());
                var start = new CyclicBarrier(2);
                Callable<Integer> race = () -> {
                    try (Connection other = DBUtil.getConnection()) {
                        other.setAutoCommit(false);
                        start.await(5, TimeUnit.SECONDS);
                        assertTrue(books.lockById(other, id));
                        int result = books.decrementAvailable(other, id);
                        other.commit();
                        return result;
                    }
                };
                var first = pool.submit(race);
                var second = pool.submit(race);
                assertEquals(1, first.get(10, TimeUnit.SECONDS) + second.get(10, TimeUnit.SECONDS));
                assertEquals(0, books.findById(id).getAvailableCopies());
                assertEquals(1, books.deactivate(id));
                assertEquals(1, books.incrementAvailable(c, id));
                assertEquals(0, books.incrementAvailable(c, id));
                assertEquals(0, books.decrementAvailable(c, id));
                sql.executeUpdate("UPDATE books SET is_active=1,min_score=0 WHERE id=" + id);
                assertEquals(0, books.decrementAvailable(c, id));
            } finally {
                pool.shutdownNow();
                c.rollback();
                books.deleteById(id);
            }
        }
    }
}
