package com.example.library.entity;

public final class Book {
    private final long id;
    private final String title;
    private final String author;
    private final int totalCopies;
    private final int availableCopies;
    private final boolean active;

    public Book(long id, String title, String author, int totalCopies, int availableCopies, boolean active) {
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
