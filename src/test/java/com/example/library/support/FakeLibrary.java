package com.example.library.support;

import com.example.library.dao.BookDao;
import com.example.library.dao.BorrowRecordDao;
import com.example.library.dto.BorrowRecordRow;
import com.example.library.dto.BookPage;
import com.example.library.entity.Book;
import com.example.library.entity.BookStock;
import com.example.library.entity.Publication;
import com.example.library.entity.BorrowRecord;
import com.example.library.exception.DataAccessException;
import com.example.library.util.ConnectionSource;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 单元测试用的内存替身：模拟图书库存、借阅记录、归档表以及连接事务的提交/回滚。
 * 仅在 src/test/java 中使用，不进入正式构件。
 */
public final class FakeLibrary {
    private FakeLibrary() {}

    public static final class Stats {
        public int beginCalls;
        public int commits;
        public int rollbacks;
        public int closes;
    }

    public static final class BookState {
        public final long id;
        public String title;
        public String author;
        public int total;
        public int available;
        public boolean active;
        public Long categoryId;
        public byte[] cover;

        BookState(long id, String title, String author, int total, int available) {
            this(id, title, author, total, available, true);
        }

        BookState(long id, String title, String author, int total, int available, boolean active) {
            this.id = id;
            this.title = title;
            this.author = author;
            this.total = total;
            this.available = available;
            this.active = active;
        }

        BookState copy() {
            BookState copy = new BookState(id, title, author, total, available, active);
            copy.categoryId = categoryId;
            copy.cover = cover;
            return copy;
        }
    }

    public static final class RecordState {
        public final long id;
        public final long userId;
        public final long bookId;
        public final LocalDateTime borrowedAt;
        public String reminder;
        public LocalDate dueDate;
        public LocalDateTime returnedAt;

        RecordState(long id, long userId, long bookId, LocalDateTime borrowedAt, LocalDate dueDate, LocalDateTime returnedAt) {
            this.id = id;
            this.userId = userId;
            this.bookId = bookId;
            this.borrowedAt = borrowedAt;
            this.dueDate = dueDate;
            this.returnedAt = returnedAt;
        }

        RecordState copy() {
            RecordState copy = new RecordState(id, userId, bookId, borrowedAt, dueDate, returnedAt);
            copy.reminder = reminder;
            return copy;
        }
    }

    public static final class ArchiveState {
        public final long recordId;
        public final long userId;
        public final long bookId;
        public final LocalDateTime borrowedAt;
        public final LocalDate dueDate;
        public final LocalDateTime returnedAt;
        public final LocalDateTime deletedAt;

        ArchiveState(long recordId, long userId, long bookId, LocalDateTime borrowedAt,
                     LocalDate dueDate, LocalDateTime returnedAt, LocalDateTime deletedAt) {
            this.recordId = recordId;
            this.userId = userId;
            this.bookId = bookId;
            this.borrowedAt = borrowedAt;
            this.dueDate = dueDate;
            this.returnedAt = returnedAt;
            this.deletedAt = deletedAt;
        }
    }

    public static final class Database {
        public final Map<Long, BookState> books = new LinkedHashMap<>();
        public final Map<Long, String> usernames = new LinkedHashMap<>();
        public final List<RecordState> records = new ArrayList<>();
        public final Map<Long, ArchiveState> archives = new LinkedHashMap<>();
        public final List<String> ops = new ArrayList<>();
        public final Stats stats = new Stats();
        public long nextRecordId = 1L;
        public long nextBookId = 1000L;

        public boolean failNextIncrement;
        public boolean failNextInsertDeadlock;
        public boolean failNextInsertOtherDuplicate;
        public boolean failNextLockDeadlock;
        /** 模拟并发下架：另一请求先完成下架，本次条件更新影响 0 行。 */
        public boolean deactivateRaceToInactive;
        /** 模拟并发删除：另一请求先删除，本次条件更新影响 0 行。 */
        public boolean deactivateRaceToDeleted;
        public int deleteFailureCode;
        public boolean failNextArchive;
        public boolean failNextDelete;
        public boolean failNextCommit;
        public boolean failNextRollback;
        public boolean simulateReturnBeforeUpdateDueDate;

