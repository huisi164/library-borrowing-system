package com.example.library.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.library.dto.BorrowRecordPage;
import com.example.library.dto.BorrowRecordView;
import com.example.library.exception.BusinessException;
import com.example.library.exception.DataAccessException;
import com.example.library.exception.NotFoundException;
import com.example.library.exception.ValidationException;
import com.example.library.support.FakeLibrary;
import com.example.library.support.FakeLibrary.ArchiveState;
import com.example.library.support.FakeLibrary.Database;
import com.example.library.support.FakeLibrary.RecordState;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;

class BorrowRecordServiceTest {
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final Clock NOW = Clock.fixed(Instant.parse("2026-12-15T05:00:00Z"), ZONE);
    private static final LocalDateTime NOW_LOCAL = LocalDateTime.of(2026, 12, 15, 13, 0);

    private static BorrowRecordService service(Database db, Clock clock) {
        return new BorrowRecordService(new FakeLibrary.FakeBookDao(db),
                new FakeLibrary.FakeBorrowRecordDao(db), FakeLibrary.connections(db), clock);
    }

    private static BorrowRecordService service(Database db) {
        return service(db, NOW);
    }

    @Test
    void reminderScopeAndBoundaryFollowShanghaiDate() {
        Database db = new Database();
        db.addBook(1, "书", "作者", 2, 0);
        db.addRecord(7, 2, 1, NOW_LOCAL.minusDays(16), NOW_LOCAL.toLocalDate().minusDays(1), null);
        db.addRecord(8, 3, 1, NOW_LOCAL.minusDays(14), NOW_LOCAL.toLocalDate(), null);
        BorrowRecordService s = service(db);
        assertEquals(1, s.overdueForAdmin());
        assertEquals(0, s.overdueForReader(3));
        assertThrows(BusinessException.class, () -> s.changeReminder(8, "save", "今天到期"));
        assertThrows(ValidationException.class, () -> s.changeReminder(7, "save", "字".repeat(161)));
        s.changeReminder(7, "save", "  请到柜台归还  ");
        assertEquals("请到柜台归还", s.getForEdit(7).getReminder());
        s.changeReminder(7, "delete", null);
        assertNull(s.getForEdit(7).getReminder());
        s.changeReminder(7, "save", "归还");
        s.updateDueDate(7, "2026-12-16");
        assertEquals(0, s.overdueForReader(2));
        assertNull(s.getForEdit(7).getReminder());
    }

    private static int opIndex(Database db, String prefix) {
        for (int i = 0; i < db.ops.size(); i++) {
            if (db.ops.get(i).startsWith(prefix)) {
                return i;
            }
        }
        return -1;
    }

    private static List<Long> ids(List<BorrowRecordView> views) {
        List<Long> ids = new ArrayList<>();
        for (BorrowRecordView view : views) {
            ids.add(view.getId());
        }
        return ids;
    }

    private static Database paginationDatabase() {
        Database db = new Database();
        db.addUser(2, "reader1");
        db.addUser(3, "reader2");
        db.addBook(1, "三体", "刘慈欣", 30, 20);
        LocalDateTime base = LocalDateTime.of(2026, 11, 1, 9, 0);
        for (int i = 0; i < 12; i++) {
            long id = 100 + i;
            LocalDateTime borrowedAt = base.plusHours(i);
            LocalDate dueDate;
            LocalDateTime returnedAt;
            if (i < 4) {
                dueDate = LocalDate.of(2026, 12, 20);
                returnedAt = null;
            } else if (i < 8) {
                dueDate = LocalDate.of(2026, 12, 10);
                returnedAt = null;
            } else {
                dueDate = LocalDate.of(2026, 12, 30);
                returnedAt = LocalDateTime.of(2026, 12, 14, 10, 0);
            }
            db.addRecord(id, 2, 1, borrowedAt, dueDate, returnedAt);
        }
        db.addRecord(200, 3, 1, LocalDateTime.of(2026, 11, 20, 10, 0), LocalDate.of(2026, 12, 4), null);
        return db;
    }

    // ---------- 借出与归还（原有用例） ----------

