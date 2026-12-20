package com.example.library.service;

import com.example.library.dao.impl.DeskDao;
import com.example.library.dto.LoginUser;
import com.example.library.exception.BusinessException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.*;

public final class ReaderDesk {
    private static Map<String,Object> reader(DeskDao db, long uid, boolean lock) throws SQLException {
        var p = db.one("SELECT credit,streak,loan_code FROM readers WHERE user_id=?" + (lock ? " FOR UPDATE" : ""),uid);
        if (p == null) throw new BusinessException("读者不存在，请刷新后重试");
        return p;
    }

    /** 事务首锁。仅返回分数，凭据不暴露给列表页。 */
    public static int lock(Connection conn, long uid) throws SQLException {
        return credit(reader(DeskDao.join(conn),uid,true));
    }

    private static int credit(Map<String,Object> p) {
        return ((Number)p.get("credit")).intValue();
    }

    public static long occupied(Connection conn, long uid) throws SQLException {
        return count(DeskDao.join(conn),uid);
    }

    private static long count(DeskDao db, long uid) throws SQLException {
        return db.number("SELECT (SELECT COUNT(*) FROM borrow_records WHERE user_id=? AND returned_at IS NULL)"
                + "+(SELECT COUNT(*) FROM pickup_holds WHERE user_id=?)",uid,uid);
    }

    /** 仅供本人详情使用。 */
    public Map<String,Object> overview(long uid) {
        return DeskDao.transact(db -> {
            var p = reader(db,uid,false);
            p.put("cap",LoanPolicy.limit(credit(p)));
            p.put("used",count(db,uid));
            p.put("renewLimit",LoanPolicy.renewals(credit(p)));
            p.put("hasCode",p.get("loan_code") != null);
            return p;
        });
    }

    public Map<Long,Map<String,Object>> profiles(List<LoginUser> readers) {
        return DeskDao.transact(db -> {
            Map<Long,Map<String,Object>> result = new HashMap<>();
            if (readers.isEmpty()) return result;
            String markers = String.join(",",Collections.nCopies(readers.size(),"?"));
            var ids = readers.stream().map(LoginUser::getId).toArray();
            for (var row : db.rows("SELECT user_id,credit,loan_code FROM readers WHERE user_id IN ("+markers+")",ids))
                result.put((Long)row.get("user_id"),row);
            return result;
        });
    }

    public void adjust(long uid, int score) {
        LoanPolicy.limit(score);
        DeskDao.transact(db -> {
            int old = credit(reader(db,uid,true));
            if (score != old) {
                db.update("UPDATE readers SET credit=? WHERE user_id=?",score,uid);
                MessageService.notify(db,uid,"管理员将你的信誉分从 "+old+" 分调整为 "+score+" 分，现可同时借 "+LoanPolicy.limit(score)+" 本。",null);
            }
            return null;
        });
    }

    public void issue(long uid) {
        DeskDao.transact(db -> {
            if (reader(db,uid,true).get("loan_code") != null) throw new BusinessException("已有有效借阅码，请勿重复申请");
            for (int i=0;i<5;i++) {
                try {
                    db.update("UPDATE readers SET loan_code=? WHERE user_id=?",LoanPolicy.newCode(),uid);
                    return null;
                } catch (SQLException e) {
                    if (e.getErrorCode()!=1062) throw e;
                }
            }
            throw new BusinessException("暂时无法生成借阅码，请重试");
        });
    }

    private static void validate(String code) {
        if (code == null || !code.matches("[A-Za-z0-9]{10}")) throw new BusinessException("请输入 10 位借阅码，区分大小写");
    }

    private static void verify(DeskDao db, long uid, String code) throws SQLException {
        validate(code);
        if (!code.equals(reader(db,uid,true).get("loan_code"))) throw new BusinessException("借阅码无效或已注销");
    }

    public static void verify(Connection conn, long uid, String code) throws SQLException {
        verify(DeskDao.join(conn),uid,code);
    }

    public static void requireCode(Connection conn, long uid) throws SQLException {
        if (reader(DeskDao.join(conn),uid,true).get("loan_code") == null)
            throw new BusinessException("请先在我的借阅中申请借阅码");
    }

    /** 读者搜索允许无匹配后继续查用户名。借阅码只按完整值、区分大小写查询。 */
    public long findCodeOwner(String code) {
        if (code == null || !code.matches("[A-Za-z0-9]{10}")) return 0;
        return DeskDao.transact(db -> db.number("SELECT user_id FROM readers WHERE loan_code=?", code));
    }

    public long lookup(String code) {
        validate(code);
        long uid = findCodeOwner(code);
        if (uid == 0) throw new BusinessException("借阅码无效或已注销");
        return uid;
    }

    public void revoke(long uid, String code) {
        DeskDao.transact(db -> {
            verify(db,uid,code);
            db.update("UPDATE readers SET loan_code=NULL WHERE user_id=?",uid);
            MessageService.notify(db,uid,"原借阅码已注销。请到“我的借阅”重新申请，原借阅记录不受影响。",null);
            return null;
        });
    }
}