        private boolean snapshotActive;
        private Map<Long, BookState> snapshotBooks;
        private List<RecordState> snapshotRecords;
        private Map<Long, ArchiveState> snapshotArchives;
        private long snapshotNextRecordId;

        public BookState addBook(long id, String title, String author, int total, int available) {
            BookState state = new BookState(id, title, author, total, available);
            books.put(id, state);
            return state;
        }

        public void addUser(long id, String username) {
            usernames.put(id, username);
        }

        public RecordState addRecord(long id, long userId, long bookId, LocalDateTime borrowedAt,
                                     LocalDate dueDate, LocalDateTime returnedAt) {
            RecordState state = new RecordState(id, userId, bookId, borrowedAt, dueDate, returnedAt);
            records.add(state);
            if (id >= nextRecordId) {
                nextRecordId = id + 1;
            }
            return state;
        }

        public RecordState record(long id) {
            for (RecordState record : records) {
                if (record.id == id) {
                    return record;
                }
            }
            return null;
        }

        public int activeCount(long bookId) {
            int count = 0;
            for (RecordState record : records) {
                if (record.bookId == bookId && record.returnedAt == null) {
                    count++;
                }
            }
            return count;
        }

        /**
         * 模拟另一个已提交事务在编辑与归还竞争时先完成归还：
         * 同时改写当前记录和回滚快照，使本事务回滚后仍保留这次外部的归还结果。
         */
        void applyConcurrentReturn(long recordId, LocalDateTime when) {
            RecordState current = record(recordId);
            if (current != null && current.returnedAt == null) {
                current.returnedAt = when;
            }
            if (snapshotRecords != null) {
                for (RecordState snapshot : snapshotRecords) {
                    if (snapshot.id == recordId && snapshot.returnedAt == null) {
                        snapshot.returnedAt = when;
                    }
                }
            }
        }

        void begin() {
            ops.add("begin");
            if (!snapshotActive) {
                snapshotBooks = new LinkedHashMap<>();
                for (Map.Entry<Long, BookState> entry : books.entrySet()) {
                    snapshotBooks.put(entry.getKey(), entry.getValue().copy());
                }
                snapshotRecords = new ArrayList<>();
                for (RecordState record : records) {
                    snapshotRecords.add(record.copy());
                }
                snapshotArchives = new LinkedHashMap<>();
                for (Map.Entry<Long, ArchiveState> entry : archives.entrySet()) {
                    snapshotArchives.put(entry.getKey(), entry.getValue());
                }
                snapshotNextRecordId = nextRecordId;
                snapshotActive = true;
            }
        }

        void commit() {
            ops.add("commit");
            stats.commits++;
            clearSnapshot();
        }

        void rollback() {
            ops.add("rollback");
            stats.rollbacks++;
            if (snapshotActive) {
                books.clear();
                books.putAll(snapshotBooks);
                records.clear();
                records.addAll(snapshotRecords);
                archives.clear();
                archives.putAll(snapshotArchives);
                nextRecordId = snapshotNextRecordId;
                clearSnapshot();
            }
        }

        private void clearSnapshot() {
            snapshotActive = false;
            snapshotBooks = null;
            snapshotRecords = null;
            snapshotArchives = null;
        }
    }

    public static final class FakeBookDao implements BookDao {
        private final Database db;

        public FakeBookDao(Database db) {
            this.db = db;
        }

        @Override
        public Book findById(long bookId) {
            db.ops.add("findBook:" + bookId);
            BookState state = db.books.get(bookId);
            if (state == null) {
                return null;
            }
            return new Book(state.id, state.title, state.author, state.total, state.available, state.active, state.categoryId, null, state.cover != null);
        }

        @Override
        public byte[] findCover(long bookId, boolean activeOnly) {
            BookState book = db.books.get(bookId);
            return book == null || (activeOnly && !book.active) ? null : book.cover;
        }

