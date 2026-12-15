package com.example.library.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.library.dto.BorrowRecordView;
import com.example.library.exception.BusinessException;
import com.example.library.exception.DataAccessException;
import com.example.library.exception.NotFoundException;
import com.example.library.support.FakeLibrary;
import com.example.library.support.FakeLibrary.Database;
import com.example.library.support.FakeLibrary.RecordState;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;

class BorrowRecordServiceTest {
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final Clock NOW = Clock.fixed(Instant.parse("2026-12-15T05:00:00Z"), ZONE);
    private static final LocalDateTime NOW_LOCAL = LocalDateTime.of(2026, 12, 15, 13, 0);

    private static BorrowRecordService service(Database db, Clock clock) {
        return new BorrowRecordService(new FakeLibrary.FakeBookDao(db),
                new FakeLibrary.FakeBorrowRecordDao(db), FakeLibrary.connections(db), clock);
    }

    private static int opIndex(Database db, String prefix) {
        for (int i = 0; i < db.ops.size(); i++) {
            if (db.ops.get(i).startsWith(prefix)) {
                return i;
            }
        }
        return -1;
    }

    @Test
    void borrowSuccessDecrementsAndInsertsInOneTransaction() {
        Database db = new Database();
        db.addUser(2, "reader1");
        db.addBook(1, "三体", "刘慈欣", 1, 1);

        service(db, NOW).borrow(2, 1);

        assertEquals(0, db.books.get(1L).available);
        assertEquals(1, db.records.size());
        RecordState record = db.records.get(0);
        assertEquals(2, record.userId);
        assertEquals(1, record.bookId);
        assertEquals(NOW_LOCAL, record.borrowedAt);
        assertEquals(LocalDate.of(2026, 12, 29), record.dueDate);
        assertNull(record.returnedAt);
        assertEquals(1, db.stats.commits);
        assertEquals(0, db.stats.rollbacks);
        assertEquals(1, db.stats.closes);
        assertTrue(opIndex(db, "decrement:1") < opIndex(db, "insert:2:1"));
        assertTrue(opIndex(db, "insert:2:1") < opIndex(db, "commit"));
    }

    @Test
    void borrowMissingBookThrowsNotFoundWithoutTransaction() {
        Database db = new Database();
        db.addUser(2, "reader1");

        NotFoundException error = assertThrows(NotFoundException.class, () -> service(db, NOW).borrow(2, 99));

        assertEquals("图书不存在", error.getMessage());
        assertEquals(0, db.stats.beginCalls);
        assertEquals(0, db.stats.commits);
        assertTrue(db.records.isEmpty());
    }

    @Test
    void borrowWithoutStockRollsBackAndReportsBusinessMessage() {
        Database db = new Database();
        db.addUser(2, "reader1");
        db.addBook(1, "三体", "刘慈欣", 1, 0);

        BusinessException error = assertThrows(BusinessException.class, () -> service(db, NOW).borrow(2, 1));

        assertEquals("图书暂不可借", error.getMessage());
        assertEquals(0, db.books.get(1L).available);
        assertTrue(db.records.isEmpty());
        assertEquals(0, db.stats.commits);
        assertEquals(1, db.stats.rollbacks);
        assertEquals(1, db.stats.closes);
        assertTrue(opIndex(db, "insert:") < 0);
    }

    @Test
    void duplicateBorrowRollsBackDecrementedStock() {
        Database db = new Database();
        db.addUser(2, "reader1");
        db.addBook(1, "三体", "刘慈欣", 2, 1);
        db.addRecord(1, 2, 1, NOW_LOCAL.minusDays(1), LocalDate.of(2026, 12, 28), null);

        BusinessException error = assertThrows(BusinessException.class, () -> service(db, NOW).borrow(2, 1));

        assertEquals("你已借阅此书，请归还后再借", error.getMessage());
        assertEquals(1, db.books.get(1L).available, "回滚后库存必须恢复为借出前的 1");
        assertEquals(1, db.records.size());
        assertEquals(1, db.activeCount(1));
        assertEquals(0, db.stats.commits);
        assertEquals(1, db.stats.rollbacks);
        assertTrue(opIndex(db, "decrement:1") < opIndex(db, "insert:2:1"));
        assertTrue(opIndex(db, "insert:2:1") < opIndex(db, "rollback"));
        assertEquals(1, db.stats.closes);
    }

