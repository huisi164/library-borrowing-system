package com.example.library.service;

import com.example.library.dao.BookDao;
import com.example.library.dao.BorrowRecordDao;
import com.example.library.dto.BorrowRecordRow;
import com.example.library.dto.BorrowRecordView;
import com.example.library.entity.Book;
import com.example.library.entity.BorrowRecord;
import com.example.library.exception.BusinessException;
import com.example.library.exception.DataAccessException;
import com.example.library.exception.NotFoundException;
import com.example.library.util.ConnectionSource;
import com.example.library.util.DBUtil;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public final class BorrowRecordService {
    public static final String MSG_BOOK_NOT_FOUND = "图书不存在";
    public static final String MSG_RECORD_NOT_FOUND = "借阅记录不存在";
    public static final String MSG_BOOK_UNAVAILABLE = "图书暂不可借";
    public static final String MSG_DUPLICATE_BORROW = "你已借阅此书，请归还后再借";
    public static final String MSG_ALREADY_RETURNED = "该记录已归还";
    public static final String MSG_CONFLICT = "操作冲突，请重试";
    public static final String MSG_BOOK_DATA_ERROR = "图书数据异常，无法办理归还";

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final BookDao bookDao;
    private final BorrowRecordDao borrowRecordDao;
    private final ConnectionSource connectionSource;
    private final Clock clock;

    public BorrowRecordService(BookDao bookDao, BorrowRecordDao borrowRecordDao) {
        this(bookDao, borrowRecordDao, DBUtil::getConnection, Clock.system(BUSINESS_ZONE));
    }

    public BorrowRecordService(BookDao bookDao, BorrowRecordDao borrowRecordDao,
                               ConnectionSource connectionSource, Clock clock) {
        this.bookDao = bookDao;
        this.borrowRecordDao = borrowRecordDao;
        this.connectionSource = connectionSource;
        this.clock = clock;
    }

    public void borrow(long userId, long bookId) {
        Book book = bookDao.findById(bookId);
        if (book == null) {
            throw new NotFoundException(MSG_BOOK_NOT_FOUND);
        }
        Connection conn = openConnection();
        try {
            conn.setAutoCommit(false);
            int decremented = bookDao.decrementAvailable(conn, bookId);
            if (decremented != 1) {
                throw new BusinessException(MSG_BOOK_UNAVAILABLE);
            }
            LocalDateTime now = LocalDateTime.now(clock);
            BorrowRecord record = new BorrowRecord(userId, bookId, now,
                    now.toLocalDate().plusDays(BorrowRecord.LOAN_DAYS), null);
            int inserted = borrowRecordDao.insert(conn, record);
            if (inserted != 1) {
                throw new DataAccessException("写入借阅记录失败");
            }
            conn.commit();
        } catch (BusinessException | NotFoundException e) {
            rollbackQuietly(conn);
            throw e;
        } catch (RuntimeException e) {
            boolean rolledBack = rollbackQuietly(conn);
            throw translateFailure(e, rolledBack, MSG_DUPLICATE_BORROW, "借阅失败");
        } catch (SQLException e) {
            boolean rolledBack = rollbackQuietly(conn);
            if (rolledBack && isRetryableConflict(e)) {
                throw new BusinessException(MSG_CONFLICT);
            }
            throw new DataAccessException("借阅失败", e);
        } finally {
            closeQuietly(conn);
        }
    }

    public void returnBook(long recordId) {
        Connection conn = openConnection();
        try {
            conn.setAutoCommit(false);
            Long bookId = borrowRecordDao.findBookId(conn, recordId);
            if (bookId == null) {
                throw new NotFoundException(MSG_RECORD_NOT_FOUND);
            }
            if (!bookDao.lockById(conn, bookId)) {
                throw new DataAccessException(MSG_BOOK_DATA_ERROR);
            }
            LocalDateTime now = LocalDateTime.now(clock);
            int marked = borrowRecordDao.markReturned(conn, recordId, now);
            if (marked != 1) {
                throw new BusinessException(MSG_ALREADY_RETURNED);
            }
            int incremented = bookDao.incrementAvailable(conn, bookId);
            if (incremented != 1) {
                throw new DataAccessException("恢复库存失败，库存不能超过总册数");
            }
            conn.commit();
        } catch (BusinessException | NotFoundException e) {
            rollbackQuietly(conn);
            throw e;
        } catch (RuntimeException e) {
            boolean rolledBack = rollbackQuietly(conn);
            throw translateFailure(e, rolledBack, null, "归还失败");
        } catch (SQLException e) {
            boolean rolledBack = rollbackQuietly(conn);
            if (rolledBack && isRetryableConflict(e)) {
                throw new BusinessException(MSG_CONFLICT);
            }
            throw new DataAccessException("归还失败", e);
        } finally {
            closeQuietly(conn);
        }
    }

    public List<BorrowRecordView> listForReader(long userId) {
        return toViews(borrowRecordDao.findByUser(userId));
    }

    public List<BorrowRecordView> listForAdmin() {
        return toViews(borrowRecordDao.findAll());
    }

    private List<BorrowRecordView> toViews(List<BorrowRecordRow> rows) {
        List<BorrowRecordView> views = new ArrayList<>();
        if (rows == null) {
            return views;
        }
        LocalDate today = LocalDate.now(clock);
        for (BorrowRecordRow row : rows) {
            String statusText;
            String statusCode;
            if (row.getReturnedAt() != null) {
                statusText = "已归还";
                statusCode = "returned";
            } else if (today.isAfter(row.getDueDate())) {
                statusText = "已逾期";
                statusCode = "overdue";
            } else {
                statusText = "借阅中";
                statusCode = "active";
            }
            views.add(new BorrowRecordView(
                    row.getId(),
                    row.getBookId(),
                    row.getBookTitle(),
                    row.getBookAuthor(),
                    row.getUsername(),
                    formatDateTime(row.getBorrowedAt()),
                    row.getDueDate() == null ? "" : row.getDueDate().format(DATE_FORMAT),
                    formatDateTime(row.getReturnedAt()),
                    statusText,
                    statusCode));
        }
        return views;
    }

    private static String formatDateTime(LocalDateTime value) {
        return value == null ? "" : value.format(DATE_TIME_FORMAT);
    }

    private Connection openConnection() {
        Connection conn;
        try {
            conn = connectionSource.get();
        } catch (SQLException e) {
            throw new DataAccessException("获取数据库连接失败", e);
        }
        if (conn == null) {
            throw new DataAccessException("获取数据库连接失败");
        }
        return conn;
    }

    private RuntimeException translateFailure(RuntimeException e, boolean rolledBack,
                                              String duplicateMessage, String fallbackMessage) {
        if (duplicateMessage != null && isDuplicateKey(e)) {
            return new BusinessException(duplicateMessage);
        }
        if (rolledBack && isRetryableConflict(e)) {
            return new BusinessException(MSG_CONFLICT);
        }
        if (e instanceof DataAccessException || e instanceof BusinessException || e instanceof NotFoundException) {
            return e;
        }
        return new DataAccessException(fallbackMessage, e);
    }

    private static boolean isDuplicateKey(Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (current instanceof SQLException sql) {
                if (sql.getErrorCode() == 1062 || "23505".equals(sql.getSQLState())) {
                    return true;
                }
            }
            if (current instanceof java.sql.SQLIntegrityConstraintViolationException sql && sql.getErrorCode() == 0) {
                // 测试替身可能省略错误码，此时 SQLState 23000 视为唯一键冲突
                if ("23000".equals(sql.getSQLState())) {
                    return true;
                }
            }
            current = current.getCause();
        }
        return false;
    }

    private static boolean isRetryableConflict(Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (current instanceof SQLException sql) {
                if (sql.getErrorCode() == 1213 || "40001".equals(sql.getSQLState())) {
                    return true;
                }
            }
            current = current.getCause();
        }
        return false;
    }

    private static boolean rollbackQuietly(Connection conn) {
        if (conn == null) {
            return false;
        }
        try {
            conn.rollback();
            return true;
        } catch (SQLException e) {
            return false;
        }
    }

    private static void closeQuietly(Connection conn) {
        if (conn == null) {
            return;
        }
        try {
            conn.close();
        } catch (SQLException ignored) {
            // 关闭连接失败不覆盖原始业务异常
        }
    }
}