        @Override
        public List<Book> searchActive(String keyword) {
            return search(keyword, true);
        }

        @Override
        public List<Book> searchAll(String keyword) {
            return search(keyword, false);
        }

        @Override
        public BookPage searchPage(String keyword, boolean activeOnly, long requestedPage, Long categoryId) {
            List<Book> matches = search(keyword, activeOnly);
            if (categoryId != null) matches.removeIf(book -> !categoryId.equals(book.getCategoryId()));
            long pages = BookPage.pageCount(matches.size());
            long number = Math.min(requestedPage, pages);
            int start = (int) ((number - 1) * BookPage.SIZE);
            int end = Math.min(matches.size(), start + BookPage.SIZE);
            return new BookPage(matches.subList(start, end), matches.size(), number, pages);
        }

        private List<Book> search(String keyword, boolean activeOnly) {
            db.ops.add("search:" + (activeOnly ? "active" : "all") + ":" + keyword);
            List<BookState> states = new ArrayList<>(db.books.values());
            states.sort(Comparator.comparingLong((BookState state) -> state.id).reversed());
            List<Book> result = new ArrayList<>();
            for (BookState state : states) {
                if (activeOnly && !state.active) {
                    continue;
                }
                if (!keyword.isEmpty()
                        && !state.title.contains(keyword) && !state.author.contains(keyword)) {
                    continue;
                }
                result.add(new Book(state.id, state.title, state.author, state.total, state.available, state.active, state.categoryId, null, state.cover != null));
            }
            return result;
        }

        @Override
        public int insert(Book book, byte[] coverJpeg) {
            long id = db.nextBookId++;
            db.ops.add("insertBook:" + id);
            db.books.put(id, new BookState(id, book.getTitle(), book.getAuthor(),
                    book.getTotalCopies(), book.getTotalCopies()));
            db.books.get(id).categoryId = book.getCategoryId();
            db.books.get(id).cover = coverJpeg;
            return 1;
        }

        @Override
        public int updateMeta(long bookId, String title, String author, Long categoryId, byte[] coverJpeg, boolean removeCover) {
            db.ops.add("updateMeta:" + bookId);
            BookState state = db.books.get(bookId);
            if (state == null) {
                return 0;
            }
            state.title = title;
            state.author = author;
            state.categoryId = categoryId;
            if (removeCover || coverJpeg != null) state.cover = coverJpeg;
            return 1;
        }

        @Override
        public BookStock stock(long id) {
            BookState row = db.books.get(id);
            return new BookStock(row.total, row.available, row.total - row.available, 0);
        }

        @Override
        public int updateWithStock(long id, String title, String author, Long categoryId, byte[] cover,
                                   boolean removeCover, Publication data, String expected, int onsite) {
            BookStock next = stock(id).resize(expected, onsite);
            int changed = updateMeta(id, title, author, categoryId, cover, removeCover, data);
            db.books.get(id).available = next.available();
            db.books.get(id).total = next.total();
            return changed;
        }

        @Override
        public int deactivate(long bookId) {
            db.ops.add("deactivate:" + bookId);
            BookState state = db.books.get(bookId);
            if (db.deactivateRaceToInactive && state != null) {
                db.deactivateRaceToInactive = false;
                state.active = false;
                return 0;
            }
            if (db.deactivateRaceToDeleted) {
                db.deactivateRaceToDeleted = false;
                db.books.remove(bookId);
                return 0;
            }
            if (state == null || !state.active) {
                return 0;
            }
            state.active = false;
            return 1;
        }

        @Override
        public long countBorrowHistory(long bookId) {
            db.ops.add("countHistory:" + bookId);
            long count = 0;
            for (RecordState record : db.records) {
                if (record.bookId == bookId) {
                    count++;
                }
            }
            return count;
        }

