package com.example.library.service;

import com.example.library.dao.impl.DeskDao;
import com.example.library.exception.BusinessException;
import com.example.library.util.DBUtil;
import java.sql.SQLException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** 仅手动运行，要求 01+02 初始化的独立 library_demo_db。计分用例回滚，批量消息用例按随机标记清理。 */
class AccountMysqlIT {
    @Test void creditAndInboxShareTransaction() throws Exception {
        try (var c=DBUtil.getConnection()) {
            assertEquals("library_demo_db",c.getCatalog(),"只在隔离演示库执行");
            assertThrows(SQLException.class,()->ReaderDesk.lock(c,2));
            c.setAutoCommit(false);
            var db=DeskDao.join(c);
            long before=db.number("SELECT COUNT(*) FROM messages WHERE recipient=2");
            int start=ReaderDesk.lock(c,2);
            try {
                assertEquals(3,start);
                assertEquals(1,ReaderDesk.occupied(c,2));
                assertThrows(BusinessException.class,()->ReaderDesk.requireCode(c,2));
                String code=LoanPolicy.newCode();
                db.update("UPDATE readers SET loan_code=? WHERE user_id=2",code);
                ReaderDesk.verify(c,2,code);
                assertThrows(BusinessException.class,()->ReaderDesk.verify(c,2,code.toUpperCase(java.util.Locale.ROOT)));
                assertThrows(BusinessException.class,()->ReaderDesk.verify(c,3,code));
                assertEquals(1,db.update("UPDATE borrow_records SET borrowed_at=NOW()-INTERVAL 20 DAY,"
                        +"due_date=CURDATE()+INTERVAL 3 DAY WHERE id=1 AND user_id=2 AND returned_at IS NULL"));
                for (int days : new int[]{-3,0,1,3,4,5}) {
                    db.update("UPDATE borrow_records SET due_date=DATE_SUB(CURDATE(),INTERVAL ? DAY) WHERE id=1",days);
                    CreditService.checkDue(c,2);
                    CreditService.checkDue(c,2);
                    assertEquals(days>3 ? 2 : 3,ReaderDesk.lock(c,2));
                }
                assertEquals(1,db.number("SELECT COUNT(*) FROM messages WHERE recipient=2 AND event_key='penalty:1'"));
                assertEquals(1,db.number("SELECT COUNT(*) FROM messages WHERE recipient=2 AND body LIKE '%即将到期%'"));
                assertEquals(1,db.number("SELECT COUNT(*) FROM messages WHERE recipient=2 AND body LIKE '%今天到期%'"));
                assertThrows(BusinessException.class,()->CreditService.settleReturn(c,2,1));
                db.update("UPDATE borrow_records SET returned_at=NOW() WHERE id=1");
                CreditService.settleReturn(c,2,1);
                CreditService.settleReturn(c,2,1);
                assertEquals(2,ReaderDesk.lock(c,2));
                for (int i=1;i<=5;i++) {
                    db.update("INSERT INTO borrow_records(user_id,book_id,borrowed_at,due_date,returned_at) "
                            +"VALUES(2,1,NOW(),CURDATE(),NOW())");
                    long id=db.number("SELECT LAST_INSERT_ID()");
                    CreditService.settleReturn(c,2,id);
                    CreditService.settleReturn(c,2,id);
                    assertEquals(i%5,db.number("SELECT streak FROM readers WHERE user_id=2"));
                    assertEquals(i==5 ? 3 : 2,ReaderDesk.lock(c,2));
                }
                for (int score : new int[]{1,5}) {
                    db.update("UPDATE readers SET credit=?,streak=4 WHERE user_id=2",score);
                    db.update("INSERT INTO borrow_records(user_id,book_id,borrowed_at,due_date,returned_at) "
                            +"VALUES(2,1,NOW()-INTERVAL 10 DAY,DATE_SUB(CURDATE(),INTERVAL ? DAY),NOW())",score==1?4:0);
                    long recordId = db.number("SELECT LAST_INSERT_ID()");
                    CreditService.settleReturn(c,2,recordId);
                    if (score == 1) {
                        assertEquals(1, db.number("SELECT COUNT(*) FROM messages WHERE recipient=2 "
                                + "AND event_key=? AND body LIKE '%不再扣分%'", "penalty:" + recordId));
                    }
                    assertEquals(score,ReaderDesk.lock(c,2));
                    assertEquals(0,db.number("SELECT streak FROM readers WHERE user_id=2"));
                }
                MessageService.deliver(c,2,"中文测试","hold:99");
                MessageService.deliver(c,2,"中文测试","hold:99");
                assertEquals(1,db.number("SELECT COUNT(*) FROM messages WHERE event_key='hold:99'"));
                assertThrows(BusinessException.class,()->MessageService.deliver(c,2,"正文","中文键"));
            } finally {
                c.rollback();
            }
            assertEquals(before,db.number("SELECT COUNT(*) FROM messages WHERE recipient=2"));
            assertEquals(start,ReaderDesk.lock(c,2));
            assertEquals(1,ReaderDesk.occupied(c,2));
            assertThrows(BusinessException.class,()->ReaderDesk.requireCode(c,2));
            c.rollback();
        }
    }

