package com.example.library.dao.impl;

import com.example.library.exception.BusinessException;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

/** 在外层事务中工作。定位归属时不加锁，先锁读者和书，再按原主键、归属及图书重读。 */
public final class CounterDao {
    private final DeskDao db;
    public CounterDao(DeskDao db) { this.db = db; }

    public record Owner(long uid, long bookId) {}
    public record Stock(boolean active, int minimum, int available, String title) {}
    public record Loan(int renewals, boolean overdue) {}

    public Owner owner(long id, boolean hold) throws SQLException {
        String table = hold ? "pickup_holds" : "borrow_records";
        var row = db.one("SELECT user_id, book_id FROM " + table + " WHERE id=?", id);
        if (row == null) throw new BusinessException("记录不存在或已处理，请刷新");
        return new Owner(number(row, "user_id"), number(row, "book_id"));
    }

    public static long number(Map<String,Object> row, String key) {
        return ((Number)row.get(key)).longValue();
    }

    public Stock lockBook(long id) throws SQLException {
        var row = db.one("SELECT is_active+0 active,min_score,available_copies,title FROM books WHERE id=? FOR UPDATE", id);
        if (row == null) throw new BusinessException("图书不存在");
        return new Stock(number(row,"active")==1, (int)number(row,"min_score"),
                (int)number(row,"available_copies"), (String)row.get("title"));
    }

    public void checkDuplicate(long uid, long bookId) throws SQLException {
        if (db.number("SELECT id FROM borrow_records WHERE user_id=? AND book_id=? AND returned_at IS NULL FOR UPDATE",
                uid, bookId) != 0) throw new BusinessException("已借阅该书，请勿重复申请");
        if (db.number("SELECT id FROM pickup_holds WHERE user_id=? AND book_id=? FOR UPDATE", uid, bookId) != 0)
            throw new BusinessException("该书待领取，请勿重复申请");
    }

    public long reserve(long uid, long bookId) throws SQLException {
        db.update("INSERT INTO pickup_holds(user_id,book_id,created_at,expires_at) VALUES(?,?,NOW(),NOW()+INTERVAL 48 HOUR)",
                uid, bookId);
        return db.number("SELECT LAST_INSERT_ID()");
    }

    public boolean lockHold(long id, Owner owner) throws SQLException {
        var row = db.one("SELECT (expires_at>NOW())+0 valid FROM pickup_holds " +
                "WHERE id=? AND user_id=? AND book_id=? FOR UPDATE", id, owner.uid(), owner.bookId());
        if (row == null) throw new BusinessException("待取记录已处理，请刷新");
        return number(row,"valid")==1;
    }

    public Loan lockLoan(long id, Owner owner) throws SQLException {
        var row = db.one("SELECT renewals,(due_date<CURDATE())+0 late FROM borrow_records "
                + "WHERE id=? AND user_id=? AND book_id=? AND returned_at IS NULL FOR UPDATE",
                id, owner.uid(), owner.bookId());
        if (row == null) throw new BusinessException("该记录已归还或不存在");
        return new Loan((int)number(row,"renewals"), number(row,"late")==1);
    }

    public List<Map<String,Object>> holds(long uid) throws SQLException {
        return db.rows("SELECT h.id,b.title,DATE_FORMAT(h.expires_at,'%Y-%m-%d %H:%i:%s') deadline "
                + "FROM pickup_holds h JOIN books b ON b.id=h.book_id WHERE h.user_id=? AND h.expires_at>NOW() "
                + "ORDER BY h.expires_at,h.id", uid);
    }

    public List<Map<String,Object>> loans(long uid) throws SQLException {
        return db.rows("SELECT r.id,b.title,DATE_FORMAT(r.borrowed_at,'%Y-%m-%d %H:%i') started,"
                + "r.due_date,r.renewals,DATEDIFF(r.due_date,CURDATE()) remaining FROM borrow_records r "
                + "JOIN books b ON b.id=r.book_id WHERE r.user_id=? AND r.returned_at IS NULL ORDER BY r.due_date,r.id", uid);
    }

    public int deleteHold(long id, long uid) throws SQLException {
        return db.update("DELETE FROM pickup_holds WHERE id=? AND user_id=?", id, uid);
    }

    public int claimValidHold(long id) throws SQLException {
        return db.update("DELETE FROM pickup_holds WHERE id=? AND expires_at>NOW()", id);
    }

    public int insertLoan(Owner owner, int days) throws SQLException {
        return db.update("INSERT INTO borrow_records(user_id,book_id,borrowed_at,due_date) "
                + "VALUES(?,?,NOW(),CURDATE()+INTERVAL ? DAY)", owner.uid(), owner.bookId(), days);
    }

    public int renew(long id, int days, int used) throws SQLException {
        return db.update("UPDATE borrow_records SET due_date=DATE_ADD(due_date,INTERVAL ? DAY),renewals=renewals+1 "
                + "WHERE id=? AND returned_at IS NULL AND renewals=? AND due_date>=CURDATE()", days, id, used);
    }

    public String dueDate(long id) throws SQLException {
        return db.one("SELECT due_date FROM borrow_records WHERE id=?", id).get("due_date").toString();
    }

    public int markReturned(long id) throws SQLException {
        return db.update("UPDATE borrow_records SET returned_at=NOW() WHERE id=? AND returned_at IS NULL", id);
    }

    public Map<String,Object> readerName(long uid) throws SQLException {
        return db.one("SELECT username FROM users WHERE id=?", uid);
    }

    /** 候选列表不加锁，实际释放前须在对应读者的事务内重新检查。 */
    public List<Map<String,Object>> expiredHolds(long uid, long bookId) throws SQLException {
        return db.rows("SELECT id,user_id,book_id FROM pickup_holds "
                + "WHERE expires_at<=NOW() AND (?=0 OR user_id=? OR book_id=?)", uid, uid, bookId);
    }

    public boolean lockExpiredHold(long id, Owner owner) throws SQLException {
        return db.number("SELECT id FROM pickup_holds WHERE id=? AND user_id=? AND book_id=? "
                + "AND expires_at<=NOW() FOR UPDATE", id, owner.uid(), owner.bookId()) == id;
    }
}
