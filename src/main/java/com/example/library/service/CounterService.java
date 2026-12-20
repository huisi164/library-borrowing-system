package com.example.library.service;

import com.example.library.dao.impl.CounterDao;
import com.example.library.dao.impl.DeskDao;
import com.example.library.dao.impl.JdbcBookDao;
import com.example.library.exception.BusinessException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/** 待取与借阅是两种不同状态。所有写入统一按读者、书、具体记录的顺序加锁。 */
public final class CounterService {
    private static final Logger LOG = Logger.getLogger(CounterService.class.getName());
    private final JdbcBookDao books = new JdbcBookDao();

    private static void requireOne(int rows) {
        if (rows != 1) throw new BusinessException("记录或库存已变化，本次未办理，请刷新重试");
    }

    private static void eligible(CounterDao.Stock book, int credit, long occupied) {
        if (!book.active()) throw new BusinessException("图书已下架，无法申请或领取");
        LoanPolicy.checkLoan(credit, book.minimum(), occupied);
    }

    public long apply(long uid, long bookId) {
        // 清理、扣分独立提交，即使申请不成功也不撤销已到期的处理。
        expire(uid, bookId);
        CreditService.refresh(uid);
        return DeskDao.transact(db -> {
            Connection c = db.connection();
            int credit = ReaderDesk.lock(c, uid);
            ReaderDesk.requireCode(c, uid);
            var dao = new CounterDao(db);
            var book = dao.lockBook(bookId);
            dao.checkDuplicate(uid, bookId);
            eligible(book, credit, ReaderDesk.occupied(c, uid));
            if (book.available() < 1) throw new BusinessException("暂无可借册数");
            requireOne(books.decrementAvailable(c, bookId));
            long id = dao.reserve(uid, bookId);
            MessageService.deliver(c, uid, "《" + book.title() + "》已保留，请在 48 小时内凭借阅码领取。", "hold:" + id);
            return id;
        });
    }

    public void cancel(long uid, long id) {
        boolean expired = DeskDao.transact(db -> {
            var dao = new CounterDao(db);
            var owner = dao.owner(id, true);
            if (uid != owner.uid()) throw new BusinessException("只能取消自己的申请");
            ReaderDesk.lock(db.connection(), uid);
            var book = dao.lockBook(owner.bookId());
            boolean valid = dao.lockHold(id, owner);
            release(db, id, owner, book.title(), !valid);
            return !valid;
        });
        if (expired) throw new BusinessException("待取已超时，库存已释放");
    }

    private void release(DeskDao db, long id, CounterDao.Owner owner, String title, boolean expired) throws SQLException {
        requireOne(db.update("DELETE FROM pickup_holds WHERE id=? AND user_id=?", id, owner.uid()));
        requireOne(books.incrementAvailable(db.connection(), owner.bookId()));
        MessageService.deliver(db.connection(), owner.uid(), "《" + title + "》" +
                (expired ? "超过领取时限，已释放。" : "已取消申请。"), (expired ? "expired:" : "cancel:") + id);
    }

    public void collect(String code, long id) {
        long uid = new ReaderDesk().lookup(code);
        expire(uid, 0);
        CreditService.refresh(uid);
        DeskDao.transact(db -> {
            Connection c = db.connection();
            var dao = new CounterDao(db);
            var owner = dao.owner(id, true);
            int credit = ReaderDesk.lock(c, owner.uid());
            ReaderDesk.verify(c, owner.uid(), code);
            var book = dao.lockBook(owner.bookId());
            if (!dao.lockHold(id, owner)) throw new BusinessException("已超过领取时限");
            eligible(book, credit, ReaderDesk.occupied(c, owner.uid()) - 1);
            // 待取已经扣过库存，领取只转换记录。写入时再次校验截止时刻。
            requireOne(db.update("DELETE FROM pickup_holds WHERE id=? AND expires_at>NOW()", id));
            requireOne(db.update("INSERT INTO borrow_records(user_id,book_id,borrowed_at,due_date) "
                    + "VALUES(?,?,NOW(),CURDATE()+INTERVAL 14 DAY)", owner.uid(), owner.bookId()));
            MessageService.deliver(c, owner.uid(), "已领取《" + book.title() + "》，借期 14 天。", "collect:" + id);
            return null;
        });
    }

