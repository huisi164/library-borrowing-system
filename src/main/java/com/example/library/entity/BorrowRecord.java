package com.example.library.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

public final class BorrowRecord {
    public static final int LOAN_DAYS = 14;

    private long id;
    private final long userId;
    private final long bookId;
    private final LocalDateTime borrowedAt;
    private final LocalDate dueDate;
    private final LocalDateTime returnedAt;

    public BorrowRecord(long userId, long bookId, LocalDateTime borrowedAt, LocalDate dueDate, LocalDateTime returnedAt) {
        this.id = 0L;
        this.userId = userId;
        this.bookId = bookId;
        this.borrowedAt = borrowedAt;
        this.dueDate = dueDate;
        this.returnedAt = returnedAt;
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public long getUserId() { return userId; }
    public long getBookId() { return bookId; }
    public LocalDateTime getBorrowedAt() { return borrowedAt; }
    public LocalDate getDueDate() { return dueDate; }
    public LocalDateTime getReturnedAt() { return returnedAt; }
}
