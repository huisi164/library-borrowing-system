package com.example.library.service;

import com.example.library.dao.impl.DeskDao;
import com.example.library.exception.BusinessException;
import java.sql.Connection;
import java.sql.SQLException;

/** 由 C 的调度与借还事务调用。重复扫描及重复结算不会再次加减分。 */
public final class CreditService {
    private CreditService() {}

    private static void penalize(DeskDao db, long uid, long id) throws SQLException {
        if (db.update("UPDATE borrow_records SET penalized=1 WHERE id=? AND user_id=? AND penalized=0",id,uid)==1) {
            long score = db.number("SELECT credit FROM readers WHERE user_id=? FOR UPDATE", uid);
            db.update("UPDATE readers SET credit=GREATEST(1,credit-1),streak=0 WHERE user_id=?",uid);
            String change = score == 1 ? "信誉分已为最低 1 分，不再扣分。" : "信誉分扣 1 分，现为 " + (score - 1) + " 分。";
            MessageService.notify(db,uid,"借阅记录 #"+id+" 逾期超过 3 天，"+change,"penalty:"+id);
        }
    }

    public static void checkDue(Connection conn, long uid) throws SQLException {
        ReaderDesk.lock(conn,uid);
        checkDue(DeskDao.join(conn),uid);
    }

    // 已登录读者查看消息时也做补查，服务停机期间不丢扣分。
    public static void refresh(long uid) {
        DeskDao.transact(db -> {
            if (db.number("SELECT user_id FROM readers WHERE user_id=? FOR UPDATE",uid)>0) checkDue(db,uid);
            return null;
        });
    }

    private static void checkDue(DeskDao db, long uid) throws SQLException {
        for (var row : db.rows("SELECT id,book_id,due_date,DATEDIFF(CURDATE(),due_date) late,penalized+0 penalty "
                + "FROM borrow_records WHERE user_id=? AND returned_at IS NULL AND due_date<=CURDATE()+INTERVAL 3 DAY FOR UPDATE",uid)) {
            long id = ((Number)row.get("id")).longValue();
            int late = ((Number)row.get("late")).intValue();
            if (late>3 && ((Number)row.get("penalty")).intValue()==0) penalize(db,uid,id);
            var item = db.one("SELECT title FROM books WHERE id=?",row.get("book_id"));
            String label = late>0 ? "已逾期" : late==0 ? "今天到期" : "即将到期";
            String event = late>0 ? "overdue" : late==0 ? "today" : "soon";
            MessageService.notify(db,uid,"《"+item.get("title")+"》"+label+"，应还日为 "+row.get("due_date")+"，请到柜台归还。",
                    event+":"+id+":"+row.get("due_date"));
        }
    }

    /** 在同一事务写入 returned_at 后、归档前调用。按实际归还日期结算。 */
    public static void settleReturn(Connection conn, long uid, long id) throws SQLException {
        int old = ReaderDesk.lock(conn,uid);
        DeskDao db = DeskDao.join(conn);
        var r = db.one("SELECT DATEDIFF(returned_at,due_date) late,credit_settled+0 done "
                + "FROM borrow_records WHERE id=? AND user_id=? AND returned_at IS NOT NULL FOR UPDATE",id,uid);
        if (r == null) throw new BusinessException("未找到该读者的已归还记录");
        if (((Number)r.get("done")).intValue()!=0) return;
        int late = ((Number)r.get("late")).intValue();
        if (late>3) penalize(db,uid,id);
        if (late>0) {
            db.update("UPDATE readers SET streak=0 WHERE user_id=?",uid);
        } else if (db.number("SELECT streak FROM readers WHERE user_id=? FOR UPDATE",uid)==4) {
            db.update("UPDATE readers SET credit=LEAST(5,credit+1),streak=0 WHERE user_id=?",uid);
            if (old<5) MessageService.notify(db,uid,"连续按时归还 5 本，信誉分增加 1 分。","reward:"+id);
        } else {
            db.update("UPDATE readers SET streak=streak+1 WHERE user_id=?",uid);
        }
        db.update("UPDATE borrow_records SET credit_settled=1 WHERE id=?",id);
        MessageService.notify(db,uid,"借阅记录 #"+id+" 已归还，借阅名额已释放。","return:"+id);
    }
}
