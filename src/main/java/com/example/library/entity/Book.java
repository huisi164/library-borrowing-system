package com.example.library.entity;

import java.io.Serializable;
import java.time.LocalDate;

/** 图书实体，页面可直接读取书目、库存与出版资料。 */
public final class Book implements Serializable {
    private static final long serialVersionUID = 1L;
    private long id;
    private String title;
    private String author;
    private int totalCopies;
    private int availableCopies;
    private boolean active;
    private Long categoryId;
    private String categoryName;
    private boolean coverPresent;

    private Publication publication;

    public Book() {
        this(null, null, 0);
    }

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
        setPublication(publication);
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
    public void setId(long id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getAuthor() { return author; }
    public void setAuthor(String author) { this.author = author; }
    public int getTotalCopies() { return totalCopies; }
    public void setTotalCopies(int totalCopies) { this.totalCopies = totalCopies; }
    public int getAvailableCopies() { return availableCopies; }
    public void setAvailableCopies(int availableCopies) { this.availableCopies = availableCopies; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public Long getCategoryId() { return categoryId; }
    public void setCategoryId(Long categoryId) { this.categoryId = categoryId; }
    public String getCategoryName() { return categoryName; }
    public void setCategoryName(String categoryName) { this.categoryName = categoryName; }
    public boolean isCoverPresent() { return coverPresent; }
    public void setCoverPresent(boolean coverPresent) { this.coverPresent = coverPresent; }

    public Publication getPublication() { return publication; }
    public void setPublication(Publication publication) {
        this.publication = publication == null ? new Publication() : new Publication(publication);
    }

    // 供 JSP 和表单直接访问，始终与嵌套出版资料保持一致。
    public String getIsbn() { return publication.getIsbn(); }
    public void setIsbn(String isbn) { publication.setIsbn(isbn); }
    public String getPublisher() { return publication.getPublisher(); }
    public void setPublisher(String publisher) { publication.setPublisher(publisher); }
    public LocalDate getPublishedOn() { return publication.getPublishedOn(); }
    public void setPublishedOn(LocalDate publishedOn) { publication.setPublishedOn(publishedOn); }
    public int getMinScore() { return publication.getMinScore(); }
    public void setMinScore(int minScore) { publication.setMinScore(minScore); }
}
