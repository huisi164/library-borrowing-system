package com.example.library.service;

import com.example.library.dao.impl.DeskDao;
import com.example.library.exception.BusinessException;
import java.sql.SQLException;
import java.util.*;

public final class MessageService {
    /** 供借还事务调用。唯一键重复时不改变原来的已读和删除状态。 */
    public static void deliver(java.sql.Connection conn, long uid, String text, String eventKey) throws SQLException {
        notify(DeskDao.join(conn),uid,text,eventKey);
    }

    static void notify(DeskDao db, long user, String text, String key) throws SQLException {
        if (text == null || text.isBlank() || text.length() > 800)
            throw new BusinessException("消息正文须为 1 至 800 字");
        if (key != null && !key.matches("[A-Za-z0-9:._-]{1,96}"))
            throw new BusinessException("消息事件编号格式无效");
        db.update("INSERT INTO messages(recipient,body,event_key) VALUES(?,?,?) ON DUPLICATE KEY UPDATE id=id",
                user, text, key);
    }

    public long unread(long user) {
        return DeskDao.transact(db -> db.number(
                "SELECT COUNT(*) FROM messages WHERE recipient=? AND hidden=0 AND read_at IS NULL", user));
    }

    public Map<String,Object> list(long user, boolean sent, long page) {
        return DeskDao.transact(db -> {
            String where = sent ? " WHERE m.sender=? " : " WHERE m.recipient=? AND m.hidden=0 ";
            long count = db.number("SELECT COUNT(*) FROM messages m" + where, user);
            long pages = Math.max(1, (count + 9) / 10);
            long current = Math.max(1, Math.min(page, pages));
            var rows = db.rows("SELECT m.id,m.body,m.read_at,DATE_FORMAT(m.created_at,'%Y-%m-%d %H:%i') stamp,"
                    + "u.username recipient_name,a.username sender_name FROM messages m "
                    + "JOIN users u ON u.id=m.recipient LEFT JOIN users a ON a.id=m.sender" + where
                    + "ORDER BY m.id DESC LIMIT 10 OFFSET ?", user, (current-1)*10);
            return Map.<String,Object>of("rows",rows,"pages",pages,"number",current,"total",count,"sent",sent);
        });
    }

    public void apply(long actor, boolean admin, String action, String[] values, String body) {
        if (values == null || values.length == 0 || values.length > 100)
            throw new BusinessException("请选择 1 至 100 位读者或消息");
        // 多个请求选择相同消息时按固定顺序锁行。
        Set<Long> ids = new TreeSet<>();
        for (String raw : values) ids.add(CatalogService.positive(raw, "编号"));
        DeskDao.transact(db -> {
            for (long id : ids) {
                switch (action) {
                    case "send" -> {
                        if (!admin || body == null || body.isBlank() || body.length() > 800)
                            throw new BusinessException("请输入 1 至 800 字的站内消息");
                        if (db.update("INSERT INTO messages(recipient,sender,body) SELECT user_id,?,? FROM readers WHERE user_id=?",
                                actor, body.strip(), id) != 1) throw new BusinessException("读者不存在，请刷新后重试");
                    }
                    case "read" -> {
                        // 已读消息可以重复勾选。先锁定可见行，避免依赖驱动对无变化更新的计数。
                        requireMessage(db.number("SELECT 1 FROM messages WHERE id=? AND recipient=? "
                                + "AND hidden=0 FOR UPDATE", id, actor));
                        db.update("UPDATE messages SET read_at=COALESCE(read_at,NOW()) WHERE id=? AND recipient=?",
                                id, actor);
                    }
                    case "hide" -> requireMessage(db.update(
                            "UPDATE messages SET hidden=1 WHERE id=? AND recipient=? AND hidden=0", id, actor));
                    case "recall" -> {
                        if (!admin) throw new BusinessException("没有撤回权限");
                        requireMessage(db.update("DELETE FROM messages WHERE id=? AND sender=?", id, actor));
                    }
                    default -> throw new BusinessException("请选择有效操作");
                }
            }
            return null;
        });
    }

    private static void requireMessage(long matched) {
        if (matched != 1) {
            throw new BusinessException("所选消息已失效或不可操作，本次未做更改，请刷新后重试。");
        }
    }
}
