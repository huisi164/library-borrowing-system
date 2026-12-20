package com.example.library.dto;

/**
 * 新增和编辑共用的表单回填对象。totalCopies 以字符串接收，便于把非法输入原样回填给用户。
 */
public final class BookForm {
    private String bookId = "";
    // null 表示旧表单未提交该字段，空字符串表示主动取消分类。
    private String categoryId;
    public String getCategoryId() { return categoryId; }
    public void setCategoryId(String value) { categoryId = value; }

    private String isbn;
    public String getIsbn() { return isbn; }
    public void setIsbn(String value) { isbn = value; }

    private String publisher;
    public String getPublisher() { return publisher; }
    public void setPublisher(String value) { publisher = value; }

    private String publishedOn;
    public String getPublishedOn() { return publishedOn; }
    public void setPublishedOn(String value) { publishedOn = value; }

    private String minScore;
    public String getMinScore() { return minScore; }
    public void setMinScore(String value) { minScore = value; }

    private byte[] coverUpload;
    private boolean removeCover;

    public byte[] getCoverUpload() { return coverUpload; }
    public void setCoverUpload(byte[] value) { coverUpload = value; }
    public boolean isRemoveCover() { return removeCover; }
    public void setRemoveCover(boolean value) { removeCover = value; }

    private String title = "";
    private String author = "";
    private String totalCopies = "";
    private String onsiteCopies;
    private String stockSnapshot;

    public String getOnsiteCopies() { return onsiteCopies; }
    public void setOnsiteCopies(String value) { onsiteCopies = value; }
    public String getStockSnapshot() { return stockSnapshot; }
    public void setStockSnapshot(String value) { stockSnapshot = value; }

    public static BookForm empty() {
        return new BookForm();
    }

    public static BookForm of(long bookId, String title, String author, int totalCopies) {
        BookForm form = new BookForm();
        form.bookId = String.valueOf(bookId);
        form.title = title == null ? "" : title;
        form.author = author == null ? "" : author;
        form.totalCopies = String.valueOf(totalCopies);
        return form;
    }

    public String getBookId() { return bookId; }
    public void setBookId(String bookId) { this.bookId = bookId == null ? "" : bookId; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title == null ? "" : title; }

    public String getAuthor() { return author; }
    public void setAuthor(String author) { this.author = author == null ? "" : author; }

    public String getTotalCopies() { return totalCopies; }
    public void setTotalCopies(String totalCopies) { this.totalCopies = totalCopies == null ? "" : totalCopies; }

    /** 编辑态通过在馆册数调整馆藏，忽略客户端提交的总册数和可借数。 */
    public boolean isEdit() {
        return !bookId.isEmpty();
    }
}