    @Test
    void borrowDeadlockAfterRollbackReportsConflict() {
        Database db = new Database();
        db.addUser(2, "reader1");
        db.addBook(1, "三体", "刘慈欣", 1, 1);
        db.failNextInsertDeadlock = true;

        BusinessException error = assertThrows(BusinessException.class, () -> service(db, NOW).borrow(2, 1));

        assertEquals("操作冲突，请重试", error.getMessage());
        assertEquals(1, db.books.get(1L).available);
        assertTrue(db.records.isEmpty());
        assertEquals(1, db.stats.rollbacks);
        assertEquals(0, db.stats.commits);
    }

    @Test
    void returnBookLocksBookMarksReturnedThenIncrementsAndCommits() {
        Database db = new Database();
        db.addBook(1, "三体", "刘慈欣", 1, 0);
        db.addRecord(7, 2, 1, NOW_LOCAL.minusDays(2), LocalDate.of(2026, 12, 27), null);

        service(db, NOW).returnBook(7);

        assertEquals(1, db.books.get(1L).available);
        RecordState record = db.record(7);
        assertNotNull(record.returnedAt);
        assertEquals(NOW_LOCAL, record.returnedAt);
        assertEquals(0, db.activeCount(1));
        assertEquals(1, db.stats.commits);
        assertEquals(0, db.stats.rollbacks);
        assertEquals(1, db.stats.closes);
        assertTrue(opIndex(db, "lock:1") < opIndex(db, "markReturned:7"));
        assertTrue(opIndex(db, "markReturned:7") < opIndex(db, "increment:1"));
        assertTrue(opIndex(db, "increment:1") < opIndex(db, "commit"));
    }

    @Test
    void returnMissingRecordThrowsNotFound() {
        Database db = new Database();

        NotFoundException error = assertThrows(NotFoundException.class, () -> service(db, NOW).returnBook(404));

        assertEquals("借阅记录不存在", error.getMessage());
        assertEquals(0, db.stats.commits);
        assertEquals(1, db.stats.rollbacks);
        assertEquals(1, db.stats.closes);
        assertTrue(opIndex(db, "increment:") < 0);
    }

    @Test
    void returnAlreadyReturnedRollsBackWithoutIncrement() {
        Database db = new Database();
        db.addBook(1, "三体", "刘慈欣", 1, 1);
        db.addRecord(3, 2, 1, NOW_LOCAL.minusDays(5), LocalDate.of(2026, 12, 24), NOW_LOCAL.minusDays(1));

        BusinessException error = assertThrows(BusinessException.class, () -> service(db, NOW).returnBook(3));

        assertEquals("该记录已归还", error.getMessage());
        assertEquals(1, db.books.get(1L).available);
        assertEquals(0, db.stats.commits);
        assertEquals(1, db.stats.rollbacks);
        assertTrue(opIndex(db, "increment:") < 0);
        assertEquals(1, db.stats.closes);
    }

    @Test
    void incrementFailureRollsBackReturnedAt() {
        Database db = new Database();
        db.addBook(1, "三体", "刘慈欣", 1, 0);
        db.addRecord(4, 2, 1, NOW_LOCAL.minusDays(2), LocalDate.of(2026, 12, 27), null);
        db.failNextIncrement = true;

        assertThrows(DataAccessException.class, () -> service(db, NOW).returnBook(4));

        assertNull(db.record(4).returnedAt, "加库存失败时必须回滚刚写入的归还时间");
        assertEquals(0, db.books.get(1L).available);
        assertEquals(1, db.activeCount(1));
        assertEquals(0, db.stats.commits);
        assertEquals(1, db.stats.rollbacks);
        assertEquals(1, db.stats.closes);
    }

