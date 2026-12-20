package com.example.library.entity;

import java.io.Serializable;
import java.time.LocalDate;

/** 书目资料与外借门槛，不含库存和上架状态。 */
public record Publication(String isbn, String publisher, LocalDate publishedOn, int minScore)
        implements Serializable {
    public static String compact(String text) {
        return text.replaceAll("[\\p{Zs}\\s-]", "").toUpperCase(java.util.Locale.ROOT);
    }

    public static final Publication DEFAULT = new Publication(null, null, null, 1);
}
