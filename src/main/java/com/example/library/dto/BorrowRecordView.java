package com.example.library.dto;

public final class BorrowRecordView {
    private final String reminder;
    public String getReminder() { return reminder; }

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
                            String statusText, String statusCode, String reminder) {
        this.reminder = reminder;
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
    /** 表单 min 属性使用的借出日期（yyyy-MM-dd）。 */
    public String getBorrowedDateText() {
        return borrowedAtText != null && borrowedAtText.length() >= 10
                ? borrowedAtText.substring(0, 10) : borrowedAtText;
    }
    public String getDueDateText() { return dueDateText; }
    public String getReturnedAtText() { return returnedAtText; }
    public String getStatusText() { return statusText; }
    public String getStatusCode() { return statusCode; }
    /** 未归还（借阅中或逾期）可归还、可编辑应还日期。 */
    public boolean isReturnable() { return !"returned".equals(statusCode); }
    /** 只有已归还记录允许管理员归档删除。 */
    public boolean isDeletable() { return "returned".equals(statusCode); }
}
