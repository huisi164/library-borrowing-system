package com.example.library.tool;

import com.example.library.dao.impl.JdbcBookDao;
import com.example.library.dao.impl.JdbcBorrowRecordDao;
import com.example.library.exception.BusinessException;
import com.example.library.exception.NotFoundException;
import com.example.library.service.BorrowRecordService;
import com.example.library.util.DBUtil;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 并发验收工具：必须连接 library_demo_db，以真实 Service 和各自事务运行。
 * 运行方式见 docs/borrow.md 或任务书第四步的 exec-maven-plugin 命令。
 */
public final class BorrowConcurrencyCheck {
    private static final long BOOK_ONE_COPY = 1L;
    private static final long BOOK_TWO_COPIES = 2L;
    private static final long BOOK_SEED_BORROWED = 3L;
    private static final long READER_1 = 2L;
    private static final long READER_2 = 3L;
    private static final int ROUNDS = 20;

    private static BorrowRecordService service;
    private static BookSnapshot seedSnapshot;
    private static int seedActiveCount;

    private BorrowConcurrencyCheck() {}

    public static void main(String[] args) {
        try {
            checkEnvironment();
            service = new BorrowRecordService(new JdbcBookDao(), new JdbcBorrowRecordDao());
            checkBaseLine();
            seedSnapshot = book(BOOK_SEED_BORROWED);
            seedActiveCount = activeCount(BOOK_SEED_BORROWED);
            System.out.printf("[基线] 该书一册(id=1) total=%d available=%d active=%d%n",
                    book(BOOK_ONE_COPY).total, book(BOOK_ONE_COPY).available, activeCount(BOOK_ONE_COPY));
            System.out.printf("[基线] 该书两册(id=2) total=%d available=%d active=%d%n",
                    book(BOOK_TWO_COPIES).total, book(BOOK_TWO_COPIES).available, activeCount(BOOK_TWO_COPIES));
            System.out.printf("[基线] 种子借阅图书(id=3) total=%d available=%d active=%d%n",
                    seedSnapshot.total, seedSnapshot.available, seedActiveCount);

            scenario1LastCopyRace();
            scenario2DuplicateBorrowRace();
            scenario3DuplicateReturnRace();
            scenario4DuplicateDeleteRace();

            verifySeedPreserved();
            System.out.println("=== ALL CONCURRENCY CHECKS PASSED (4 个场景：借还竞争 3 项 + 归档删除竞争 1 项) ===");
        } catch (Throwable error) {
            System.out.println("=== CONCURRENCY CHECK FAILED ===");
            error.printStackTrace(System.out);
            System.exit(1);
        }
    }

    private static void checkEnvironment() {
        if (blank(System.getenv("LIBRARY_DB_URL"))) {
            throw new IllegalStateException("缺少环境变量 LIBRARY_DB_URL");
        }
        if (blank(System.getenv("LIBRARY_DB_USER"))) {
            throw new IllegalStateException("缺少环境变量 LIBRARY_DB_USER");
        }
        if (blank(System.getenv("LIBRARY_DB_PASSWORD"))) {
            throw new IllegalStateException("缺少环境变量 LIBRARY_DB_PASSWORD");
        }
        // 不打印连接串；以实际连接上的 getCatalog() 与 SELECT DATABASE() 双重确认库名。
        String actual;
        try (Connection conn = DBUtil.getConnection()) {
            actual = DemoDatabaseGuard.requireExpected(conn);
        } catch (IllegalStateException mismatch) {
            throw mismatch;
        } catch (Exception failure) {
            // 连接或元数据查询失败同样停止，不回显可能包含连接串的驱动异常文本。
            throw new IllegalStateException("数据库检查失败，已停止且未执行任何写入（期望库名 "
                    + DemoDatabaseGuard.EXPECTED_DATABASE + "，原因类型 " + failure.getClass().getSimpleName() + "）");
        }
        System.out.println("[环境] 已确认实际数据库 = " + actual);
        System.out.println("[环境] DB 用户 = " + System.getenv("LIBRARY_DB_USER"));
    }