        @Override
        public int deleteById(long bookId) {
            db.ops.add("deleteBook:" + bookId);
            if (db.deleteFailureCode != 0) {
                throw new DataAccessException("删除图书失败", new SQLIntegrityConstraintViolationException(
                        "simulated constraint", "23000", db.deleteFailureCode));
            }
            for (RecordState record : db.records) {
                if (record.bookId == bookId) {
                    // 对应 MySQL 外键 RESTRICT：仍有借阅记录指向该书时删除失败。
                    throw new DataAccessException("Cannot delete or update a parent row",
                            new SQLIntegrityConstraintViolationException("fk_borrow_book", "23000", 1451));
                }
            }
            return db.books.remove(bookId) == null ? 0 : 1;
        }

        @Override
        public boolean lockById(Connection conn, long bookId) {
            db.ops.add("lock:" + bookId);
            if (db.failNextLockDeadlock) {
                db.failNextLockDeadlock = false;
                throw deadlock();
            }
            return db.books.containsKey(bookId);
        }

        @Override
        public int decrementAvailable(Connection conn, long bookId) {
            db.ops.add("decrement:" + bookId);
            BookState state = db.books.get(bookId);
            if (state == null || state.available <= 0) {
                return 0;
            }
            state.available--;
            return 1;
        }

        @Override
        public int incrementAvailable(Connection conn, long bookId) {
            db.ops.add("increment:" + bookId);
            if (db.failNextIncrement) {
                db.failNextIncrement = false;
                return 0;
            }
            BookState state = db.books.get(bookId);
            if (state == null || state.available >= state.total) {
                return 0;
            }
            state.available++;
            return 1;
        }
    }

    public static final class FakeBorrowRecordDao implements BorrowRecordDao {
        private final Database db;

        public FakeBorrowRecordDao(Database db) {
            this.db = db;
        }

        @Override
        public int insert(Connection conn, BorrowRecord record) {
            db.ops.add("insert:" + record.getUserId() + ":" + record.getBookId());
            if (db.failNextInsertDeadlock) {
                db.failNextInsertDeadlock = false;
                throw deadlock();
            }
            if (db.failNextInsertOtherDuplicate) {
                db.failNextInsertOtherDuplicate = false;
                throw new DataAccessException("Duplicate entry '1' for key 'PRIMARY'",
                        new SQLIntegrityConstraintViolationException(
                                "Duplicate entry '1' for key 'PRIMARY'", "23000", 1062));
            }
            for (RecordState existing : db.records) {
                if (existing.userId == record.getUserId() && existing.bookId == record.getBookId()
                        && existing.returnedAt == null) {
                    throw new DataAccessException("Duplicate entry for key 'borrow_records.uk_borrow_active_book'",
                            new SQLIntegrityConstraintViolationException(
                                    "Duplicate entry for key 'borrow_records.uk_borrow_active_book'", "23000", 1062));
                }
            }
            long id = db.nextRecordId++;
            record.setId(id);
            db.records.add(new RecordState(id, record.getUserId(), record.getBookId(),
                    record.getBorrowedAt(), record.getDueDate(), record.getReturnedAt()));
            return 1;
        }

        @Override
        public Long findBookId(Connection conn, long recordId) {
            db.ops.add("findBookId:" + recordId);
            RecordState record = db.record(recordId);
            return record == null ? null : record.bookId;
        }

        @Override
        public int markReturned(Connection conn, long recordId, LocalDateTime now) {
            db.ops.add("markReturned:" + recordId);
            RecordState record = db.record(recordId);
            if (record == null || record.returnedAt != null) {
                return 0;
            }
            record.returnedAt = now;
            record.reminder = null;
            return 1;
        }

        @Override
        public BorrowRecord findById(Connection conn, long recordId) {
            db.ops.add("findRecord:" + recordId);
            return toEntity(db.record(recordId));
        }

        @Override
        public BorrowRecord lockById(Connection conn, long recordId) {
            db.ops.add("lockRecord:" + recordId);
            return toEntity(db.record(recordId));
        }

