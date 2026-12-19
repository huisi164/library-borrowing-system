package com.example.library.service;

import com.example.library.dao.impl.ReaderBookDao;
import com.example.library.dao.impl.ReaderBookDao.State;
import com.example.library.entity.Book;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 给 JSP 的只读摘要。页面可申请仅用于提示，办理时仍须在事务内重新判断。 */
public record ReaderBooks(int credit, int cap, long used, boolean hasCode, Map<Long, String> reasons) {
    public static ReaderBooks load(long uid, List<Book> books) {
        Map<String, Object> desk = new ReaderDesk().overview(uid);
        int credit = ((Number) desk.get("credit")).intValue();
        int cap = ((Number) desk.get("cap")).intValue();
        long used = ((Number) desk.get("used")).longValue();
        boolean hasCode = Boolean.TRUE.equals(desk.get("hasCode"));
        var states = new ReaderBookDao().states(uid, books);
        Map<Long, String> reasons = new HashMap<>();
        for (Book book : books) {
            String reason = reason(book, states.get(book.getId()), credit, hasCode, used, cap);
            if (reason != null) reasons.put(book.getId(), reason);
        }
        return new ReaderBooks(credit, cap, used, hasCode, Map.copyOf(reasons));
    }

    static String reason(Book book, State state, int credit, boolean hasCode, long used, int cap) {
        if (state == State.BORROWED) return "我已借阅";
        if (state == State.WAITING) return "待领取";
        if (book.getMinScore() == 0) return "仅馆内阅览";
        if (book.getAvailableCopies() == 0) return "暂无可借";
        if (!hasCode) return "请先申请借阅码";
        if (credit < book.getMinScore()) return "信誉分不足";
        if (used >= cap) return "借阅名额已满";
        return null;
    }
}
