package com.example.library.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.library.dto.BookForm;
import com.example.library.dto.BookPage;
import com.example.library.entity.Book;
import com.example.library.entity.BookStock;
import com.example.library.exception.BusinessException;
import com.example.library.exception.NotFoundException;
import com.example.library.exception.ValidationException;
import com.example.library.support.FakeLibrary;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BookServiceTest {
    private FakeLibrary.Database db;
    private BookService service;

    @Test
    void categoryAndKeywordShareReaderScopeAndPageCount() {
        db.books.get(1L).categoryId = 7L;
        db.books.get(3L).categoryId = 7L;
        assertEquals(1, service.searchForReader("系统", "2", "7").total());
        assertEquals(2, service.searchForAdmin("系统", "1", "7").total());
        assertEquals(0, service.searchForReader("算法", "1", "7").total());
        assertThrows(ValidationException.class, () -> service.searchForAdmin("", "1", "0"));
    }

    @Test
    void missingCategoryPreservesAssignmentButEmptyClearsIt() {
        db.books.get(1L).categoryId = 7L;
        BookForm form = BookForm.of(1, "新书", "作者", 100);
        service.update(1, form);
        assertEquals(7L, service.requireBook(1).getCategoryId());
        form.setCategoryId("");
        service.update(1, form);
        assertEquals(null, service.requireBook(1).getCategoryId());
        assertEquals(2, service.requireBook(1).getTotalCopies());
    }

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
    void onsiteIncludesHoldsAndExcludesLoans() {
        BookStock original = new BookStock(6, 2, 3, 1);
        assertEquals(3, original.onsite());
        assertEquals(new BookStock(4, 0, 3, 1), original.resize(original.snapshot(), 1));
        assertEquals(new BookStock(8, 4, 3, 1), original.resize(original.snapshot(), 5));
        assertThrows(ValidationException.class, () -> original.resize(original.snapshot(), 0));
        assertThrows(ValidationException.class, () -> original.resize(original.snapshot(), 9998));
        assertThrows(ValidationException.class, () -> original.resize("6:2:4:0", 4));
        assertThrows(ValidationException.class, () -> new BookStock(6, 2, 1, 1).resize("6:2:1:1", 2));
    }

    @Test
    void stockEditKeepsOutstandingLoanAndRejectsStaleForm() {
        BookForm form = form("借出一本", "作者", "999");
        form.setOnsiteCopies("4");
        form.setStockSnapshot(service.stock(2).snapshot());
        service.update(2, form);
        assertEquals(new BookStock(5, 4, 1, 0), service.stock(2));
        form.setTitle("不能覆盖");
        assertThrows(ValidationException.class, () -> service.update(2, form));
        assertEquals("借出一本", service.requireBook(2).getTitle());
        form.setStockSnapshot(service.stock(2).snapshot());
        form.setOnsiteCopies("0");
        service.update(2, form);
        assertEquals(new BookStock(1, 0, 1, 0), service.stock(2));
    }

    @Test
    void stockEditRequiresValidQuantityAndSnapshot() {
        BookForm form = form("书", "作者", "1");
        form.setOnsiteCopies("3");
        assertThrows(ValidationException.class, () -> service.update(1, form));
        form.setStockSnapshot(service.stock(1).snapshot());
        for (String raw : List.of("", "0", "-2", "1.5", "10001", "100000")) {
            form.setOnsiteCopies(raw);
            assertThrows(ValidationException.class, () -> service.update(1, form));
        }
        assertEquals(2, service.stock(1).available());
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

    @Test
    void deactivateLosingTheRaceReportsAlreadyInactive() {
        db.deactivateRaceToInactive = true;

        BusinessException error = assertThrows(BusinessException.class, () -> service.deactivate(1L));

        assertEquals(BookService.MSG_ALREADY_INACTIVE, error.getMessage());
        assertFalse(db.books.get(1L).active);
    }

    @Test
    void deactivateWhenRowVanishesIsNotFound() {
        db.deactivateRaceToDeleted = true;

        assertThrows(NotFoundException.class, () -> service.deactivate(1L));
    }

    @Test
    void deleteRemovesBookWithoutHistory() {
        db.addBook(20L, "可删图书", "B组", 1, 1);

        service.delete(20L);

        assertFalse(db.books.containsKey(20L));
        assertTrue(db.ops.contains("deleteBook:20"));
    }

    @Test
    void deleteRejectsBookWithBorrowHistory() {
        db.addRecord(1L, 2L, 1L, LocalDateTime.of(2026, 12, 1, 9, 0), LocalDate.of(2026, 12, 15), null);

        BusinessException error = assertThrows(BusinessException.class, () -> service.delete(1L));

        assertEquals(BookService.MSG_HAS_BORROW_HISTORY, error.getMessage());
        assertTrue(db.books.containsKey(1L));
        assertFalse(db.ops.contains("deleteBook:1"));
    }

    @Test
    void titleAuthorAndStockAcceptExactLimits() {
        service.create(form("书".repeat(200), "名".repeat(100), "10000"));
        assertEquals(10000, db.books.get(db.nextBookId - 1).available);
        assertThrows(ValidationException.class, () -> service.create(form("书", "名".repeat(101), "1")));
        assertThrows(ValidationException.class, () -> service.create(form("书", "　", "1")));
    }

    @Test
    void deletionRaceReportsOnlyForeignKeyRestrictionsAsHistory() {
        db.deleteFailureCode = 1451;
        BusinessException conflict = assertThrows(BusinessException.class, () -> service.delete(1L));
        assertEquals(BookService.MSG_HAS_BORROW_HISTORY, conflict.getMessage());
        db.deleteFailureCode = 1062;
        assertThrows(com.example.library.exception.DataAccessException.class, () -> service.delete(1L));
        assertTrue(db.books.containsKey(1L));
    }

    @Test
    void deleteMissingBookIsNotFound() {
        assertThrows(NotFoundException.class, () -> service.delete(99L));
    }

    @Test
    void fullWidthSpacesAreTreatedAsBlankOrTrimmed() {
        ValidationException error = assertThrows(ValidationException.class,
                () -> service.create(form("\u3000\u3000", "刘慈欣", "1")));
        assertEquals("title", error.getField());

        service.create(form("\u3000全角空格书\u3000", "\u3000刘慈欣\u3000", "1"));
        FakeLibrary.BookState created = db.books.get(db.nextBookId - 1);
        assertEquals("全角空格书", created.title);
        assertEquals("刘慈欣", created.author);

        // 全角空格关键词去空白后为空，等同于不过滤，读者仍能看到全部在架图书（原有 2 本 + 本次新增 1 本）。
        assertEquals(3, service.searchForReader("\u3000").size());
    }

    @Test
    void totalCopiesRejectsNegativeDecimalOverflowAndUpperBound() {
        for (String raw : List.of("-1", "1.5", "10001", "99999999999999999999")) {
            ValidationException error = assertThrows(ValidationException.class,
                    () -> service.create(form("边界书", "刘慈欣", raw)));
            assertEquals("totalCopies", error.getField());
        }
    }

    @Test
    void paginationFiltersBeforeCountingAndKeepsRolesSeparate() {
        for (long id = 4; id <= 15; id++) {
            db.addBook(id, "书" + id, "分页作者", 1, 1);
        }
        db.books.get(15L).active = false;
        BookPage first = service.searchForReader(" 分页作者 ", null);
        BookPage last = service.searchForReader("分页作者", "2");
        assertEquals(11, first.total());
        assertEquals(10, first.books().size());
        assertEquals(14, first.books().get(0).getId());
        assertEquals(5, first.books().get(9).getId());
        assertEquals(1, last.books().size());
        assertEquals(4, last.books().get(0).getId());
        assertEquals(12, service.searchForAdmin("分页作者", "1").total());
    }

    @Test
    void emptySearchAndOutOfRangePagesAreClamped() {
        BookPage empty = service.searchForReader("不存在", "99");
        assertEquals(0, empty.total());
        assertTrue(empty.books().isEmpty());
        assertEquals(1, empty.number());
        assertEquals(1, service.searchForAdmin("", "9223372036854775807").number());
        assertEquals(1, BookPage.pageCount(10));
        assertEquals(2, BookPage.pageCount(20));
    }

    @Test
    void invalidPageReturnsFieldError() {
        for (String page : List.of("", "0", "-1", "1.2", "abc", "9223372036854775808")) {
            ValidationException error = assertThrows(ValidationException.class,
                    () -> service.searchForReader("", page));
            assertEquals("page", error.getField());
        }
    }

    private static BookForm form(String title, String author, String totalCopies) {
        BookForm form = new BookForm();
        form.setTitle(title);
        form.setAuthor(author);
        form.setTotalCopies(totalCopies);
        return form;
    }
}