    @Test
    void borrowSuccessDecrementsAndInsertsInOneTransaction() {
        Database db = new Database();
        db.addUser(2, "reader1");
        db.addBook(1, "三体", "刘慈欣", 1, 1);

        service(db).borrow(2, 1);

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

        NotFoundException error = assertThrows(NotFoundException.class, () -> service(db).borrow(2, 99));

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

        BusinessException error = assertThrows(BusinessException.class, () -> service(db).borrow(2, 1));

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

        BusinessException error = assertThrows(BusinessException.class, () -> service(db).borrow(2, 1));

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

        BusinessException error = assertThrows(BusinessException.class, () -> service(db).borrow(2, 1));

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

        service(db).returnBook(7);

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

        NotFoundException error = assertThrows(NotFoundException.class, () -> service(db).returnBook(404));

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

        BusinessException error = assertThrows(BusinessException.class, () -> service(db).returnBook(3));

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

        assertThrows(DataAccessException.class, () -> service(db).returnBook(4));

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

        BusinessException error = assertThrows(BusinessException.class, () -> service(db).returnBook(5));

        assertEquals("操作冲突，请重试", error.getMessage());
        assertNull(db.record(5).returnedAt);
        assertEquals(0, db.books.get(1L).available);
        assertEquals(1, db.stats.rollbacks);
        assertEquals(0, db.stats.commits);
    }

    // ---------- C3 事务异常与回滚细节 ----------

    @Test
    void duplicateOnPrimaryKeyIsNotReportedAsDuplicateBorrow() {
        Database db = new Database();
        db.addUser(2, "reader1");
        db.addBook(1, "三体", "刘慈欣", 1, 1);
        db.failNextInsertOtherDuplicate = true;

        DataAccessException error = assertThrows(DataAccessException.class, () -> service(db).borrow(2, 1));

        assertTrue(describe(error).contains("PRIMARY"), "应保留原始唯一键冲突信息，实际=" + describe(error));
        assertEquals(1, db.books.get(1L).available, "回滚成功后库存必须恢复");
        assertTrue(db.records.isEmpty());
        assertEquals(1, db.stats.rollbacks);
        assertEquals(0, db.stats.commits);
    }

    @Test
    void duplicateBorrowWithFailedRollbackBecomesDataAccessExceptionPreservingBothErrors() {
        Database db = new Database();
        db.addUser(2, "reader1");
        db.addBook(1, "三体", "刘慈欣", 2, 1);
        db.addRecord(1, 2, 1, NOW_LOCAL.minusDays(1), LocalDate.of(2026, 12, 28), null);
        db.failNextRollback = true;

        DataAccessException error = assertThrows(DataAccessException.class, () -> service(db).borrow(2, 1));

        assertEquals("借阅失败", error.getMessage());
        assertTrue(error.getCause() instanceof DataAccessException);
        assertTrue(describe(error).contains("uk_borrow_active_book"));
        assertEquals(1, error.getSuppressed().length, "回滚异常必须以 suppressed 保留");
        assertTrue(error.getSuppressed()[0] instanceof SQLException);
        assertTrue(describe(error.getSuppressed()[0]).contains("rollback failed"));
        assertEquals(1, db.stats.rollbacks, "只尝试一次回滚");
        assertEquals(0, db.stats.commits);
    }

    @Test
    void deadlockWithFailedRollbackIsNotRetryBusinessMessage() {
        Database db = new Database();
        db.addUser(2, "reader1");
        db.addBook(1, "三体", "刘慈欣", 1, 1);
        db.failNextInsertDeadlock = true;
        db.failNextRollback = true;

        DataAccessException error = assertThrows(DataAccessException.class, () -> service(db).borrow(2, 1));

        assertEquals("借阅失败", error.getMessage());
        assertTrue(describe(error).contains("Deadlock"));
        assertEquals(1, error.getSuppressed().length);
        assertTrue(describe(error.getSuppressed()[0]).contains("rollback failed"));
        assertEquals(1, db.stats.rollbacks);
    }

    @Test
    void rollbackFailureOnBusinessExceptionKeepsOriginalAndRollbackException() {
        Database db = new Database();
        db.addUser(2, "reader1");
        db.addBook(1, "三体", "刘慈欣", 1, 0);
        db.failNextRollback = true;

        DataAccessException error = assertThrows(DataAccessException.class, () -> service(db).borrow(2, 1));

        assertEquals("借阅失败", error.getMessage());
        assertTrue(error.getCause() instanceof BusinessException);
        assertEquals("图书暂不可借", error.getCause().getMessage());
        assertEquals(1, error.getSuppressed().length);
        assertTrue(error.getSuppressed()[0] instanceof SQLException);
        assertEquals(1, db.stats.rollbacks);
        assertEquals(0, db.stats.commits);
    }