    @Test
    void returnDeadlockAfterRollbackReportsConflict() {
        Database db = new Database();
        db.addBook(1, "三体", "刘慈欣", 1, 0);
        db.addRecord(5, 2, 1, NOW_LOCAL.minusDays(2), LocalDate.of(2026, 12, 27), null);
        db.failNextLockDeadlock = true;

        BusinessException error = assertThrows(BusinessException.class, () -> service(db, NOW).returnBook(5));

        assertEquals("操作冲突，请重试", error.getMessage());
        assertNull(db.record(5).returnedAt);
        assertEquals(0, db.books.get(1L).available);
        assertEquals(1, db.stats.rollbacks);
        assertEquals(0, db.stats.commits);
    }

    @Test
    void listForReaderMapsStatusesAndFormatsDates() {
        Database db = new Database();
        db.addUser(2, "reader1");
        db.addBook(1, "三体", "刘慈欣", 1, 0);
        db.addBook(2, "活着", "余华", 2, 1);
        db.addBook(3, "平凡的世界", "路遥", 3, 2);
        db.addRecord(1, 2, 1, LocalDateTime.of(2026, 12, 1, 9, 5), LocalDate.of(2026, 12, 15), null);
        db.addRecord(2, 2, 2, LocalDateTime.of(2026, 11, 1, 10, 0), LocalDate.of(2026, 11, 15), null);
        db.addRecord(3, 2, 3, LocalDateTime.of(2026, 10, 1, 8, 0), LocalDate.of(2026, 10, 15),
                LocalDateTime.of(2026, 10, 10, 8, 0));

        List<BorrowRecordView> rows = service(db, NOW).listForReader(2);

        assertEquals(3, rows.size());
        BorrowRecordView active = rows.get(0);
        assertEquals(1, active.getId());
        assertEquals(1, active.getBookId());
        assertEquals("三体", active.getBookTitle());
        assertEquals("刘慈欣", active.getBookAuthor());
        assertEquals("reader1", active.getUsername());
        assertEquals("2026-12-01 09:05", active.getBorrowedAtText());
        assertEquals("2026-12-15", active.getDueDateText());
        assertEquals("", active.getReturnedAtText());
        assertEquals("借阅中", active.getStatusText());
        assertTrue(active.isReturnable(), "应还日当天不算逾期，仍可归还");

        BorrowRecordView overdue = rows.get(1);
        assertEquals("已逾期", overdue.getStatusText());
        assertEquals("overdue", overdue.getStatusCode());
        assertTrue(overdue.isReturnable(), "逾期仍可办理归还");

        BorrowRecordView returned = rows.get(2);
        assertEquals("已归还", returned.getStatusText());
        assertEquals("returned", returned.getStatusCode());
        assertEquals("2026-10-10 08:00", returned.getReturnedAtText());
        assertFalse(returned.isReturnable());
    }

    @Test
    void overdueStartsOnlyAfterDueDate() {
        Database db = new Database();
        db.addRecord(1, 2, 1, LocalDateTime.of(2026, 12, 1, 9, 0), LocalDate.of(2026, 12, 15), null);

        Clock dueDay = Clock.fixed(Instant.parse("2026-12-15T15:59:59Z"), ZONE);
        assertEquals("借阅中", service(db, dueDay).listForReader(2).get(0).getStatusText());

        Clock nextDay = Clock.fixed(Instant.parse("2026-12-15T16:00:00Z"), ZONE);
        assertEquals("已逾期", service(db, nextDay).listForReader(2).get(0).getStatusText());
    }

    @Test
    void listForAdminIncludesEveryReader() {
        Database db = new Database();
        db.addUser(2, "reader1");
        db.addUser(3, "reader2");
        db.addBook(1, "三体", "刘慈欣", 1, 0);
        db.addBook(2, "活着", "余华", 2, 2);
        db.addRecord(1, 2, 1, LocalDateTime.of(2026, 12, 1, 9, 0), LocalDate.of(2026, 12, 15), null);
        db.addRecord(2, 3, 2, LocalDateTime.of(2026, 12, 10, 9, 0), LocalDate.of(2026, 12, 24), null);

        List<BorrowRecordView> rows = service(db, NOW).listForAdmin();

        assertEquals(2, rows.size());
        assertEquals("reader2", rows.get(0).getUsername());
        assertEquals(2, rows.get(0).getId());
        assertEquals("reader1", rows.get(1).getUsername());
    }
}