        @Override
        public int updateDueDate(Connection conn, long recordId, LocalDate dueDate) {
            db.ops.add("updateDueDate:" + recordId + ":" + dueDate);
            if (db.simulateReturnBeforeUpdateDueDate) {
                db.simulateReturnBeforeUpdateDueDate = false;
                db.applyConcurrentReturn(recordId, LocalDateTime.of(2026, 12, 15, 13, 0));
                return 0;
            }
            RecordState record = db.record(recordId);
            if (record == null || record.returnedAt != null) {
                return 0;
            }
            if (record.dueDate.equals(dueDate)) {
                // 模拟驱动默认 useAffectedRows=true：SET 为相同值影响 0 行
                return 0;
            }
            record.dueDate = dueDate;
            record.reminder = null;
            return 1;
        }

        @Override
        public int archive(Connection conn, BorrowRecord record, LocalDateTime deletedAt) {
            db.ops.add("archive:" + record.getId());
            if (db.failNextArchive) {
                db.failNextArchive = false;
                return 0;
            }
            if (db.archives.containsKey(record.getId())) {
                throw new DataAccessException("Duplicate entry '" + record.getId() + "' for key 'PRIMARY'",
                        new SQLIntegrityConstraintViolationException(
                                "Duplicate entry '" + record.getId() + "' for key 'PRIMARY'", "23000", 1062));
            }
            db.archives.put(record.getId(), new ArchiveState(record.getId(), record.getUserId(), record.getBookId(),
                    record.getBorrowedAt(), record.getDueDate(), record.getReturnedAt(), deletedAt));
            return 1;
        }

        @Override
        public int deleteReturned(Connection conn, long recordId) {
            db.ops.add("delete:" + recordId);
            if (db.failNextDelete) {
                db.failNextDelete = false;
                return 0;
            }
            RecordState record = db.record(recordId);
            if (record == null || record.returnedAt == null) {
                return 0;
            }
            db.records.remove(record);
            return 1;
        }

        @Override
        public int setReminder(long id, String message, LocalDate today) {
            RecordState record = db.record(id);
            if (record == null || record.returnedAt != null || !today.isAfter(record.dueDate)) return 0;
            record.reminder = message;
            return 1;
        }

        @Override
        public BorrowRecordRow findRowById(long recordId) {
            RecordState record = db.record(recordId);
            return record == null ? null : toRow(record);
        }

        @Override
        public long countForReader(long userId, String keyword, String status, LocalDate today) {
            return filterRows(userId, false, keyword, status, today).size();
        }

        @Override
        public List<BorrowRecordRow> findPageForReader(long userId, String keyword, String status, LocalDate today,
                                                       long offset, int limit) {
            return slice(filterRows(userId, false, keyword, status, today), offset, limit);
        }

        @Override
        public long countForAdmin(String keyword, String status, LocalDate today) {
            return filterRows(null, true, keyword, status, today).size();
        }

        @Override
        public List<BorrowRecordRow> findPageForAdmin(String keyword, String status, LocalDate today,
                                                      long offset, int limit) {
            return slice(filterRows(null, true, keyword, status, today), offset, limit);
        }

        private List<BorrowRecordRow> filterRows(Long userId, boolean adminKeyword, String keyword,
                                                 String status, LocalDate today) {
            String effectiveStatus = status == null ? "all" : status;
            String effectiveKeyword = keyword == null ? "" : keyword;
            List<BorrowRecordRow> rows = new ArrayList<>();
            for (RecordState record : db.records) {
                if (userId != null && record.userId != userId) {
                    continue;
                }
                String title = bookTitle(record.bookId);
                String username = db.usernames.get(record.userId);
                if (!effectiveKeyword.isEmpty()) {
                    boolean matches = adminKeyword
                            ? containsIgnoreCase(username, effectiveKeyword) || containsIgnoreCase(title, effectiveKeyword)
                            : containsIgnoreCase(title, effectiveKeyword);
                    if (!matches) {
                        continue;
                    }
                }
                if (!matchesStatus(record, effectiveStatus, today)) {
                    continue;
                }
                rows.add(toRow(record));
            }
            sort(rows);
            return rows;
        }

