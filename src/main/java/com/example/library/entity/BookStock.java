package com.example.library.entity;

import com.example.library.exception.ValidationException;

/** 在馆册数含待领取的书。借出与待取数量由实际业务记录决定。 */
public record BookStock(int total, int available, int borrowed, int held) {
    public int onsite() { return total - borrowed; }
    public int minimum() { return Math.max(held, 1 - borrowed); }
    public int maximum() { return 10_000 - borrowed; }

    public String snapshot() {
        return total + ":" + available + ":" + borrowed + ":" + held;
    }

    public BookStock resize(String expected, int onsite) {
        if (total != available + borrowed + held) {
            throw new ValidationException("库存与借阅记录不一致，请先核对库存。", "onsiteCopies");
        }
        if (!snapshot().equals(expected)) {
            throw new ValidationException("库存已变化，请核对最新数量后重新保存。", "onsiteCopies");
        }
        if (onsite < held) {
            throw new ValidationException("尚有 " + held + " 册待领取，在馆册数不能低于此数量。", "onsiteCopies");
        }
        if (onsite < minimum() || onsite > maximum()) {
            throw new ValidationException("总册数须为 1 至 10000 册，请输入 " + minimum() + " 至 " + maximum() + " 册。", "onsiteCopies");
        }
        return new BookStock(onsite + borrowed, onsite - held, borrowed, held);
    }
}
