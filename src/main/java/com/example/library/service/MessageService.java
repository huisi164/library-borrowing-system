package com.example.library.service;

import com.example.library.dao.impl.DeskDao;
import com.example.library.dao.impl.MessageDao;
import com.example.library.exception.BusinessException;
import java.sql.SQLException;
import java.util.*;

/** 系统通知和手动消息共用的校验、分页与批量操作。 */
public final class MessageService {
    private static final int PAGE_SIZE = 10;

    /** 供借还事务调用。唯一键重复时不改变原来的已读和删除状态。 */
    public static void deliver(java.sql.Connection conn, long uid, String text, String eventKey) throws SQLException {
        notify(DeskDao.join(conn),uid,text,eventKey);
    }

    static void notify(DeskDao db, long user, String text, String key) throws SQLException {
        if (text == null || text.isBlank() || text.length() > 800)
            throw new BusinessException("消息正文须为 1 至 800 字");
        if (key != null && !key.matches("[A-Za-z0-9:._-]{1,96}"))
            throw new BusinessException("消息事件编号格式无效");
        new MessageDao(db).deliver(user, text, key);
    }

    public long unread(long user) {
        return DeskDao.transact(db -> new MessageDao(db).unread(user));
    }

    public Map<String,Object> list(long user, boolean sent, long page) {
        return DeskDao.transact(db -> {
            var dao = new MessageDao(db);
            long count = dao.count(user, sent);
            long pages = Math.max(1, (count + PAGE_SIZE - 1) / PAGE_SIZE);
            long current = Math.max(1, Math.min(page, pages));
            var rows = dao.page(user, sent, PAGE_SIZE, (current - 1) * PAGE_SIZE);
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
            var dao = new MessageDao(db);
            for (long id : ids) {
                switch (action) {
                    case "send" -> {
                        if (!admin || body == null || body.isBlank() || body.length() > 800)
                            throw new BusinessException("请输入 1 至 800 字的站内消息");
                        if (dao.sendToReader(actor, id, body.strip()) != 1) throw new BusinessException("读者不存在，请刷新后重试");
                    }
                    case "read" -> {
                        // 已读消息可以重复勾选。先锁定可见行，避免依赖驱动对无变化更新的计数。
                        requireMessage(dao.lockVisible(actor, id));
                        dao.markRead(actor, id);
                    }
                    case "hide" -> requireMessage(dao.hide(actor, id));
                    case "recall" -> {
                        if (!admin) throw new BusinessException("没有撤回权限");
                        requireMessage(dao.recall(actor, id));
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