    public String renew(long uid, long id, int days, int used) {
        CreditService.refresh(uid);
        return DeskDao.transact(db -> {
            var dao = new CounterDao(db);
            var owner = dao.owner(id, false);
            if (uid != owner.uid()) throw new BusinessException("只能续借自己的图书");
            int score = ReaderDesk.lock(db.connection(), uid);
            var book = dao.lockBook(owner.bookId());
            var loan = dao.lockLoan(id, owner);
            if (loan.renewals() != used) throw new BusinessException("续借次数已变化，请刷新后再试");
            LoanPolicy.checkRenewal(score, loan.renewals(), days, loan.overdue());
            requireOne(db.update("UPDATE borrow_records SET due_date=DATE_ADD(due_date,INTERVAL ? DAY),renewals=renewals+1 "
                    + "WHERE id=? AND returned_at IS NULL AND renewals=? AND due_date>=CURDATE()", days, id, used));
            String date = db.one("SELECT due_date FROM borrow_records WHERE id=?", id).get("due_date").toString();
            String text = "《" + book.title() + "》已续借至 " + date + "，剩余 " + (LoanPolicy.renewals(score)-used-1) + " 次";
            MessageService.deliver(db.connection(), uid, text, "renew:" + id + ":" + (used+1));
            return text;
        });
    }

    public void giveBack(String code, long id) {
        DeskDao.transact(db -> {
            Connection c = db.connection();
            var dao = new CounterDao(db);
            var owner = dao.owner(id, false);
            ReaderDesk.lock(c, owner.uid());
            ReaderDesk.verify(c, owner.uid(), code);
            dao.lockBook(owner.bookId());
            dao.lockLoan(id, owner);
            requireOne(db.update("UPDATE borrow_records SET returned_at=NOW() WHERE id=? AND returned_at IS NULL", id));
            requireOne(books.incrementAvailable(c, owner.bookId()));
            CreditService.settleReturn(c, owner.uid(), id);
            return null;
        });
    }

    public List<Map<String,Object>> holds(long uid) {
        expire(uid, 0);
        return DeskDao.transact(db -> new CounterDao(db).holds(uid));
    }

    public Map<Long,Map<String,Object>> current(long uid) {
        return DeskDao.transact(db -> {
            Map<Long,Map<String,Object>> result = new LinkedHashMap<>();
            for (var row : new CounterDao(db).loans(uid)) result.put(CounterDao.number(row,"id"), row);
            return result;
        });
    }

    public Map<String,Object> lookup(String code) {
        long uid = new ReaderDesk().lookup(code);
        expire(uid, 0);
        CreditService.refresh(uid);
        return DeskDao.transact(db -> {
            ReaderDesk.verify(db.connection(), uid, code);
            var dao = new CounterDao(db);
            var result = db.one("SELECT username FROM users WHERE id=?", uid);
            result.put("holds", dao.holds(uid));
            result.put("loans", dao.loans(uid));
            return result;
        });
    }

    /** 先找候选，再在各自的短事务内复核。0,0 表示后台全量检查。 */
    private void expire(long uid, long bookId) {
        var rows = DeskDao.transact(db -> db.rows("SELECT id,user_id,book_id FROM pickup_holds "
                + "WHERE expires_at<=NOW() AND (?=0 OR user_id=? OR book_id=?)", uid, uid, bookId));
        for (var row : rows) {
            long id = CounterDao.number(row, "id");
            var owner = new CounterDao.Owner(CounterDao.number(row,"user_id"), CounterDao.number(row,"book_id"));
            try {
                DeskDao.transact(db -> {
                    ReaderDesk.lock(db.connection(), owner.uid());
                    var book = new CounterDao(db).lockBook(owner.bookId());
                    if (db.number("SELECT id FROM pickup_holds WHERE id=? AND user_id=? AND book_id=? "
                            + "AND expires_at<=NOW() FOR UPDATE", id, owner.uid(), owner.bookId()) == id)
                        release(db, id, owner, book.title(), true);
                    return null;
                });
            } catch (RuntimeException e) {
                if (uid != 0) throw e;
                LOG.log(Level.WARNING, "待取释放失败，下一轮重试，记录 " + id, e);
            }
        }
    }

    public void scan() {
        expire(0, 0);
        var users = DeskDao.transact(db -> db.rows("SELECT DISTINCT user_id FROM borrow_records "
                + "WHERE returned_at IS NULL AND due_date<=CURDATE()+INTERVAL 3 DAY"));
        for (var row : users) {
            try {
                CreditService.refresh(CounterDao.number(row, "user_id"));
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "到期检查失败，下一轮重试", e);
            }
        }
    }
}
