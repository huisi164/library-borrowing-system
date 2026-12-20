package com.example.library.service;

import com.example.library.dao.impl.DeskDao;
import com.example.library.exception.BusinessException;
import com.example.library.util.DBUtil;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

/** 使用独立的九表演示库。每项使用自己的书和读者，结束后清理本批数据。 */
class CounterMysqlIT {
    private final CounterService service = new CounterService();
    private final ReaderDesk desk = new ReaderDesk();
    private long a, b, book, other;

    private long reader(DeskDao db) throws Exception {
        db.update("INSERT INTO users(username,password_hash,role) VALUES(?,'disabled','READER')", UUID.randomUUID().toString());
        long id = db.number("SELECT LAST_INSERT_ID()");
        db.update("INSERT INTO readers(user_id) VALUES(?)", id);
        return id;
    }

    private long book(DeskDao db) throws Exception {
        db.update("INSERT INTO books(title,author,total_copies,available_copies) VALUES(?, '测试',1,1)", UUID.randomUUID().toString());
        return db.number("SELECT LAST_INSERT_ID()");
    }

    @BeforeEach void setup() throws Exception {
        try (var c = DBUtil.getConnection()) {
            assertEquals("library_demo_db", c.getCatalog());
            c.setAutoCommit(false);
            var db = DeskDao.join(c);
            a = reader(db);
            b = reader(db);
            book = book(db);
            other = book(db);
            c.commit();
        }
        desk.issue(a);
        desk.issue(b);
    }

    @AfterEach void cleanup() {
        if (a == 0 || b == 0) return;
        DeskDao.transact(db -> {
            db.update("DELETE FROM pickup_holds WHERE user_id IN (?,?)", a, b);
            db.update("DELETE FROM borrow_records WHERE user_id IN (?,?)", a, b);
            db.update("DELETE FROM books WHERE id IN (?,?)", book, other);
            db.update("DELETE FROM users WHERE id IN (?,?)", a, b);
            return null;
        });
    }

    private String code(long uid) { return (String)desk.overview(uid).get("loan_code"); }
    private long stock(long id) {
        return DeskDao.transact(db -> db.number("SELECT available_copies FROM books WHERE id=?", id));
    }

    private boolean attempt(CyclicBarrier start, Runnable action) throws Exception {
        start.await(5, TimeUnit.SECONDS);
        try {
            action.run();
            return true;
        } catch (BusinessException expected) {
            return false;
        }
    }

    private void race(Runnable one, Runnable two) throws Exception {
        var start = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> attempt(start, one));
            var second = pool.submit(() -> attempt(start, two));
            assertNotEquals(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test void lastCopy() throws Exception {
        race(() -> service.apply(a, book), () -> service.apply(b, book));
        assertEquals(0, stock(book));
        assertEquals(1, service.holds(a).size()+service.holds(b).size());
    }

    @Test void lastSlot() throws Exception {
        desk.adjust(a, 1);
        race(() -> service.apply(a, book), () -> service.apply(a, other));
        assertEquals(1, stock(book)+stock(other));
        assertEquals(1, service.holds(a).size());
    }

    @Test void collectOrCancel() throws Exception {
        String code = code(a);
        long id = service.apply(a, book);
        race(() -> service.collect(code, id), () -> service.cancel(a, id));
        assertTrue(service.holds(a).isEmpty());
        assertEquals(1, stock(book)+service.current(a).size());
    }

    @Test void eligibilityAndExpiry() {
        desk.revoke(a, code(a));
        assertThrows(BusinessException.class, () -> service.apply(a, book));
        desk.issue(a);
        long id = service.apply(a, book);
        DeskDao.transact(db -> db.update("UPDATE books SET min_score=4 WHERE id=?", book));
        assertThrows(BusinessException.class, () -> service.collect(code(a), id));
        DeskDao.transact(db -> db.update("UPDATE pickup_holds SET created_at=NOW()-INTERVAL 48 HOUR,expires_at=NOW() WHERE id=?", id));
        service.scan();
        service.scan();
        assertThrows(BusinessException.class, () -> service.collect(code(a), id));
        assertTrue(service.holds(a).isEmpty());
        assertEquals(1, stock(book));
        long messages = DeskDao.transact(db -> db.number("SELECT COUNT(*) FROM messages WHERE recipient=? AND event_key=?", a, "expired:"+id));
        assertEquals(1, messages);
        assertThrows(BusinessException.class, () -> service.apply(a, book));
        DeskDao.transact(db -> db.update("UPDATE books SET min_score=0 WHERE id=?", book));
        assertThrows(BusinessException.class, () -> service.apply(a, book));
    }

    @Test void codeAndVersionChecks() throws Exception {
        String old = code(a);
        long id = service.apply(a, book);
        assertThrows(BusinessException.class, () -> service.cancel(b, id));
        assertThrows(BusinessException.class, () -> service.collect(code(b), id));
        desk.revoke(a, old);
        desk.issue(a);
        assertThrows(BusinessException.class, () -> service.collect(old, id));
        String valid = code(a);
        service.collect(valid, id);
        assertEquals(0, stock(book));
        long record = service.current(a).keySet().iterator().next();
        assertThrows(BusinessException.class, () -> service.renew(b, record, 1, 0));
        assertThrows(BusinessException.class, () -> service.renew(a, record, 8, 0));
        race(() -> service.renew(a, record, 7, 0), () -> service.renew(a, record, 7, 0));
        long length = DeskDao.transact(db -> db.number("SELECT DATEDIFF(due_date,borrowed_at) FROM borrow_records WHERE id=?", record));
        assertEquals(21, length);
        assertThrows(BusinessException.class, () -> service.giveBack(null, record));
        assertThrows(BusinessException.class, () -> service.giveBack(code(b), record));
        DeskDao.transact(db -> db.update("UPDATE books SET is_active=0 WHERE id=?", book));
        race(() -> service.giveBack(valid, record), () -> service.giveBack(valid, record));
        assertEquals(1, stock(book));
        assertEquals(1, ((Number)desk.overview(a).get("streak")).intValue());
    }

    @Test void renewTodayButNotOverdue() {
        service.collect(code(a), service.apply(a, book));
        long id = service.current(a).keySet().iterator().next();
        DeskDao.transact(db -> db.update("UPDATE borrow_records SET due_date=CURDATE()-INTERVAL 1 DAY WHERE id=?", id));
        assertThrows(BusinessException.class, () -> service.renew(a, id, 1, 0));
        DeskDao.transact(db -> db.update("UPDATE borrow_records SET due_date=CURDATE() WHERE id=?", id));
        service.renew(a, id, 1, 0);
        assertEquals(1, ((Number)service.current(a).get(id).get("remaining")).intValue());
    }
}