    @Test void lateReturnBreaksStreakBeforePenaltyDay() throws Exception {
        try (var c = DBUtil.getConnection()) {
            assertEquals("library_demo_db", c.getCatalog(), "只在隔离演示库执行");
            c.setAutoCommit(false);
            var db = DeskDao.join(c);
            try {
                ReaderDesk.lock(c, 2);
                db.update("UPDATE readers SET streak=4 WHERE user_id=2");
                db.update("INSERT INTO borrow_records(user_id,book_id,borrowed_at,due_date,returned_at) "
                        + "VALUES(2,1,'2026-06-01','2026-06-15','2026-06-18')");
                long id = db.number("SELECT LAST_INSERT_ID()");
                CreditService.settleReturn(c, 2, id);
                assertEquals(0, db.number("SELECT streak FROM readers WHERE user_id=2"));
                assertEquals(3, ReaderDesk.lock(c, 2));
                assertEquals(0, db.number("SELECT penalized+0 FROM borrow_records WHERE id=?", id));
            } finally {
                c.rollback();
            }
        }
    }

    @Test void mixedInboxSelectionRollsBackAndCannotRecallSystemMail() throws Exception {
        try (var c = DBUtil.getConnection()) {
            assertEquals("library_demo_db", c.getCatalog(), "只在隔离演示库执行");
        }
        var service = new MessageService();
        String marker = "batch-" + UUID.randomUUID();
        try {
            service.apply(1, true, "send", new String[]{"2", "3", "2"}, marker);
            long mine = DeskDao.transact(db -> db.number(
                    "SELECT id FROM messages WHERE recipient=2 AND body=?", marker));
            long other = DeskDao.transact(db -> db.number(
                    "SELECT id FROM messages WHERE recipient=3 AND body=?", marker));
            long system = DeskDao.transact(db -> {
                db.update("INSERT INTO messages(recipient,body) VALUES(2,?)", marker);
                return db.number("SELECT LAST_INSERT_ID()");
            });
            assertTrue(mine > 0 && other > 0 && system > 0);
            String[] mixed = {Long.toString(mine), Long.toString(other)};
            for (String action : new String[]{"read", "hide"}) {
                assertThrows(BusinessException.class, () -> service.apply(2, false, action, mixed, null));
            }
            assertThrows(BusinessException.class, () -> service.apply(1, true, "recall",
                    new String[]{mixed[0], Long.toString(system)}, null));
            long untouched = DeskDao.transact(db -> db.number(
                    "SELECT COUNT(*) FROM messages WHERE body=? AND hidden=0 AND read_at IS NULL", marker));
            assertEquals(3, untouched);
            String[] own = {mixed[0], Long.toString(system)};
            service.apply(2, false, "read", own, null);
            service.apply(2, false, "read", own, null);
            service.apply(2, false, "hide", own, null);
            assertThrows(BusinessException.class, () -> service.apply(2, false, "read", own, null));
            long hidden = DeskDao.transact(db -> db.number(
                    "SELECT COUNT(*) FROM messages WHERE body=? AND hidden=1 AND read_at IS NOT NULL", marker));
            assertEquals(2, hidden);
            service.apply(1, true, "recall", mixed, null);
            long remaining = DeskDao.transact(db -> db.number(
                    "SELECT COUNT(*) FROM messages WHERE body=?", marker));
            assertEquals(1, remaining);
        } finally {
            DeskDao.transact(db -> db.update("DELETE FROM messages WHERE body=?", marker));
        }
    }
}
