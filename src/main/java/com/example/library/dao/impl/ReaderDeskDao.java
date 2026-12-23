package com.example.library.dao.impl;

import java.sql.SQLException;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** 读者借阅档案、占用名额及借阅码。锁定档案时使用调用方的事务。 */
public final class ReaderDeskDao {
    private final DeskDao db;

    public ReaderDeskDao(DeskDao db) { this.db = db; }

    public Map<String,Object> reader(long uid, boolean lock) throws SQLException {
        return db.one("SELECT credit,streak,loan_code FROM readers WHERE user_id=?" + (lock ? " FOR UPDATE" : ""), uid);
    }

    public long occupied(long uid) throws SQLException {
        return db.number("SELECT (SELECT COUNT(*) FROM borrow_records WHERE user_id=? AND returned_at IS NULL)"
                + "+(SELECT COUNT(*) FROM pickup_holds WHERE user_id=?)", uid, uid);
    }

    public List<Map<String,Object>> profiles(List<Long> ids) throws SQLException {
        if (ids.isEmpty()) return List.of();
        String markers = String.join(",", Collections.nCopies(ids.size(), "?"));
        return db.rows("SELECT user_id,credit,loan_code FROM readers WHERE user_id IN (" + markers + ")", ids.toArray());
    }

    public void updateCredit(long uid, int score) throws SQLException {
        db.update("UPDATE readers SET credit=? WHERE user_id=?", score, uid);
    }

    public void updateCode(long uid, String code) throws SQLException {
        db.update("UPDATE readers SET loan_code=? WHERE user_id=?", code, uid);
    }

    public long findByCode(String code) throws SQLException {
        return db.number("SELECT user_id FROM readers WHERE loan_code=?", code);
    }
}