    @Test
    void commitFailureIsLoggedAndTreatedAsDatabaseFailure() {
        Database db = new Database();
        db.addUser(2, "reader1");
        db.addBook(1, "三体", "刘慈欣", 1, 1);
        db.failNextCommit = true;
        List<String> logs = new ArrayList<>();
        Logger logger = Logger.getLogger(BorrowRecordService.class.getName());
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                logs.add(record.getLevel() + ":" + record.getMessage());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        logger.addHandler(handler);
        try {
            DataAccessException error = assertThrows(DataAccessException.class, () -> service(db).borrow(2, 1));

            assertEquals("借阅失败", error.getMessage());
            assertTrue(describe(error).contains("commit failed"));
            assertEquals(1, db.stats.rollbacks, "提交失败后也要尝试一次回滚");
            assertEquals(0, db.stats.commits);
            assertEquals(1, db.books.get(1L).available, "回滚撤销已扣库存");
            assertTrue(db.records.isEmpty());
            assertTrue(opIndex(db, "commit-fail") < opIndex(db, "rollback"));
            assertTrue(logs.stream().anyMatch(line -> line.contains("提交事务失败")),
                    "提交失败必须记录日志，实际日志=" + logs);
        } finally {
            logger.removeHandler(handler);
        }
    }

    // ---------- C1 编辑应还日期 ----------

    @Test
    void updateDueDateChangesOnlyDueDateAndKeepsOtherFieldsAndStock() {
        Database db = new Database();
        db.addUser(2, "reader1");
        db.addBook(1, "三体", "刘慈欣", 1, 0);
        db.addRecord(7, 2, 1, LocalDateTime.of(2026, 12, 1, 9, 0), LocalDate.of(2026, 12, 15), null);

        service(db).updateDueDate(7, "2026-12-30");

        RecordState record = db.record(7);
        assertEquals(LocalDate.of(2026, 12, 30), record.dueDate);
        assertEquals(LocalDateTime.of(2026, 12, 1, 9, 0), record.borrowedAt);
        assertEquals(2, record.userId);
        assertEquals(1, record.bookId);
        assertNull(record.returnedAt);
        assertEquals(0, db.books.get(1L).available, "编辑应还日期不得改变库存");
        assertEquals(1, db.stats.commits);
        assertEquals(0, db.stats.rollbacks);
        assertTrue(opIndex(db, "findRecord:7") < opIndex(db, "updateDueDate:7:2026-12-30"));
        assertTrue(opIndex(db, "updateDueDate:7:2026-12-30") < opIndex(db, "commit"));
    }

    @Test
    void updateDueDateAllowsSameDayAsBorrowedDate() {
        Database db = new Database();
        db.addRecord(7, 2, 1, LocalDateTime.of(2026, 12, 1, 9, 0), LocalDate.of(2026, 12, 15), null);

        service(db).updateDueDate(7, " 2026-12-01 ");

        assertEquals(LocalDate.of(2026, 12, 1), db.record(7).dueDate);
    }

    @Test
    void updateDueDateSameValueSucceedsWhenDriverReportsZeroAffectedRows() {
        Database db = new Database();
        db.addRecord(7, 2, 1, LocalDateTime.of(2026, 12, 1, 9, 0), LocalDate.of(2026, 12, 15), null);

        service(db).updateDueDate(7, "2026-12-15");

        assertEquals(LocalDate.of(2026, 12, 15), db.record(7).dueDate);
        assertTrue(opIndex(db, "updateDueDate:7:2026-12-15") < opIndex(db, "lockRecord:7"),
                "条件更新返回 0 时应重新加锁确认同值保存，而不是误判为已归还");
        assertEquals(1, db.stats.commits);
        assertEquals(0, db.stats.rollbacks);
    }

    @Test
    void updateDueDateRejectsEmptyMalformedAndInvalidCalendarDatesWithoutTransaction() {
        Database db = new Database();
        db.addRecord(7, 2, 1, LocalDateTime.of(2026, 12, 1, 9, 0), LocalDate.of(2026, 12, 15), null);
        String[] invalid = {null, "", "   ", "2026/12/30", "2026-2-3", "20261230", "abc",
                "2026-02-30", "2026-13-01", "2026-00-10"};
        for (String raw : invalid) {
            ValidationException error = assertThrows(ValidationException.class,
                    () -> service(db).updateDueDate(7, raw), "输入=" + raw);
            assertEquals("dueDate", error.getField());
        }
        assertEquals(0, db.stats.beginCalls, "格式校验失败不得开启事务或写库");
        assertEquals(LocalDate.of(2026, 12, 15), db.record(7).dueDate);
    }