    private static boolean blank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static void checkBaseLine() throws SQLException {
        BookSnapshot one = book(BOOK_ONE_COPY);
        BookSnapshot two = book(BOOK_TWO_COPIES);
        require(one.total == 1 && one.available == 1 && activeCount(BOOK_ONE_COPY) == 0,
                "一册样书基线应为 total=1,available=1,active=0，实际 " + one + ",active=" + activeCount(BOOK_ONE_COPY));
        require(two.total == 2 && two.available == 2 && activeCount(BOOK_TWO_COPIES) == 0,
                "两册样书基线应为 total=2,available=2,active=0，实际 " + two + ",active=" + activeCount(BOOK_TWO_COPIES));
    }

    private static void scenario1LastCopyRace() throws Exception {
        System.out.println("--- 场景1：reader1、reader2 同时借最后 1 册（" + ROUNDS + " 轮）---");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 1; round <= ROUNDS; round++) {
                String label = "场景1 第" + round + "轮";
                Throwable[] results = race(pool,
                        () -> service.borrow(READER_1, BOOK_ONE_COPY),
                        () -> service.borrow(READER_2, BOOK_ONE_COPY), label);

                long winner = results[0] == null ? READER_1 : READER_2;
                List<Throwable> failures = collectFailures(results);
                require(results[0] == null ^ results[1] == null, label + " 必须恰有一次成功，实际结果=" + describe(results));
                requireBusinessFailure(failures.get(0), BorrowRecordService.MSG_BOOK_UNAVAILABLE, label);

                BookSnapshot afterBorrow = book(BOOK_ONE_COPY);
                require(afterBorrow.available == 0, label + " 借出后库存应为 0，实际 " + afterBorrow.available);
                List<Long> activeIds = activeRecordIds(BOOK_ONE_COPY);
                require(activeIds.size() == 1, label + " 未归还记录应为 1 条，实际 " + activeIds.size());
                requireInvariant(BOOK_ONE_COPY, label + " 借出后");

                long recordId = activeIds.get(0);
                service.returnBook(recordId);
                require(book(BOOK_ONE_COPY).available == 1, label + " 归还后库存应恢复为 1");
                require(activeCount(BOOK_ONE_COPY) == 0, label + " 归还后未归还记录应为 0");
                require(returnedAt(recordId) != null, label + " 归还后 returned_at 应已写入");
                requireInvariant(BOOK_ONE_COPY, label + " 归还后");

                // 归还后复借一册，验证唯一键生成列已释放；复借产生的记录也要归还
                service.borrow(winner, BOOK_ONE_COPY);
                List<Long> reborrowIds = activeRecordIds(BOOK_ONE_COPY);
                require(reborrowIds.size() == 1, label + " 复借后未归还记录应为 1 条");
                require(book(BOOK_ONE_COPY).available == 0, label + " 复借后库存应为 0");
                service.returnBook(reborrowIds.get(0));
                require(book(BOOK_ONE_COPY).available == 1 && activeCount(BOOK_ONE_COPY) == 0,
                        label + " 复借归还后基线未恢复");
                requireInvariant(BOOK_ONE_COPY, label + " 复借归还后");

                System.out.printf("[PASS] 场景1 第%02d/%02d轮 成功=1 失败=1(%s) 库存 1→0→1 未归还记录 1→0 复借并归还通过%n",
                        round, ROUNDS, BorrowRecordService.MSG_BOOK_UNAVAILABLE);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private static void scenario2DuplicateBorrowRace() throws Exception {
        System.out.println("--- 场景2：同一读者同时借有 2 册的同一本书（" + ROUNDS + " 轮）---");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 1; round <= ROUNDS; round++) {
                String label = "场景2 第" + round + "轮";
                Throwable[] results = race(pool,
                        () -> service.borrow(READER_1, BOOK_TWO_COPIES),
                        () -> service.borrow(READER_1, BOOK_TWO_COPIES), label);

                List<Throwable> failures = collectFailures(results);
                require(failures.size() == 1, label + " 必须恰有一次失败，实际结果=" + describe(results));
                requireBusinessFailure(failures.get(0), BorrowRecordService.MSG_DUPLICATE_BORROW, label);

                BookSnapshot afterBorrow = book(BOOK_TWO_COPIES);
                require(afterBorrow.available == 1,
                        label + " 失败扣减应回滚，库存只减 1（期望 1，实际 " + afterBorrow.available + "）");
                List<Long> activeIds = activeRecordIdsForUser(READER_1, BOOK_TWO_COPIES);
                require(activeIds.size() == 1,
                        label + " 同一读者同一本书未归还记录应只有 1 条，实际 " + activeIds.size());
                requireInvariant(BOOK_TWO_COPIES, label + " 借出后");

                service.returnBook(activeIds.get(0));
                require(book(BOOK_TWO_COPIES).available == 2, label + " 归还后库存应恢复为 2");
                require(activeCount(BOOK_TWO_COPIES) == 0, label + " 归还后未归还记录应为 0");
                requireInvariant(BOOK_TWO_COPIES, label + " 归还后");

                // 归还后同一读者可复借一册，复借记录也要归还
                service.borrow(READER_1, BOOK_TWO_COPIES);
                List<Long> reborrowIds = activeRecordIdsForUser(READER_1, BOOK_TWO_COPIES);
                require(reborrowIds.size() == 1, label + " 复借后未归还记录应为 1 条");
                require(book(BOOK_TWO_COPIES).available == 1, label + " 复借后库存应为 1");
                service.returnBook(reborrowIds.get(0));
                require(book(BOOK_TWO_COPIES).available == 2 && activeCount(BOOK_TWO_COPIES) == 0,
                        label + " 复借归还后基线未恢复");
                requireInvariant(BOOK_TWO_COPIES, label + " 复借归还后");

                System.out.printf("[PASS] 场景2 第%02d/%02d轮 成功=1 失败=1(%s) 库存 2→1→2 未归还记录 1→0 复借并归还通过%n",
                        round, ROUNDS, BorrowRecordService.MSG_DUPLICATE_BORROW);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private static void scenario3DuplicateReturnRace() throws Exception {
        System.out.println("--- 场景3：同一记录被同时归还（" + ROUNDS + " 轮）---");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 1; round <= ROUNDS; round++) {
                String label = "场景3 第" + round + "轮";
                service.borrow(READER_1, BOOK_ONE_COPY);
                List<Long> activeIds = activeRecordIds(BOOK_ONE_COPY);
                require(activeIds.size() == 1, label + " 准备阶段应只有 1 条未归还记录");
                long recordId = activeIds.get(0);

                Throwable[] results = race(pool,
                        () -> service.returnBook(recordId),
                        () -> service.returnBook(recordId), label);

                List<Throwable> failures = collectFailures(results);
                require(failures.size() == 1, label + " 必须恰有一次归还生效，实际结果=" + describe(results));
                requireBusinessFailure(failures.get(0), BorrowRecordService.MSG_ALREADY_RETURNED, label);

                BookSnapshot afterReturn = book(BOOK_ONE_COPY);
                require(afterReturn.available == 1,
                        label + " 库存只能加 1（期望 1，实际 " + afterReturn.available + "）");
                require(activeCount(BOOK_ONE_COPY) == 0, label + " 归还后未归还记录应为 0");
                require(returnedAt(recordId) != null, label + " returned_at 应已写入");
                requireInvariant(BOOK_ONE_COPY, label + " 归还后");

                System.out.printf("[PASS] 场景3 第%02d/%02d轮 成功=1 失败=1(%s) returned_at 已写入 库存 0→1%n",
                        round, ROUNDS, BorrowRecordService.MSG_ALREADY_RETURNED);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private static void scenario4DuplicateDeleteRace() throws Exception {
        final int deleteRounds = 10;
        System.out.println("--- 场景4：同一已归还记录被并发归档删除（" + deleteRounds + " 轮）---");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 1; round <= deleteRounds; round++) {
                String label = "场景4 第" + round + "轮";
                // 用 reader2 借还 book2 生成一条已归还记录，再并发删除
                service.borrow(READER_2, BOOK_TWO_COPIES);
                List<Long> activeIds = activeRecordIdsForUser(READER_2, BOOK_TWO_COPIES);
                require(activeIds.size() == 1, label + " 准备阶段应有 1 条未归还记录");
                long recordId = activeIds.get(0);
                service.returnBook(recordId);
                BookSnapshot beforeDelete = book(BOOK_TWO_COPIES);
                require(beforeDelete.available == 2, label + " 归还后库存应恢复为 2");

                Throwable[] results = race(pool,
                        () -> service.deleteReturned(recordId),
                        () -> service.deleteReturned(recordId), label);

                List<Throwable> failures = collectFailures(results);
                require(failures.size() == 1, label + " 必须恰有一次删除成功，实际结果=" + describe(results));
                Throwable failure = failures.get(0);
                require(failure instanceof NotFoundException
                                && BorrowRecordService.MSG_RECORD_NOT_FOUND.equals(failure.getMessage()),
                        label + " 后到的事务应返回记录不存在，实际为 " + describeOne(failure));
                require(businessRecordCount(recordId) == 0, label + " 业务表记录应已删除");
                require(archiveCount(recordId) == 1, label + " 归档表最多且必须保留 1 条记录");
                BookSnapshot afterDelete = book(BOOK_TWO_COPIES);
                require(afterDelete.available == beforeDelete.available,
                        label + " 归档删除不得改变库存，期望 " + beforeDelete.available + "，实际 " + afterDelete.available);
                requireInvariant(BOOK_TWO_COPIES, label + " 删除后");

                System.out.printf("[PASS] 场景4 第%02d/%02d轮 成功=1 失败=1(%s) 归档=1 库存保持=%d%n",
                        round, deleteRounds, BorrowRecordService.MSG_RECORD_NOT_FOUND, afterDelete.available);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private static int businessRecordCount(long recordId) throws SQLException {
        return count("SELECT COUNT(*) FROM borrow_records WHERE id = ?", recordId);
    }

    private static int archiveCount(long recordId) throws SQLException {
        return count("SELECT COUNT(*) FROM borrow_record_archive WHERE record_id = ?", recordId);
    }

    private static int count(String sql, long id) throws SQLException {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    private static void verifySeedPreserved() throws SQLException {
        BookSnapshot now = book(BOOK_SEED_BORROWED);
        int activeNow = activeCount(BOOK_SEED_BORROWED);
        require(now.total == seedSnapshot.total && now.available == seedSnapshot.available
                        && activeNow == seedActiveCount,
                "原有种子借阅或库存被改动：before=" + seedSnapshot + "/active=" + seedActiveCount
                        + " after=" + now + "/active=" + activeNow);
        requireInvariant(BOOK_ONE_COPY, "最终检查 book1");
        requireInvariant(BOOK_TWO_COPIES, "最终检查 book2");
        requireInvariant(BOOK_SEED_BORROWED, "最终检查 book3");
        System.out.println("[PASS] 原有种子借阅及对应库存保持不变");
    }

    private static Throwable[] race(ExecutorService pool, ThrowingRunnable first, ThrowingRunnable second,
                                    String label) {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Future<Throwable> f1 = pool.submit(worker(ready, start, first));
        Future<Throwable> f2 = pool.submit(worker(ready, start, second));
        try {
            require(ready.await(10, TimeUnit.SECONDS), label + " 两个线程未在限时内就绪");
            start.countDown();
            return new Throwable[]{await(f1, label + " 线程1"), await(f2, label + " 线程2")};
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(label + " 主线程被中断", e);
        }
    }

    private static Callable<Throwable> worker(CountDownLatch ready, CountDownLatch start, ThrowingRunnable action) {
        return () -> {
            ready.countDown();
            try {
                start.await();
                action.run();
                return null;
            } catch (Throwable error) {
                return error;
            }
        };
    }

    private static Throwable await(Future<Throwable> future, String label) {
        try {
            return future.get(15, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            throw new AssertionError(label + " 超过 15 秒未完成");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(label + " 等待被中断", e);
        } catch (ExecutionException e) {
            return e.getCause();
        }
    }

    private static List<Throwable> collectFailures(Throwable[] results) {
        List<Throwable> failures = new ArrayList<>();
        for (Throwable result : results) {
            if (result != null) {
                failures.add(result);
            }
        }
        return failures;
    }

    private static void requireBusinessFailure(Throwable error, String expectedMessage, String label) {
        require(error instanceof BusinessException,
                label + " 期望业务异常 " + expectedMessage + "，实际为 " + describeOne(error));
        require(expectedMessage.equals(error.getMessage()),
                label + " 期望提示「" + expectedMessage + "」，实际为「" + error.getMessage() + "」");
    }

    private static String describe(Throwable[] results) {
        return "[线程1=" + describeOne(results[0]) + ", 线程2=" + describeOne(results[1]) + "]";
    }

    private static String describeOne(Throwable error) {
        return error == null ? "成功" : error.getClass().getSimpleName() + "(" + error.getMessage() + ")";
    }

    private static void requireInvariant(long bookId, String label) throws SQLException {
        BookSnapshot snapshot = book(bookId);
        int active = activeCount(bookId);
        require(snapshot.total == snapshot.available + active,
                label + " 库存恒等式失败：total=" + snapshot.total + ", available=" + snapshot.available
                        + ", 未归还记录数=" + active);
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static BookSnapshot book(long bookId) throws SQLException {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT total_copies, available_copies FROM books WHERE id = ?")) {
            ps.setLong(1, bookId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new SQLException("找不到图书 id=" + bookId);
                }
                return new BookSnapshot(rs.getInt("total_copies"), rs.getInt("available_copies"));
            }
        }
    }

    private static int activeCount(long bookId) throws SQLException {
        return activeRecordIds(bookId).size();
    }

    private static List<Long> activeRecordIds(long bookId) throws SQLException {
        return queryIds("SELECT id FROM borrow_records WHERE book_id = ? AND returned_at IS NULL ORDER BY id",
                bookId, null);
    }

    private static List<Long> activeRecordIdsForUser(long userId, long bookId) throws SQLException {
        return queryIds("SELECT id FROM borrow_records WHERE user_id = ? AND book_id = ? AND returned_at IS NULL ORDER BY id",
                userId, bookId);
    }

    private static List<Long> queryIds(String sql, long first, Long second) throws SQLException {
        List<Long> ids = new ArrayList<>();
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, first);
            if (second != null) {
                ps.setLong(2, second);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getLong(1));
                }
            }
        }
        return ids;
    }

    private static LocalDateTime returnedAt(long recordId) throws SQLException {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT returned_at FROM borrow_records WHERE id = ?")) {
            ps.setLong(1, recordId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new SQLException("找不到借阅记录 id=" + recordId);
                }
                Timestamp timestamp = rs.getTimestamp("returned_at");
                return timestamp == null ? null : timestamp.toLocalDateTime();
            }
        }
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private static final class BookSnapshot {
        final int total;
        final int available;

        BookSnapshot(int total, int available) {
            this.total = total;
            this.available = available;
        }

        @Override
        public String toString() {
            return "BookSnapshot{total=" + total + ", available=" + available + "}";
        }
    }
}