        private static boolean matchesStatus(RecordState record, String status, LocalDate today) {
            switch (status) {
                case "all":
                    return true;
                case "returned":
                    return record.returnedAt != null;
                case "active":
                    return record.returnedAt == null && !today.isAfter(record.dueDate);
                case "overdue":
                    return record.returnedAt == null && today.isAfter(record.dueDate);
                default:
                    throw new IllegalArgumentException("未知状态筛选：" + status);
            }
        }

        /** 对应 SQL 的按字面匹配：% _ ! 不做通配，仅做大小写不敏感包含判断。 */
        private static boolean containsIgnoreCase(String value, String keyword) {
            return value != null && value.toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT));
        }

        private static List<BorrowRecordRow> slice(List<BorrowRecordRow> rows, long offset, int limit) {
            if (offset >= rows.size() || limit <= 0) {
                return new ArrayList<>();
            }
            int start = (int) offset;
            int end = Math.min(rows.size(), start + limit);
            return new ArrayList<>(rows.subList(start, end));
        }

        private String bookTitle(long bookId) {
            BookState book = db.books.get(bookId);
            return book == null ? "" : book.title;
        }

        private BorrowRecordRow toRow(RecordState record) {
            BookState book = db.books.get(record.bookId);
            return new BorrowRecordRow(record.id, record.userId, record.bookId,
                    db.usernames.get(record.userId),
                    book == null ? "" : book.title,
                    book == null ? "" : book.author,
                    record.borrowedAt, record.dueDate, record.returnedAt, record.reminder);
        }

        private static BorrowRecord toEntity(RecordState record) {
            if (record == null) {
                return null;
            }
            BorrowRecord entity = new BorrowRecord(record.userId, record.bookId, record.borrowedAt,
                    record.dueDate, record.returnedAt);
            entity.setId(record.id);
            return entity;
        }

        private static void sort(List<BorrowRecordRow> rows) {
            rows.sort(Comparator.comparing(BorrowRecordRow::getBorrowedAt, Comparator.reverseOrder())
                    .thenComparing(BorrowRecordRow::getId, Comparator.reverseOrder()));
        }
    }

    public static ConnectionSource connections(Database db) {
        return () -> {
            db.stats.beginCalls++;
            InvocationHandler handler = (proxy, method, args) -> {
                String name = method.getName();
                switch (name) {
                    case "toString":
                        return "FakeConnection";
                    case "hashCode":
                        return System.identityHashCode(proxy);
                    case "equals":
                        return proxy == args[0];
                    case "setAutoCommit":
                        if (!((Boolean) args[0])) {
                            db.begin();
                        }
                        return null;
                    case "getAutoCommit":
                        return true;
                    case "commit":
                        if (db.failNextCommit) {
                            db.failNextCommit = false;
                            db.ops.add("commit-fail");
                            throw new SQLException("commit failed", "HY000", 0);
                        }
                        db.commit();
                        return null;
                    case "rollback":
                        if (db.failNextRollback) {
                            db.failNextRollback = false;
                            db.stats.rollbacks++;
                            db.ops.add("rollback-fail");
                            throw new SQLException("rollback failed", "HY000", 0);
                        }
                        db.rollback();
                        return null;
                    case "close":
                        db.ops.add("close");
                        db.stats.closes++;
                        return null;
                    case "isClosed":
                        return false;
                    default:
                        break;
                }
                Class<?> returnType = method.getReturnType();
                if (returnType == boolean.class) {
                    return false;
                }
                if (returnType == int.class) {
                    return 0;
                }
                if (returnType == long.class) {
                    return 0L;
                }
                return null;
            };
            return (Connection) Proxy.newProxyInstance(FakeLibrary.class.getClassLoader(),
                    new Class<?>[]{Connection.class}, handler);
        };
    }

    private static DataAccessException deadlock() {
        return new DataAccessException("Deadlock found when trying to get lock",
                new SQLException("Deadlock found when trying to get lock; try restarting transaction", "40001", 1213));
    }
}