    @Test
    void updateDueDateRejectsDateBeforeBorrowedDate() {
        Database db = new Database();
        db.addRecord(7, 2, 1, LocalDateTime.of(2026, 12, 1, 9, 0), LocalDate.of(2026, 12, 15), null);

        ValidationException error = assertThrows(ValidationException.class,
                () -> service(db).updateDueDate(7, "2026-11-30"));

        assertEquals("dueDate", error.getField());
        assertTrue(error.getMessage().contains("2026-12-01"));
        assertEquals(LocalDate.of(2026, 12, 15), db.record(7).dueDate);
        assertEquals(0, db.stats.commits);
        assertEquals(1, db.stats.rollbacks);
    }

    @Test
    void updateDueDateRejectsReturnedRecord() {
        Database db = new Database();
        db.addRecord(7, 2, 1, LocalDateTime.of(2026, 12, 1, 9, 0), LocalDate.of(2026, 12, 15), NOW_LOCAL.minusDays(1));

        BusinessException error = assertThrows(BusinessException.class,
                () -> service(db).updateDueDate(7, "2026-12-30"));

        assertEquals("已归还的记录不能编辑", error.getMessage());
        assertEquals(LocalDate.of(2026, 12, 15), db.record(7).dueDate);
        assertTrue(opIndex(db, "updateDueDate:") < 0);
        assertEquals(0, db.stats.commits);
        assertEquals(1, db.stats.rollbacks);
    }

    @Test
    void updateDueDateMissingRecordIsNotFound() {
        Database db = new Database();

        NotFoundException error = assertThrows(NotFoundException.class,
                () -> service(db).updateDueDate(404, "2026-12-30"));

        assertEquals("借阅记录不存在", error.getMessage());
        assertEquals(0, db.stats.commits);
        assertEquals(1, db.stats.rollbacks);
    }

    @Test
    void updateDueDateLosesRaceWithConcurrentReturn() {
        Database db = new Database();
        db.addBook(1, "三体", "刘慈欣", 1, 0);
        db.addRecord(7, 2, 1, LocalDateTime.of(2026, 12, 1, 9, 0), LocalDate.of(2026, 12, 15), null);
        db.simulateReturnBeforeUpdateDueDate = true;

        BusinessException error = assertThrows(BusinessException.class,
                () -> service(db).updateDueDate(7, "2026-12-30"));

        assertEquals("已归还的记录不能编辑", error.getMessage());
        assertEquals(LocalDate.of(2026, 12, 15), db.record(7).dueDate, "归还先提交后编辑不得改写应还日期");
        assertNotNull(db.record(7).returnedAt, "并发归还结果应保留");
        assertEquals(0, db.books.get(1L).available);
        assertEquals(0, db.stats.commits);
        assertEquals(1, db.stats.rollbacks);
    }

    @Test
    void editThenReturnKeepsEditedDueDateAndRestoresStockOnce() {
        Database db = new Database();
        db.addBook(1, "三体", "刘慈欣", 1, 0);
        db.addRecord(7, 2, 1, LocalDateTime.of(2026, 12, 1, 9, 0), LocalDate.of(2026, 12, 15), null);

        service(db).updateDueDate(7, "2026-12-20");
        service(db).returnBook(7);

        RecordState record = db.record(7);
        assertEquals(LocalDate.of(2026, 12, 20), record.dueDate);
        assertEquals(NOW_LOCAL, record.returnedAt);
        assertEquals(1, db.books.get(1L).available);
        assertEquals(2, db.stats.commits);
    }

    @Test
    void getForEditReturnsUnreturnedRecordAndRejectsReturnedRecord() {
        Database db = new Database();
        db.addUser(2, "reader1");
        db.addBook(1, "三体", "刘慈欣", 1, 1);
        db.addRecord(7, 2, 1, LocalDateTime.of(2026, 12, 1, 9, 0), LocalDate.of(2026, 12, 15), null);
        db.addRecord(8, 2, 1, LocalDateTime.of(2026, 11, 1, 9, 0), LocalDate.of(2026, 11, 15), NOW_LOCAL.minusDays(2));

        BorrowRecordView view = service(db).getForEdit(7);
        assertEquals("reader1", view.getUsername());
        assertEquals("三体", view.getBookTitle());
        assertEquals("2026-12-01", view.getBorrowedDateText());
        assertEquals("2026-12-15", view.getDueDateText());
        assertTrue(view.isReturnable());
        assertFalse(view.isDeletable());

        BusinessException error = assertThrows(BusinessException.class, () -> service(db).getForEdit(8));
        assertEquals("已归还的记录不能编辑", error.getMessage());
        assertThrows(NotFoundException.class, () -> service(db).getForEdit(404));
    }

    // ---------- C1 归档删除 ----------

