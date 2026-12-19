package com.example.library.service;

import com.example.library.dao.impl.DeskDao;
import com.example.library.exception.BusinessException;
import com.example.library.util.DBUtil;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** 仅手动运行，要求 01+02 初始化的独立 library_demo_db。测试最终回滚。 */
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
                    CreditService.settleReturn(c,2,db.number("SELECT LAST_INSERT_ID()"));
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
}
