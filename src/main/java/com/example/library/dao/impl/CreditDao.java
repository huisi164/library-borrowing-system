package com.example.library.dao.impl;

import java.sql.SQLException;
import java.util.List;

/** 信誉与到期检查使用调用方事务，扣分和结算均按借阅记录去重。 */
public final class CreditDao {
    private final DeskDao db;

    public CreditDao(DeskDao db) { this.db = db; }

    public record DueLoan(long id, long bookId, String dueDate, int lateDays, boolean penalized) {}
    public record ReturnedLoan(int lateDays, boolean settled) {}

    public List<Long> dueReaders(int days) throws SQLException {
        return db.rows("SELECT DISTINCT user_id FROM borrow_records "
                + "WHERE returned_at IS NULL AND due_date<=CURDATE()+INTERVAL ? DAY", days)
                .stream().map(row -> ((Number) row.get("user_id")).longValue()).toList();
    }

    public boolean lockReader(long uid) throws SQLException {
        return db.number("SELECT user_id FROM readers WHERE user_id=? FOR UPDATE", uid) > 0;
    }

    public List<DueLoan> lockDueLoans(long uid, int days) throws SQLException {
        return db.rows("SELECT id,book_id,due_date,DATEDIFF(CURDATE(),due_date) late,penalized+0 penalty "
                + "FROM borrow_records WHERE user_id=? AND returned_at IS NULL "
                + "AND due_date<=CURDATE()+INTERVAL ? DAY FOR UPDATE", uid, days)
                .stream().map(row -> new DueLoan(((Number) row.get("id")).longValue(),
                        ((Number) row.get("book_id")).longValue(), row.get("due_date").toString(),
                        ((Number) row.get("late")).intValue(), ((Number) row.get("penalty")).intValue() != 0))
                .toList();
    }

    public String bookTitle(long bookId) throws SQLException {
        return (String) db.one("SELECT title FROM books WHERE id=?", bookId).get("title");
    }

    public ReturnedLoan lockReturn(long uid, long id) throws SQLException {
        var row = db.one("SELECT DATEDIFF(returned_at,due_date) late,credit_settled+0 done "
                + "FROM borrow_records WHERE id=? AND user_id=? AND returned_at IS NOT NULL FOR UPDATE", id, uid);
        return row == null ? null : new ReturnedLoan(((Number) row.get("late")).intValue(),
                ((Number) row.get("done")).intValue() != 0);
    }

    public boolean markPenalized(long uid, long id) throws SQLException {
        return db.update("UPDATE borrow_records SET penalized=1 WHERE id=? AND user_id=? AND penalized=0", id, uid) == 1;
    }

    public long lockScore(long uid) throws SQLException {
        return db.number("SELECT credit FROM readers WHERE user_id=? FOR UPDATE", uid);
    }

    public void deductPoint(long uid) throws SQLException {
        db.update("UPDATE readers SET credit=GREATEST(1,credit-1),streak=0 WHERE user_id=?", uid);
    }

    public long lockStreak(long uid) throws SQLException {
        return db.number("SELECT streak FROM readers WHERE user_id=? FOR UPDATE", uid);
    }

    public void resetStreak(long uid) throws SQLException {
        db.update("UPDATE readers SET streak=0 WHERE user_id=?", uid);
    }

    public void incrementStreak(long uid) throws SQLException {
        db.update("UPDATE readers SET streak=streak+1 WHERE user_id=?", uid);
    }

    public void rewardPoint(long uid) throws SQLException {
        db.update("UPDATE readers SET credit=LEAST(5,credit+1),streak=0 WHERE user_id=?", uid);
    }

    public void markSettled(long id) throws SQLException {
        db.update("UPDATE borrow_records SET credit_settled=1 WHERE id=?", id);
    }
}
