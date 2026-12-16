package com.example.library.dto;

import com.example.library.entity.Book;
import java.util.List;

/** 同一筛选条件下的图书列表与分页信息。 */
public record BookPage(List<Book> books, long total, long number, long pages) {
    public static final int SIZE = 10;

    public static long pageCount(long total) {
        return total == 0 ? 1 : (total - 1) / SIZE + 1;
    }
}
