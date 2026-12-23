package com.example.library.entity;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** 借阅记录实体，未归还时 returnedAt 为空。 */
public final class BorrowRecord implements Serializable {
    private static final long serialVersionUID = 1L;
    public static final int LOAN_DAYS = 14;

    private long id;
    private long userId;
    private long bookId;
    private LocalDateTime borrowedAt;
    private LocalDate dueDate;
    private LocalDateTime returnedAt;

    public BorrowRecord() {}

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
    public void setUserId(long userId) { this.userId = userId; }
    public long getBookId() { return bookId; }
    public void setBookId(long bookId) { this.bookId = bookId; }
    public LocalDateTime getBorrowedAt() { return borrowedAt; }
    public void setBorrowedAt(LocalDateTime borrowedAt) { this.borrowedAt = borrowedAt; }
    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate dueDate) { this.dueDate = dueDate; }
    public LocalDateTime getReturnedAt() { return returnedAt; }
    public void setReturnedAt(LocalDateTime returnedAt) { this.returnedAt = returnedAt; }
}
