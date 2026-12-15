package com.example.library.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.library.dto.BookForm;
import com.example.library.entity.Book;
import com.example.library.exception.BusinessException;
import com.example.library.exception.NotFoundException;
import com.example.library.exception.ValidationException;
import com.example.library.support.FakeLibrary;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BookServiceTest {
    private FakeLibrary.Database db;
    private BookService service;

    @BeforeEach
    void setUp() {
        db = new FakeLibrary.Database();
        db.addBook(1L, "深入理解计算机系统", "Randal E. Bryant", 2, 2);
        db.addBook(2L, "算法导论", "Thomas H. Cormen", 1, 0);
        db.addBook(3L, "数据库系统概念", "Abraham Silberschatz", 3, 3);
        db.books.get(3L).active = false;
        service = new BookService(new FakeLibrary.FakeBookDao(db));
    }

    @Test
    void readerSearchOnlyReturnsActiveBooks() {
        List<Book> books = service.searchForReader("  ");

        assertEquals(2, books.size());
        assertTrue(books.stream().allMatch(Book::isActive));
    }

    @Test
    void adminSearchReturnsInactiveBooksToo() {
        List<Book> books = service.searchForAdmin("");

        assertEquals(3, books.size());
    }

    @Test
    void searchMatchesTitleOrAuthorAndKeepsNewestFirst() {
        List<Book> books = service.searchForAdmin("算法");

        assertEquals(1, books.size());
        assertEquals("算法导论", books.get(0).getTitle());

        List<Book> byAuthor = service.searchForAdmin("Silberschatz");
        assertEquals(1, byAuthor.size());
        assertEquals(3L, byAuthor.get(0).getId());
    }

    @Test
    void keywordLongerThanLimitIsRejected() {
        String tooLong = "中".repeat(BookService.MAX_KEYWORD_LENGTH + 1);

        ValidationException error = assertThrows(ValidationException.class,
                () -> service.searchForReader(tooLong));
        assertEquals("q", error.getField());
    }

    @Test
    void createTrimsTextAndStartsWithFullStock() {
        BookForm form = form("  三体  ", " 刘慈欣 ", "4");

        service.create(form);

        FakeLibrary.BookState created = db.books.get(db.nextBookId - 1);
        assertEquals("三体", created.title);
        assertEquals("刘慈欣", created.author);
        assertEquals(4, created.total);
        assertEquals(4, created.available);
        assertTrue(created.active);
    }

    @Test
    void createRejectsBlankTitle() {
        ValidationException error = assertThrows(ValidationException.class,
                () -> service.create(form("   ", "刘慈欣", "1")));
        assertEquals("title", error.getField());
    }

    @Test
    void createRejectsNonPositiveCopies() {
        assertThrows(ValidationException.class, () -> service.create(form("三体", "刘慈欣", "0")));
        assertThrows(ValidationException.class, () -> service.create(form("三体", "刘慈欣", "abc")));
        assertThrows(ValidationException.class, () -> service.create(form("三体", "刘慈欣", "")));
    }

    @Test
    void createRejectsOverlongTitle() {
        String title = "书".repeat(BookService.MAX_TITLE_LENGTH + 1);

        assertThrows(ValidationException.class, () -> service.create(form(title, "刘慈欣", "1")));
    }

    @Test
    void updateSavesSameValuesWithoutTouchingStock() {
        BookForm form = form("算法导论", "Thomas H. Cormen", "1");

        service.update(2L, form);

        assertEquals("算法导论", db.books.get(2L).title);
        assertEquals(0, db.books.get(2L).available);
        assertEquals(1, db.books.get(2L).total);
    }

    @Test
    void updateMissingBookIsNotFound() {
        assertThrows(NotFoundException.class, () -> service.update(99L, form("书", "人", "1")));
    }

    @Test
    void deactivateTwiceGivesBusinessError() {
        service.deactivate(1L);
        assertFalse(db.books.get(1L).active);

        BusinessException error = assertThrows(BusinessException.class, () -> service.deactivate(1L));
        assertEquals(BookService.MSG_ALREADY_INACTIVE, error.getMessage());
    }

    @Test
    void deactivateMissingBookIsNotFound() {
        assertThrows(NotFoundException.class, () -> service.deactivate(99L));
    }

    private static BookForm form(String title, String author, String totalCopies) {
        BookForm form = new BookForm();
        form.setTitle(title);
        form.setAuthor(author);
        form.setTotalCopies(totalCopies);
        return form;
    }
}
