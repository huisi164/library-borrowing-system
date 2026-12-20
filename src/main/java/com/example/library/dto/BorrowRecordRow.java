package com.example.library.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

public final class BorrowRecordRow {
    private final String reminder;
    public String getReminder() { return reminder; }

    private final long id;
    private final long userId;
    private final long bookId;
    private final String username;
    private final String bookTitle;
    private final String bookAuthor;
    private final LocalDateTime borrowedAt;
    private final LocalDate dueDate;
    private final LocalDateTime returnedAt;

    public BorrowRecordRow(long id, long userId, long bookId, String username, String bookTitle, String bookAuthor,
                           LocalDateTime borrowedAt, LocalDate dueDate, LocalDateTime returnedAt, String reminder) {
        this.reminder = reminder;
        this.id = id;
        this.userId = userId;
        this.bookId = bookId;
        this.username = username;
        this.bookTitle = bookTitle;
        this.bookAuthor = bookAuthor;
        this.borrowedAt = borrowedAt;
        this.dueDate = dueDate;
        this.returnedAt = returnedAt;
    }

    public long getId() { return id; }
    public long getUserId() { return userId; }
    public long getBookId() { return bookId; }
    public String getUsername() { return username; }
    public String getBookTitle() { return bookTitle; }
    public String getBookAuthor() { return bookAuthor; }
    public LocalDateTime getBorrowedAt() { return borrowedAt; }
    public LocalDate getDueDate() { return dueDate; }
    public LocalDateTime getReturnedAt() { return returnedAt; }
}