    @Test
    void deleteReturnedRecordArchivesThenDeletesWithoutTouchingStock() {
        Database db = new Database();
        db.addBook(1, "三体", "刘慈欣", 2, 2);
        db.addRecord(9, 2, 1, LocalDateTime.of(2026, 12, 1, 9, 0), LocalDate.of(2026, 12, 15),
                LocalDateTime.of(2026, 12, 10, 16, 30));

        service(db).deleteReturned(9);

        assertNull(db.record(9));
        assertEquals(1, db.archives.size());
        ArchiveState archive = db.archives.get(9L);
        assertNotNull(archive);
        assertEquals(2, archive.userId);
        assertEquals(1, archive.bookId);
        assertEquals(LocalDateTime.of(2026, 12, 1, 9, 0), archive.borrowedAt);
        assertEquals(LocalDate.of(2026, 12, 15), archive.dueDate);
        assertEquals(LocalDateTime.of(2026, 12, 10, 16, 30), archive.returnedAt);
        assertEquals(NOW_LOCAL, archive.deletedAt);
        assertEquals(2, db.books.get(1L).available, "归档删除不得改变库存");
        assertEquals(1, db.stats.commits);
        assertEquals(0, db.stats.rollbacks);
        assertTrue(opIndex(db, "lockRecord:9") < opIndex(db, "archive:9"));
        assertTrue(opIndex(db, "archive:9") < opIndex(db, "delete:9"));
        assertTrue(opIndex(db, "delete:9") < opIndex(db, "commit"));
        assertTrue(opIndex(db, "increment:") < 0);
        assertTrue(opIndex(db, "decrement:") < 0);
    }

    @Test
    void deleteUnreturnedRecordRejectedWithPleaseReturnFirst() {
        Database db = new Database();
        db.addBook(1, "三体", "刘慈欣", 1, 0);
        db.addRecord(9, 2, 1, LocalDateTime.of(2026, 12, 1, 9, 0), LocalDate.of(2026, 12, 15), null);

        BusinessException error = assertThrows(BusinessException.class, () -> service(db).deleteReturned(9));

        assertEquals("请先归还图书", error.getMessage());
        assertNotNull(db.record(9));
        assertTrue(db.archives.isEmpty());
        assertEquals(0, db.stats.commits);
        assertEquals(1, db.stats.rollbacks);
        assertTrue(opIndex(db, "archive:") < 0);
        assertTrue(opIndex(db, "delete:") < 0);
        assertEquals(0, db.books.get(1L).available);
    }

    @Test
    void deleteMissingRecordIsNotFound() {
        Database db = new Database();

        NotFoundException error = assertThrows(NotFoundException.class, () -> service(db).deleteReturned(404));

        assertEquals("借阅记录不存在", error.getMessage());
        assertTrue(db.archives.isEmpty());
        assertEquals(0, db.stats.commits);
        assertEquals(1, db.stats.rollbacks);
    }

    @Test
    void archiveFailureRollsBackAndKeepsOriginalRecordVisible() {
        Database db = new Database();
        db.addBook(1, "三体", "刘慈欣", 1, 1);
        db.addRecord(9, 2, 1, LocalDateTime.of(2026, 12, 1, 9, 0), LocalDate.of(2026, 12, 15),
                LocalDateTime.of(2026, 12, 10, 16, 30));
        db.failNextArchive = true;

        DataAccessException error = assertThrows(DataAccessException.class, () -> service(db).deleteReturned(9));

        assertEquals("归档借阅记录失败", error.getMessage());
        assertNotNull(db.record(9), "归档失败后原记录必须仍可见");
        assertTrue(db.archives.isEmpty());
        assertTrue(opIndex(db, "archive:9") >= 0);
        assertTrue(opIndex(db, "delete:9") < 0);
        assertEquals(0, db.stats.commits);
        assertEquals(1, db.stats.rollbacks);
        assertEquals(1, db.books.get(1L).available);
    }

    @Test
    void deleteFailureAfterArchiveRollsBackBoth() {
        Database db = new Database();
        db.addBook(1, "三体", "刘慈欣", 1, 1);
        db.addRecord(9, 2, 1, LocalDateTime.of(2026, 12, 1, 9, 0), LocalDate.of(2026, 12, 15),
                LocalDateTime.of(2026, 12, 10, 16, 30));
        db.failNextDelete = true;

        DataAccessException error = assertThrows(DataAccessException.class, () -> service(db).deleteReturned(9));

        assertEquals("删除借阅记录失败", error.getMessage());
        assertNotNull(db.record(9), "删除失败后原记录必须仍可见");
        assertTrue(db.archives.isEmpty(), "归档写入必须随事务一起回滚");
        assertTrue(opIndex(db, "archive:9") < opIndex(db, "delete:9"));
        assertTrue(opIndex(db, "delete:9") < opIndex(db, "rollback"));
        assertEquals(0, db.stats.commits);
        assertEquals(1, db.stats.rollbacks);
    }

