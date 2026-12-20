package com.example.library.service;

import com.example.library.dao.impl.ReaderBookDao.State;
import com.example.library.dto.BookImport.Input;
import com.example.library.entity.Book;
import com.example.library.entity.Publication;
import com.example.library.exception.ValidationException;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PublicationTest {
    @Test void isbnAndDates() {
        assertEquals("080442957X", PublicationRules.isbn("0-8044 2957-x"));
        assertEquals("9780306406157", PublicationRules.isbn("978-0-306-40615-7"));
        for (String bad : List.of("0804429571", "9780306406156", "123", "---"))
            assertThrows(ValidationException.class, () -> PublicationRules.isbn(bad));
        assertNull(PublicationRules.isbn(" "));
        assertThrows(ValidationException.class, () ->
                PublicationRules.parse("", "", "2025-02-29", "1", Publication.DEFAULT));
        assertThrows(ValidationException.class, () ->
                PublicationRules.parse("", "书".repeat(121), "", "1", Publication.DEFAULT));
        assertThrows(ValidationException.class, () ->
                PublicationRules.parse("", "", "", "6", Publication.DEFAULT));
    }

    @Test void missingFieldsPreserveData() {
        var data = PublicationRules.parse("080442957X", "甲", "2024-02-29", "0", Publication.DEFAULT);
        assertEquals(data, PublicationRules.parse(null, null, null, null, data));
        assertEquals(Publication.DEFAULT, PublicationRules.parse("", "", "", "1", data));
    }

    @Test void duplicateIsbnBlocksWholeBatch() {
        var batch = BookImportService.check(List.of(
                new Input(2, "甲", "人", "", "1", "", "080442957X", "社", "2024-01-01", "0"),
                new Input(3, "乙", "人", "", "1", "", "0-80442957-x", "", "", "")), List.of(), List.of());
        assertEquals(1, batch.errors());
        assertFalse(batch.ready());
        assertEquals(0, batch.lines().get(0).data().minScore());
    }

    @Test void priority() {
        Book empty = new Book(1, "书", "人", 1, 0, true);
        assertEquals("我已借阅", ReaderBooks.reason(empty, State.BORROWED, 1, false, 1, 1));
        assertEquals("待领取", ReaderBooks.reason(empty, State.WAITING, 1, false, 1, 1));
        Book book = new Book("书", "人", 1);
        assertEquals("请先申请借阅码", ReaderBooks.reason(book, null, 1, false, 0, 1));
        assertEquals("借阅名额已满", ReaderBooks.reason(book, null, 1, true, 1, 1));
    }
}
