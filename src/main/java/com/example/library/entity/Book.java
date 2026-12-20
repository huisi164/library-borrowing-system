package com.example.library.entity;

public final class Book {
    private final Publication publication;

    public Publication getPublication() { return publication; }
    public String getIsbn() { return publication.isbn(); }
    public String getPublisher() { return publication.publisher(); }
    public java.time.LocalDate getPublishedOn() { return publication.publishedOn(); }
    public int getMinScore() { return publication.minScore(); }

    private final long id;
    private final String title;
    private final String author;
    private final int totalCopies;
    private final int availableCopies;
    private final boolean active;
    private final Long categoryId;
    private final String categoryName;
    private final boolean coverPresent;

    public boolean isCoverPresent() { return coverPresent; }

    public Long getCategoryId() { return categoryId; }
    public String getCategoryName() { return categoryName; }

    /** 新增图书时的便捷构造：id 由数据库生成，初始可借数等于总册数，默认上架。 */
    public Book(String title, String author, int totalCopies) {
        this(0L, title, author, totalCopies, totalCopies, true);
    }

    public Book(long id, String title, String author, int totalCopies, int availableCopies, boolean active) {
        this(id, title, author, totalCopies, availableCopies, active, null, null);
    }

    public Book(long id, String title, String author, int totalCopies, int availableCopies,
                boolean active, Long categoryId, String categoryName) {
        this(id, title, author, totalCopies, availableCopies, active, categoryId, categoryName, false);
    }

    public Book(long id, String title, String author, int totalCopies, int availableCopies,
                boolean active, Long categoryId, String categoryName, boolean coverPresent) {
        this(id, title, author, totalCopies, availableCopies, active, categoryId, categoryName,
                coverPresent, Publication.DEFAULT);
    }

    public Book(long id, String title, String author, int totalCopies, int availableCopies,
                boolean active, Long categoryId, String categoryName, boolean coverPresent, Publication publication) {
        this.publication = publication;
        this.coverPresent = coverPresent;
        this.categoryId = categoryId;
        this.categoryName = categoryName;
        this.id = id;
        this.title = title;
        this.author = author;
        this.totalCopies = totalCopies;
        this.availableCopies = availableCopies;
        this.active = active;
    }

    public long getId() { return id; }
    public String getTitle() { return title; }
    public String getAuthor() { return author; }
    public int getTotalCopies() { return totalCopies; }
    public int getAvailableCopies() { return availableCopies; }
    public boolean isActive() { return active; }
}
