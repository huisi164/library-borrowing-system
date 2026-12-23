package com.example.library.dao.impl;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

/** 站内消息按当前用户限制可见范围，所有写入均使用外层事务。 */
public final class MessageDao {
    private final DeskDao db;

    public MessageDao(DeskDao db) { this.db = db; }

    public void deliver(long user, String text, String key) throws SQLException {
        db.update("INSERT INTO messages(recipient,body,event_key) VALUES(?,?,?) ON DUPLICATE KEY UPDATE id=id",
                user, text, key);
    }

    public long unread(long user) throws SQLException {
        return db.number("SELECT COUNT(*) FROM messages WHERE recipient=? AND hidden=0 AND read_at IS NULL", user);
    }

    private static String mailbox(boolean sent) {
        return sent ? " WHERE m.sender=? " : " WHERE m.recipient=? AND m.hidden=0 ";
    }

    public long count(long user, boolean sent) throws SQLException {
        return db.number("SELECT COUNT(*) FROM messages m" + mailbox(sent), user);
    }

    public List<Map<String,Object>> page(long user, boolean sent, int size, long offset) throws SQLException {
        return db.rows("SELECT m.id,m.body,m.read_at,DATE_FORMAT(m.created_at,'%Y-%m-%d %H:%i') stamp,"
                + "u.username recipient_name,a.username sender_name FROM messages m "
                + "JOIN users u ON u.id=m.recipient LEFT JOIN users a ON a.id=m.sender" + mailbox(sent)
                + "ORDER BY m.id DESC LIMIT ? OFFSET ?", user, size, offset);
    }

    public int sendToReader(long sender, long recipient, String body) throws SQLException {
        return db.update("INSERT INTO messages(recipient,sender,body) SELECT user_id,?,? FROM readers WHERE user_id=?",
                sender, body, recipient);
    }

    public long lockVisible(long actor, long id) throws SQLException {
        return db.number("SELECT 1 FROM messages WHERE id=? AND recipient=? AND hidden=0 FOR UPDATE", id, actor);
    }

    public void markRead(long actor, long id) throws SQLException {
        db.update("UPDATE messages SET read_at=COALESCE(read_at,NOW()) WHERE id=? AND recipient=?", id, actor);
    }

    public int hide(long actor, long id) throws SQLException {
        return db.update("UPDATE messages SET hidden=1 WHERE id=? AND recipient=? AND hidden=0", id, actor);
    }

    public int recall(long actor, long id) throws SQLException {
        return db.update("DELETE FROM messages WHERE id=? AND sender=?", id, actor);
    }
}
