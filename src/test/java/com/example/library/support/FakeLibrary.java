package com.example.library.support;

import com.example.library.dao.BookDao;
import com.example.library.dao.BorrowRecordDao;
import com.example.library.dto.BorrowRecordRow;
import com.example.library.dto.BookPage;
import com.example.library.entity.Book;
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
import java.util.Map;

/**
 * 单元测试用的内存替身：模拟图书库存、借阅记录以及连接事务的提交/回滚。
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
        public final int total;
        public int available;
        public boolean active;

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
            return new BookState(id, title, author, total, available, active);
        }
    }

    public static final class RecordState {
        public final long id;
        public final long userId;
        public final long bookId;
        public final LocalDateTime borrowedAt;
        public final LocalDate dueDate;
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
            return new RecordState(id, userId, bookId, borrowedAt, dueDate, returnedAt);
        }
    }

    public static final class Database {
        public final Map<Long, BookState> books = new LinkedHashMap<>();
        public final Map<Long, String> usernames = new LinkedHashMap<>();
        public final List<RecordState> records = new ArrayList<>();
        public final List<String> ops = new ArrayList<>();
        public final Stats stats = new Stats();
        public long nextRecordId = 1L;
        public long nextBookId = 1000L;

        public boolean failNextIncrement;
        public boolean failNextInsertDeadlock;
        public boolean failNextLockDeadlock;
        /** 模拟并发下架：另一请求先完成下架，本次条件更新影响 0 行。 */
        public boolean deactivateRaceToInactive;
        /** 模拟并发删除：另一请求先删除，本次条件更新影响 0 行。 */
        public boolean deactivateRaceToDeleted;
        public int deleteFailureCode;

        private boolean snapshotActive;
        private Map<Long, BookState> snapshotBooks;
        private List<RecordState> snapshotRecords;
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
                snapshotNextRecordId = nextRecordId;
                snapshotActive = true;
            }
        }

        void commit() {
            ops.add("commit");
            stats.commits++;
            snapshotActive = false;
            snapshotBooks = null;
            snapshotRecords = null;
        }

        void rollback() {
            ops.add("rollback");
            stats.rollbacks++;
            if (snapshotActive) {
                books.clear();
                books.putAll(snapshotBooks);
                records.clear();
                records.addAll(snapshotRecords);
                nextRecordId = snapshotNextRecordId;
                snapshotActive = false;
                snapshotBooks = null;
                snapshotRecords = null;
            }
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
            return new Book(state.id, state.title, state.author, state.total, state.available, state.active);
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
        public BookPage searchPage(String keyword, boolean activeOnly, long requestedPage) {
            List<Book> matches = search(keyword, activeOnly);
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
                result.add(new Book(state.id, state.title, state.author, state.total, state.available, state.active));
            }
            return result;
        }

        @Override
        public int insert(Book book) {
            long id = db.nextBookId++;
            db.ops.add("insertBook:" + id);
            db.books.put(id, new BookState(id, book.getTitle(), book.getAuthor(),
                    book.getTotalCopies(), book.getTotalCopies()));
            return 1;
        }

        @Override
        public int updateMeta(long bookId, String title, String author) {
            db.ops.add("updateMeta:" + bookId);
            BookState state = db.books.get(bookId);
            if (state == null) {
                return 0;
            }
            state.title = title;
            state.author = author;
            return 1;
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
            for (RecordState existing : db.records) {
                if (existing.userId == record.getUserId() && existing.bookId == record.getBookId()
                        && existing.returnedAt == null) {
                    throw new DataAccessException("Duplicate entry for key uk_borrow_active_book",
                            new SQLIntegrityConstraintViolationException("Duplicate entry", "23000", 1062));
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
            return 1;
        }

        @Override
        public List<BorrowRecordRow> findByUser(long userId) {
            List<BorrowRecordRow> rows = new ArrayList<>();
            for (RecordState record : db.records) {
                if (record.userId == userId) {
                    rows.add(toRow(record));
                }
            }
            sort(rows);
            return rows;
        }

        @Override
        public List<BorrowRecordRow> findAll() {
            List<BorrowRecordRow> rows = new ArrayList<>();
            for (RecordState record : db.records) {
                rows.add(toRow(record));
            }
            sort(rows);
            return rows;
        }

        private BorrowRecordRow toRow(RecordState record) {
            BookState book = db.books.get(record.bookId);
            return new BorrowRecordRow(record.id, record.userId, record.bookId,
                    db.usernames.get(record.userId),
                    book == null ? "" : book.title,
                    book == null ? "" : book.author,
                    record.borrowedAt, record.dueDate, record.returnedAt);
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
                        db.commit();
                        return null;
                    case "rollback":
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
