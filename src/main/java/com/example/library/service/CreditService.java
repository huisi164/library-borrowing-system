package com.example.library.service;

import com.example.library.dao.impl.CreditDao;
import com.example.library.dao.impl.DeskDao;
import com.example.library.exception.BusinessException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

/** 调度与借还事务共用的信誉规则。重复扫描及重复结算不会再次加减分。 */
public final class CreditService {
    private static final int NOTICE_DAYS = 3;
    private static final int GRACE_DAYS = 3;

    private CreditService() {}

    static List<Long> dueReaders() {
        return DeskDao.transact(db -> new CreditDao(db).dueReaders(NOTICE_DAYS));
    }

    private static void penalize(DeskDao db, long uid, long id) throws SQLException {
        var dao = new CreditDao(db);
        if (!dao.markPenalized(uid, id)) return;
        long score = dao.lockScore(uid);
        dao.deductPoint(uid);
        String change = score == 1 ? "信誉分已为最低 1 分，不再扣分。" : "信誉分扣 1 分，现为 " + (score - 1) + " 分。";
        MessageService.notify(db, uid, "借阅记录 #" + id + " 逾期超过 " + GRACE_DAYS + " 天，" + change, "penalty:" + id);
    }

    public static void checkDue(Connection conn, long uid) throws SQLException {
        ReaderDesk.lock(conn, uid);
        checkDue(DeskDao.join(conn), uid);
    }

    // 已登录读者查看消息时也做补查，服务停机期间不丢扣分。
    public static void refresh(long uid) {
        DeskDao.transact(db -> {
            if (new CreditDao(db).lockReader(uid)) checkDue(db, uid);
            return null;
        });
    }

    private static void checkDue(DeskDao db, long uid) throws SQLException {
        var dao = new CreditDao(db);
        for (var loan : dao.lockDueLoans(uid, NOTICE_DAYS)) {
            int late = loan.lateDays();
            if (late > GRACE_DAYS && !loan.penalized()) penalize(db, uid, loan.id());
            String title = dao.bookTitle(loan.bookId());
            String label = late > 0 ? "已逾期" : late == 0 ? "今天到期" : "即将到期";
            String event = late > 0 ? "overdue" : late == 0 ? "today" : "soon";
            MessageService.notify(db, uid, "《" + title + "》" + label + "，应还日为 " + loan.dueDate() + "，请到柜台归还。",
                    event + ":" + loan.id() + ":" + loan.dueDate());
        }
    }

    /** 在同一事务写入 returned_at 后、归档前调用。按实际归还日期结算。 */
    public static void settleReturn(Connection conn, long uid, long id) throws SQLException {
        int old = ReaderDesk.lock(conn, uid);
        DeskDao db = DeskDao.join(conn);
        var dao = new CreditDao(db);
        var loan = dao.lockReturn(uid, id);
        if (loan == null) throw new BusinessException("未找到该读者的已归还记录");
        if (loan.settled()) return;
        if (loan.lateDays() > GRACE_DAYS) penalize(db, uid, id);
        if (loan.lateDays() > 0) {
            dao.resetStreak(uid);
        } else if (dao.lockStreak(uid) == 4) {
            dao.rewardPoint(uid);
            if (old < 5) MessageService.notify(db, uid, "连续按时归还 5 本，信誉分增加 1 分。", "reward:" + id);
        } else {
            dao.incrementStreak(uid);
        }
        dao.markSettled(id);
        MessageService.notify(db, uid, "借阅记录 #" + id + " 已归还，借阅名额已释放。", "return:" + id);
    }
}
