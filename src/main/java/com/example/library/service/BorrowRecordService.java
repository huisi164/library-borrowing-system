package com.example.library.service;

import com.example.library.dao.BookDao;
import com.example.library.dao.BorrowRecordDao;
import com.example.library.dto.BorrowRecordPage;
import com.example.library.dto.BorrowRecordRow;
import com.example.library.dto.BorrowRecordView;
import com.example.library.entity.Book;
import com.example.library.entity.BorrowRecord;
import com.example.library.exception.BusinessException;
import com.example.library.exception.DataAccessException;
import com.example.library.exception.NotFoundException;
import com.example.library.exception.ValidationException;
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
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class BorrowRecordService {
    public static final String MSG_BOOK_NOT_FOUND = "图书不存在";
    public static final String MSG_RECORD_NOT_FOUND = "借阅记录不存在";
    public static final String MSG_BOOK_UNAVAILABLE = "图书暂不可借";
    public static final String MSG_DUPLICATE_BORROW = "你已借阅此书，请归还后再借";
    public static final String MSG_ALREADY_RETURNED = "该记录已归还";
    public static final String MSG_CONFLICT = "操作冲突，请重试";
    public static final String MSG_BOOK_DATA_ERROR = "图书数据异常，无法办理归还";
    public static final String MSG_RETURNED_NOT_EDITABLE = "已归还的记录不能编辑";
    public static final String MSG_DELETE_NEEDS_RETURN = "请先归还图书";

    public static final String STATUS_ALL = "all";
    public static final String STATUS_ACTIVE = "active";
    public static final String STATUS_OVERDUE = "overdue";
    public static final String STATUS_RETURNED = "returned";
    public static final int MAX_KEYWORD_LENGTH = 100;

    static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("uuuu-MM-dd")
            .withResolverStyle(ResolverStyle.STRICT);
    private static final Logger LOGGER = Logger.getLogger(BorrowRecordService.class.getName());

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

    public long overdueForReader(long userId) {
        return borrowRecordDao.countForReader(userId, "", STATUS_OVERDUE, LocalDate.now(clock));
    }

    public long overdueForAdmin() {
        return borrowRecordDao.countForAdmin("", STATUS_OVERDUE, LocalDate.now(clock));
    }

    /** 自定义留言可撤销，逾期事实始终由应还日和归还状态决定。 */
    public void changeReminder(long id, String action, String raw) {
        String message = null;
        if ("save".equals(action)) {
            message = raw == null ? "" : raw.strip();
            if (message.isEmpty() || message.length() > 160) {
                throw new ValidationException("催还留言须为 1 至 160 个字符", "message");
            }
        } else if (!"delete".equals(action)) {
            throw new ValidationException("请选择有效的提醒操作", "action");
        }
        if (borrowRecordDao.setReminder(id, message, LocalDate.now(clock)) != 1) {
            throw new BusinessException("记录不存在或已不再逾期，请刷新列表");
        }
    }

    /** 仅供旧版事务回归工具使用。网页申请统一走 CounterService.apply。 */
    @Deprecated
    public void borrow(long userId, long bookId) {
        Book book = bookDao.findById(bookId);
        if (book == null) {
            throw new NotFoundException(MSG_BOOK_NOT_FOUND);
        }
        inTransaction("借阅", "借阅失败", MSG_DUPLICATE_BORROW, conn -> {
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
            return null;
        });
    }

    /** 仅供旧版事务回归工具使用。柜台必须传借阅码并调用 CounterService.giveBack。 */
    @Deprecated
    public void returnBook(long recordId) {
        inTransaction("归还", "归还失败", null, conn -> {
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
            return null;
        });
    }

    /**
     * 仅更新未归还记录的应还日期。日期校验在写库前完成；UPDATE 带 returned_at IS NULL 条件，
     * 与归还并发时若归还先提交，则影响 0 行并回滚提示已归还。库存和归还状态均不会被修改。
     */
    public void updateDueDate(long recordId, String rawDueDate) {
        LocalDate dueDate = parseDueDate(rawDueDate);
        inTransaction("修改应还日期", "修改应还日期失败", null, conn -> {
            BorrowRecord record = borrowRecordDao.findById(conn, recordId);
            if (record == null) {
                throw new NotFoundException(MSG_RECORD_NOT_FOUND);
            }
            if (record.getReturnedAt() != null) {
                throw new BusinessException(MSG_RETURNED_NOT_EDITABLE);
            }
            LocalDate borrowedDate = record.getBorrowedAt().toLocalDate();
            if (dueDate.isBefore(borrowedDate)) {
                throw new ValidationException(
                        "应还日期不能早于借出日期（" + borrowedDate.format(DATE_FORMAT) + "）", "dueDate");
            }
            int updated = borrowRecordDao.updateDueDate(conn, recordId, dueDate);
            if (updated != 1) {
                // 兼容驱动默认 useAffectedRows=true：同值保存返回 0 行时重新加锁确认当前状态。
                BorrowRecord latest = borrowRecordDao.lockById(conn, recordId);
                if (latest == null) {
                    throw new NotFoundException(MSG_RECORD_NOT_FOUND);
                }
                if (latest.getReturnedAt() != null) {
                    // 记录存在但条件更新未命中，只可能是并发归还先提交。
                    throw new BusinessException(MSG_RETURNED_NOT_EDITABLE);
                }
                if (!dueDate.equals(latest.getDueDate())) {
                    throw new DataAccessException("修改应还日期未生效");
                }
            }
            return null;
        });
    }

    /** 管理员编辑表单：只允许未归还记录进入编辑页。 */
    public BorrowRecordView getForEdit(long recordId) {
        BorrowRecordRow row = borrowRecordDao.findRowById(recordId);
        if (row == null) {
            throw new NotFoundException(MSG_RECORD_NOT_FOUND);
        }
        BorrowRecordView view = toView(row, LocalDate.now(clock));
        if (!view.isReturnable()) {
            throw new BusinessException(MSG_RETURNED_NOT_EDITABLE);
        }
        return view;
    }

    /**
     * 归档删除：同一事务内先按 ID 锁定并复核归还状态，写入归档表后从业务表删除。
     * 两步都影响 1 行才提交，任一步失败整体回滚；全程不触碰库存。
     */
    public void deleteReturned(long recordId) {
        inTransaction("删除借阅记录", "删除借阅记录失败", null, conn -> {
            BorrowRecord record = borrowRecordDao.lockById(conn, recordId);
            if (record == null) {
                throw new NotFoundException(MSG_RECORD_NOT_FOUND);
            }
            if (record.getReturnedAt() == null) {
                throw new BusinessException(MSG_DELETE_NEEDS_RETURN);
            }
            LocalDateTime deletedAt = LocalDateTime.now(clock);
            int archived = borrowRecordDao.archive(conn, record, deletedAt);
            if (archived != 1) {
                throw new DataAccessException("归档借阅记录失败");
            }
            int deleted = borrowRecordDao.deleteReturned(conn, recordId);
            if (deleted != 1) {
                throw new DataAccessException("删除借阅记录失败");
            }
            return null;
        });
    }

    /** 读者借阅分页：范围强制限定为当前 Session 用户，忽略任何来自客户端的其他用户 ID。 */
    public BorrowRecordPage listForReader(long userId, String rawKeyword, String rawStatus, String rawPage) {
        String keyword = normalizeKeyword(rawKeyword);
        String status = normalizeStatus(rawStatus);
        long requestedPage = parsePage(rawPage);
        LocalDate today = LocalDate.now(clock);
        long total = borrowRecordDao.countForReader(userId, keyword, status, today);
        long pages = BorrowRecordPage.pageCount(total);
        long page = Math.min(requestedPage, pages);
        List<BorrowRecordRow> rows = total == 0 ? List.of()
                : borrowRecordDao.findPageForReader(userId, keyword, status, today,
                (page - 1) * BorrowRecordPage.SIZE, BorrowRecordPage.SIZE);
        return new BorrowRecordPage(toViews(rows, today), total, page, pages, keyword, status);
    }

    /** 管理员借阅分页：可查看全体读者，关键词匹配读者名或书名。 */
    public BorrowRecordPage listForAdmin(String rawKeyword, String rawStatus, String rawPage) {
        String keyword = normalizeKeyword(rawKeyword);
        String status = normalizeStatus(rawStatus);
        long requestedPage = parsePage(rawPage);
        LocalDate today = LocalDate.now(clock);
        long total = borrowRecordDao.countForAdmin(keyword, status, today);
        long pages = BorrowRecordPage.pageCount(total);
        long page = Math.min(requestedPage, pages);
        List<BorrowRecordRow> rows = total == 0 ? List.of()
                : borrowRecordDao.findPageForAdmin(keyword, status, today,
                (page - 1) * BorrowRecordPage.SIZE, BorrowRecordPage.SIZE);
        return new BorrowRecordPage(toViews(rows, today), total, page, pages, keyword, status);
    }

    private List<BorrowRecordView> toViews(List<BorrowRecordRow> rows, LocalDate today) {
        List<BorrowRecordView> views = new ArrayList<>();
        if (rows == null) {
            return views;
        }
        for (BorrowRecordRow row : rows) {
            views.add(toView(row, today));
        }
        return views;
    }

    private BorrowRecordView toView(BorrowRecordRow row, LocalDate today) {
        String statusText;
        String statusCode;
        if (row.getReturnedAt() != null) {
            statusText = "已归还";
            statusCode = STATUS_RETURNED;
        } else if (today.isAfter(row.getDueDate())) {
            statusText = "已逾期";
            statusCode = STATUS_OVERDUE;
        } else {
            statusText = "借阅中";
            statusCode = STATUS_ACTIVE;
        }
        return new BorrowRecordView(
                row.getId(),
                row.getBookId(),
                row.getBookTitle(),
                row.getBookAuthor(),
                row.getUsername(),
                formatDateTime(row.getBorrowedAt()),
                row.getDueDate() == null ? "" : row.getDueDate().format(DATE_FORMAT),
                formatDateTime(row.getReturnedAt()),
                statusText,
                statusCode, STATUS_OVERDUE.equals(statusCode) ? row.getReminder() : null);
    }

    private static String formatDateTime(LocalDateTime value) {
        return value == null ? "" : value.format(DATE_TIME_FORMAT);
    }

    private static String normalizeKeyword(String rawKeyword) {
        String keyword = rawKeyword == null ? "" : rawKeyword.trim();
        if (keyword.length() > MAX_KEYWORD_LENGTH) {
            throw new ValidationException("搜索关键词不能超过 " + MAX_KEYWORD_LENGTH + " 个字符", "q");
        }
        return keyword;
    }

    private static String normalizeStatus(String rawStatus) {
        if (rawStatus == null) {
            return STATUS_ALL;
        }
        String status = rawStatus.trim();
        if (status.isEmpty()) {
            return STATUS_ALL;
        }
        switch (status) {
            case STATUS_ALL:
            case STATUS_ACTIVE:
            case STATUS_OVERDUE:
            case STATUS_RETURNED:
                return status;
            default:
                throw new ValidationException("状态筛选只能是 all、active、overdue、returned", "status");
        }
    }

    private static long parsePage(String rawPage) {
        if (rawPage == null) {
            return 1L;
        }
        if (!rawPage.matches("[0-9]+")) {
            throw new ValidationException("页码必须是正整数", "page");
        }
        try {
            long page = Long.parseLong(rawPage);
            if (page <= 0) {
                throw new ValidationException("页码必须是正整数", "page");
            }
            return page;
        } catch (NumberFormatException e) {
            throw new ValidationException("页码过大", "page");
        }
    }

    private static LocalDate parseDueDate(String rawDueDate) {
        if (rawDueDate == null || rawDueDate.trim().isEmpty()) {
            throw new ValidationException("应还日期不能为空，请按 yyyy-MM-dd 填写", "dueDate");
        }
        String value = rawDueDate.trim();
        if (!value.matches("\\d{4}-\\d{2}-\\d{2}")) {
            throw new ValidationException("应还日期格式应为 yyyy-MM-dd，例如 2026-12-30", "dueDate");
        }
        try {
            return LocalDate.parse(value, DATE_FORMAT);
        } catch (DateTimeParseException e) {
            throw new ValidationException("应还日期不是有效日期，请检查年月日", "dueDate");
        }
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

    /**
     * 统一事务边界：任何失败只尝试一次回滚。回滚成功后业务异常原样上抛、死锁转重试提示、
     * 重复借阅仅认 uk_borrow_active_book；回滚失败或提交失败一律按数据库故障转
     * DataAccessException，并用 suppressed 保留回滚异常，原始异常保留为 cause。
     */
    private <T> T inTransaction(String action, String fallbackMessage, String duplicateMessage,
                                TransactionBody<T> body) {
        Connection conn = openConnection();
        boolean commitAttempted = false;
        try {
            conn.setAutoCommit(false);
            T result = body.execute(conn);
            commitAttempted = true;
            conn.commit();
            return result;
        } catch (RuntimeException | SQLException failure) {
            if (commitAttempted) {
                LOGGER.log(Level.SEVERE, action + "提交事务失败", failure);
            }
            SQLException rollbackFailure = rollbackQuietly(conn);
            if (rollbackFailure != null) {
                LOGGER.log(Level.SEVERE, action + "回滚事务失败", rollbackFailure);
                DataAccessException translated = new DataAccessException(fallbackMessage, failure);
                translated.addSuppressed(rollbackFailure);
                throw translated;
            }
            throw translateFailure(failure, fallbackMessage, duplicateMessage);
        } finally {
            closeQuietly(conn);
        }
    }

    /** 仅在确认回滚成功后调用：业务异常原样上抛，唯一键/死锁按条件转换，其余按数据库故障处理。 */
    private static RuntimeException translateFailure(Throwable failure, String fallbackMessage,
                                                     String duplicateMessage) {
        if (failure instanceof SQLException sqlFailure) {
            LOGGER.log(Level.SEVERE, "数据库操作失败", sqlFailure);
            return new DataAccessException(fallbackMessage, sqlFailure);
        }
        RuntimeException original = (RuntimeException) failure;
        if (original instanceof BusinessException || original instanceof NotFoundException) {
            return original;
        }
        if (original instanceof DataAccessException dataAccess) {
            if (duplicateMessage != null && isDuplicateKey(dataAccess)) {
                return new BusinessException(duplicateMessage, dataAccess);
            }
            if (isRetryableConflict(dataAccess)) {
                return new BusinessException(MSG_CONFLICT, dataAccess);
            }
            return dataAccess;
        }
        if (isRetryableConflict(original)) {
            return new BusinessException(MSG_CONFLICT, original);
        }
        return new DataAccessException(fallbackMessage, original);
    }

    /** 只有 MySQL 1062 等唯一键冲突且消息明确命中 uk_borrow_active_book 才返回 true。 */
    private static boolean isDuplicateKey(Throwable error) {
        for (SQLException sql : allSqlExceptions(error)) {
            if (!isDuplicateSql(sql)) {
                continue;
            }
            String message = sql.getMessage();
            if (message != null && message.contains("uk_borrow_active_book")) {
                return true;
            }
        }
        return false;
    }

    private static boolean isDuplicateSql(SQLException sql) {
        if (sql.getErrorCode() == 1062 || "23505".equals(sql.getSQLState())) {
            return true;
        }
        // 测试替身可能省略错误码，只在明确的完整性约束异常上按 SQLState 23000 识别
        return sql instanceof SQLIntegrityConstraintViolationException
                && sql.getErrorCode() == 0 && "23000".equals(sql.getSQLState());
    }

    private static boolean isRetryableConflict(Throwable error) {
        for (SQLException sql : allSqlExceptions(error)) {
            if (sql.getErrorCode() == 1213 || "40001".equals(sql.getSQLState())) {
                return true;
            }
        }
        return false;
    }

    private static List<SQLException> allSqlExceptions(Throwable error) {
        List<SQLException> found = new ArrayList<>();
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        java.util.ArrayDeque<Throwable> pending = new java.util.ArrayDeque<>();
        if (error != null) {
            pending.push(error);
        }
        while (!pending.isEmpty()) {
            Throwable current = pending.pop();
            if (!visited.add(current)) {
                continue;
            }
            if (current instanceof SQLException sql) {
                found.add(sql);
                if (sql.getNextException() != null) {
                    pending.push(sql.getNextException());
                }
            }
            if (current.getCause() != null) {
                pending.push(current.getCause());
            }
        }
        return found;
    }

    /** 返回 null 表示回滚成功；非 null 为回滚异常，由调用方附加到原始异常。 */
    private static SQLException rollbackQuietly(Connection conn) {
        if (conn == null) {
            return null;
        }
        try {
            conn.rollback();
            return null;
        } catch (SQLException e) {
            return e;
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

    @FunctionalInterface
    private interface TransactionBody<T> {
        T execute(Connection conn) throws SQLException;
    }
}