    @Test
    void secondDeleteLeavesSingleArchiveAndReturnsNotFound() {
        Database db = new Database();
        db.addBook(1, "三体", "刘慈欣", 1, 1);
        db.addRecord(9, 2, 1, LocalDateTime.of(2026, 12, 1, 9, 0), LocalDate.of(2026, 12, 15),
                LocalDateTime.of(2026, 12, 10, 16, 30));

        service(db).deleteReturned(9);
        assertThrows(NotFoundException.class, () -> service(db).deleteReturned(9));

        assertEquals(1, db.archives.size(), "重复删除最多保留 1 条归档");
        assertNull(db.record(9));
        assertEquals(1, db.stats.commits);
        assertEquals(1, db.stats.rollbacks);
        assertEquals(1, db.books.get(1L).available);
    }

    // ---------- 列表展示与 C2 条件分页 ----------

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

        List<BorrowRecordView> rows = service(db).listForReader(2, null, null, null).getRecords();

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
        assertFalse(active.isDeletable());

        BorrowRecordView overdue = rows.get(1);
        assertEquals("已逾期", overdue.getStatusText());
        assertEquals("overdue", overdue.getStatusCode());
        assertTrue(overdue.isReturnable(), "逾期仍可办理归还");

        BorrowRecordView returned = rows.get(2);
        assertEquals("已归还", returned.getStatusText());
        assertEquals("returned", returned.getStatusCode());
        assertEquals("2026-10-10 08:00", returned.getReturnedAtText());
        assertFalse(returned.isReturnable());
        assertTrue(returned.isDeletable());
    }

    @Test
    void overdueStartsOnlyAfterDueDate() {
        Database db = new Database();
        db.addRecord(1, 2, 1, LocalDateTime.of(2026, 12, 1, 9, 0), LocalDate.of(2026, 12, 15), null);

        Clock dueDay = Clock.fixed(Instant.parse("2026-12-15T15:59:59Z"), ZONE);
        assertEquals("借阅中", service(db, dueDay).listForReader(2, null, null, null).getRecords().get(0).getStatusText());

        Clock nextDay = Clock.fixed(Instant.parse("2026-12-15T16:00:00Z"), ZONE);
        assertEquals("已逾期", service(db, nextDay).listForReader(2, null, null, null).getRecords().get(0).getStatusText());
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

        List<BorrowRecordView> rows = service(db).listForAdmin(null, null, null).getRecords();

        assertEquals(2, rows.size());
        assertEquals("reader2", rows.get(0).getUsername());
        assertEquals(2, rows.get(0).getId());
        assertEquals("reader1", rows.get(1).getUsername());
    }

    @Test
    void sampleDatabasePaginationMatchesRequiredCounts() {
        Database db = paginationDatabase();
        BorrowRecordService service = service(db);

        BorrowRecordPage readerPage1 = service.listForReader(2, "三体", "all", null);
        assertEquals(12, readerPage1.getTotal());
        assertEquals(1, readerPage1.getNumber());
        assertEquals(2, readerPage1.getPages());
        assertEquals(10, readerPage1.getRecords().size());
        assertEquals(List.of(111L, 110L, 109L, 108L, 107L, 106L, 105L, 104L, 103L, 102L),
                ids(readerPage1.getRecords()));

        BorrowRecordPage readerPage2 = service.listForReader(2, "三体", "all", "2");
        assertEquals(12, readerPage2.getTotal());
        assertEquals(2, readerPage2.getNumber());
        assertEquals(List.of(101L, 100L), ids(readerPage2.getRecords()));

        BorrowRecordPage otherReader = service.listForReader(3, "三体", "all", "1");
        assertEquals(1, otherReader.getTotal(), "读者不能获知他人数量");
        assertEquals(List.of(200L), ids(otherReader.getRecords()));

        BorrowRecordPage adminPage1 = service.listForAdmin("三体", "all", "1");
        assertEquals(13, adminPage1.getTotal());
        assertEquals(10, adminPage1.getRecords().size());
        assertEquals(List.of(200L, 111L, 110L, 109L, 108L, 107L, 106L, 105L, 104L, 103L),
                ids(adminPage1.getRecords()));
        BorrowRecordPage adminPage2 = service.listForAdmin("三体", "all", "2");
        assertEquals(13, adminPage2.getTotal());
        assertEquals(List.of(102L, 101L, 100L), ids(adminPage2.getRecords()));
    }

    @Test
    void statusFiltersUseSameShanghaiTodayAndReturnedTakesPrecedence() {
        Database db = paginationDatabase();
        BorrowRecordService service = service(db);

        assertEquals(4, service.listForReader(2, "三体", "active", "1").getTotal());
        assertEquals(4, service.listForReader(2, "三体", "overdue", "1").getTotal());
        assertEquals(4, service.listForReader(2, "三体", "returned", "1").getTotal());
        assertEquals(5, service.listForAdmin("三体", "overdue", "1").getTotal());
        assertEquals(4, service.listForAdmin("三体", "returned", "1").getTotal());

        Database edge = new Database();
        edge.addUser(2, "reader1");
        edge.addBook(1, "边界书", "作者", 3, 3);
        edge.addRecord(1, 2, 1, LocalDateTime.of(2026, 12, 1, 9, 0), LocalDate.of(2026, 12, 15), null);
        edge.addRecord(2, 2, 1, LocalDateTime.of(2026, 12, 1, 9, 0), LocalDate.of(2026, 12, 14), null);
        edge.addRecord(3, 2, 1, LocalDateTime.of(2026, 11, 1, 9, 0), LocalDate.of(2026, 11, 15),
                LocalDateTime.of(2026, 11, 10, 9, 0));
        assertEquals(1, service(edge).listForReader(2, null, "active", null).getTotal(), "应还日当天属于借阅中");
        assertEquals(1, service(edge).listForReader(2, null, "overdue", null).getTotal());
        assertEquals(1, service(edge).listForReader(2, null, "returned", null).getTotal(), "已归还优先于逾期");
    }

    @Test
    void filtersArePreservedAcrossPagesAndStatusTotalsUpdateAfterReturn() {
        Database db = paginationDatabase();
        BorrowRecordService service = service(db);

        BorrowRecordPage overduePage1 = service.listForAdmin("reader1", "overdue", "1");
        assertEquals("reader1", overduePage1.getKeyword());
        assertEquals("overdue", overduePage1.getStatus());
        assertEquals(4, overduePage1.getTotal());
        assertTrue(overduePage1.getRecords().stream().allMatch(v -> "overdue".equals(v.getStatusCode())));
        assertTrue(overduePage1.getRecords().stream().allMatch(v -> "reader1".equals(v.getUsername())));

        assertEquals("reader2", service.listForAdmin("reader2", null, null).getRecords().get(0).getUsername());
        assertEquals(1, service.listForAdmin("reader2", null, null).getTotal());

        // 归还一条逾期记录后：overdue 4→3，returned 4→5，active 保持 4，总数不变
        service(db, NOW).returnBook(104);
        assertEquals(3, service.listForAdmin("reader1", "overdue", "1").getTotal());
        assertEquals(4, service.listForAdmin("reader1", "active", "1").getTotal());
        assertEquals(5, service.listForAdmin("reader1", "returned", "1").getTotal());
        assertEquals(12, service.listForAdmin("reader1", "all", "1").getTotal());
    }

    @Test
    void invalidPageStatusAndKeywordAreRejectedWith400StyleValidation() {
        Database db = paginationDatabase();
        BorrowRecordService service = service(db);

        for (String page : new String[]{"", "0", "-1", "abc", "1.5", "+1", "999999999999999999999999"}) {
            ValidationException error = assertThrows(ValidationException.class,
                    () -> service.listForReader(2, null, null, page), "page=" + page);
            assertEquals("page", error.getField());
        }
        ValidationException statusError = assertThrows(ValidationException.class,
                () -> service.listForAdmin(null, "bogus", "1"));
        assertEquals("status", statusError.getField());

        StringBuilder longKeyword = new StringBuilder();
        for (int i = 0; i < 101; i++) {
            longKeyword.append('a');
        }
        ValidationException keywordError = assertThrows(ValidationException.class,
                () -> service.listForReader(2, longKeyword.toString(), null, "1"));
        assertEquals("q", keywordError.getField());

        assertEquals("", service.listForReader(2, "   ", " all ", null).getKeyword());
        assertEquals("all", service.listForReader(2, "   ", " all ", null).getStatus());
    }

    @Test
    void pageBeyondLastClampsToLastPageAndEmptyResultStaysOnFirstPage() {
        Database db = paginationDatabase();
        BorrowRecordService service = service(db);

        BorrowRecordPage clamped = service.listForReader(2, "三体", "all", "99");
        assertEquals(2, clamped.getNumber());
        assertEquals(2, clamped.getPages());
        assertEquals(List.of(101L, 100L), ids(clamped.getRecords()));

        BorrowRecordPage empty = service.listForReader(2, "不存在的书名", "all", "5");
        assertEquals(0, empty.getTotal());
        assertEquals(1, empty.getNumber());
        assertEquals(1, empty.getPages());
        assertTrue(empty.getRecords().isEmpty());
    }

    @Test
    void keywordPercentUnderscoreAndBangMatchLiterally() {
        Database db = new Database();
        db.addUser(2, "reader_1");
        db.addUser(3, "reader%2");
        db.addBook(1, "100%_!指南", "甲", 5, 5);
        db.addBook(2, "1000 指南", "乙", 5, 5);
        db.addBook(3, "普通_书", "丙", 5, 5);
        db.addBook(4, "普通书", "丁", 5, 5);
        db.addRecord(1, 2, 1, LocalDateTime.of(2026, 12, 1, 9, 0), LocalDate.of(2026, 12, 20), null);
        db.addRecord(2, 2, 2, LocalDateTime.of(2026, 12, 2, 9, 0), LocalDate.of(2026, 12, 20), null);
        db.addRecord(3, 2, 3, LocalDateTime.of(2026, 12, 3, 9, 0), LocalDate.of(2026, 12, 20), null);
        db.addRecord(4, 2, 4, LocalDateTime.of(2026, 12, 4, 9, 0), LocalDate.of(2026, 12, 20), null);
        db.addRecord(5, 3, 4, LocalDateTime.of(2026, 12, 5, 9, 0), LocalDate.of(2026, 12, 20), null);
        BorrowRecordService service = service(db);

        assertEquals(List.of(1L), ids(service.listForReader(2, "100%_", null, null).getRecords()));
        assertEquals(List.of(1L), ids(service.listForReader(2, "%", null, null).getRecords()));
        assertEquals(List.of(3L, 1L), ids(service.listForReader(2, "_", null, null).getRecords()));
        assertEquals(List.of(1L), ids(service.listForReader(2, "!", null, null).getRecords()));

        // 管理员关键词同时匹配用户名或书名，% 仍按字面匹配
        assertEquals(List.of(5L), ids(service.listForAdmin("reader%2", null, null).getRecords()));
        assertEquals(4, service.listForAdmin("_", null, null).getTotal());
    }

    @Test
    void editChangesStatusCountsAndDeleteClampsPageBackToValidPage() {
        Database db = new Database();
        db.addUser(2, "reader1");
        db.addBook(1, "三体", "刘慈欣", 20, 10);
        for (int i = 0; i < 11; i++) {
            db.addRecord(100 + i, 2, 1, LocalDateTime.of(2026, 11, 1, 9, 0).plusHours(i),
                    LocalDate.of(2026, 12, 10), LocalDateTime.of(2026, 12, 1, 9, 0));
        }
        db.record(100).returnedAt = null;
        db.record(100).dueDate = LocalDate.of(2026, 12, 10);
        BorrowRecordService service = service(db);

        assertEquals(1, service.listForAdmin(null, "overdue", null).getTotal());
        service.updateDueDate(100, "2026-12-20");
        assertEquals(0, service.listForAdmin(null, "overdue", null).getTotal());
        assertEquals(1, service.listForAdmin(null, "active", null).getTotal());
        assertEquals(11, service.listForAdmin(null, "all", null).getTotal());

        // 第 2 页只有 1 条（id=100）；再删除一条已归还记录后请求第 2 页应回到有效末页第 1 页
        BorrowRecordPage page2 = service.listForAdmin(null, "all", "2");
        assertEquals(2, page2.getNumber());
        assertEquals(List.of(100L), ids(page2.getRecords()));
        service.deleteReturned(109);
        BorrowRecordPage afterDelete = service.listForAdmin(null, "all", "2");
        assertEquals(10, afterDelete.getTotal());
        assertEquals(1, afterDelete.getNumber());
        assertEquals(10, afterDelete.getRecords().size());
    }

    private static String describe(Throwable error) {
        StringBuilder builder = new StringBuilder();
        Throwable current = error;
        while (current != null) {
            builder.append(current.getClass().getName()).append(": ").append(current.getMessage()).append(" | ");
            for (Throwable suppressed : current.getSuppressed()) {
                builder.append("suppressed=").append(suppressed.getMessage()).append(" | ");
            }
            current = current.getCause();
        }
        return builder.toString();
    }
}
