package com.example.library.dto;

public final class BorrowRecordView {
    private final long id;
    private final long bookId;
    private final String bookTitle;
    private final String bookAuthor;
    private final String username;
    private final String borrowedAtText;
    private final String dueDateText;
    private final String returnedAtText;
    private final String statusText;
    private final String statusCode;

    public BorrowRecordView(long id, long bookId, String bookTitle, String bookAuthor, String username,
                            String borrowedAtText, String dueDateText, String returnedAtText,
                            String statusText, String statusCode) {
        this.id = id;
        this.bookId = bookId;
        this.bookTitle = bookTitle;
        this.bookAuthor = bookAuthor;
        this.username = username;
        this.borrowedAtText = borrowedAtText;
        this.dueDateText = dueDateText;
        this.returnedAtText = returnedAtText;
        this.statusText = statusText;
        this.statusCode = statusCode;
    }

    public long getId() { return id; }
    public long getBookId() { return bookId; }
    public String getBookTitle() { return bookTitle; }
    public String getBookAuthor() { return bookAuthor; }
    public String getUsername() { return username; }
    public String getBorrowedAtText() { return borrowedAtText; }
    public String getDueDateText() { return dueDateText; }
    public String getReturnedAtText() { return returnedAtText; }
    public String getStatusText() { return statusText; }
    public String getStatusCode() { return statusCode; }
    public boolean isReturnable() { return !"returned".equals(statusCode); }
}
