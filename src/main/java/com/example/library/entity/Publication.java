package com.example.library.entity;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;

/** 书目资料与外借门槛，不含库存和上架状态。 */
public final class Publication implements Serializable {
    private static final long serialVersionUID = 1L;
    public static final Publication DEFAULT = new Publication();

    private String isbn;
    private String publisher;
    private LocalDate publishedOn;
    private int minScore = 1;

    public Publication() {}

    public Publication(String isbn, String publisher, LocalDate publishedOn, int minScore) {
        this.isbn = isbn;
        this.publisher = publisher;
        this.publishedOn = publishedOn;
        this.minScore = minScore;
    }

    public Publication(Publication source) {
        this(source.isbn, source.publisher, source.publishedOn, source.minScore);
    }

    // 默认值由表单和导入校验共用，不能通过某一本书的修改影响其他书。
    private void requireEditable() {
        if (this == DEFAULT) throw new UnsupportedOperationException("默认出版资料只读");
    }

    public String getIsbn() { return isbn; }
    public void setIsbn(String isbn) { requireEditable(); this.isbn = isbn; }
    public String getPublisher() { return publisher; }
    public void setPublisher(String publisher) { requireEditable(); this.publisher = publisher; }
    public LocalDate getPublishedOn() { return publishedOn; }
    public void setPublishedOn(LocalDate publishedOn) { requireEditable(); this.publishedOn = publishedOn; }
    public int getMinScore() { return minScore; }
    public void setMinScore(int minScore) { requireEditable(); this.minScore = minScore; }

    // 保留原有的出版资料读取接口，供导入预览与校验使用。
    public String isbn() { return isbn; }
    public String publisher() { return publisher; }
    public LocalDate publishedOn() { return publishedOn; }
    public int minScore() { return minScore; }

    @Override public boolean equals(Object other) {
        return other instanceof Publication p && minScore == p.minScore && Objects.equals(isbn, p.isbn)
                && Objects.equals(publisher, p.publisher) && Objects.equals(publishedOn, p.publishedOn);
    }

    @Override public int hashCode() { return Objects.hash(isbn, publisher, publishedOn, minScore); }

    public static String compact(String text) {
        return text.replaceAll("[\\p{Zs}\\s-]", "").toUpperCase(java.util.Locale.ROOT);
    }
}
