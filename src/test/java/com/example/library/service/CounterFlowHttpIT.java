package com.example.library.service;

import com.example.library.dao.impl.DeskDao;
import com.example.library.dao.impl.JdbcReaderDao;
import com.example.library.util.DBUtil;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.StringJoiner;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

/** 手动运行。只对接本机隔离 Tomcat 和同一个 library_demo_db，不需要修改系统时钟。 */
class CounterFlowHttpIT {
    private final String base = System.getProperty("counter.base", "");
    private final String title = "Flow" + UUID.randomUUID().toString().replace("-", "");
    private final String password = UUID.randomUUID().toString();
    private final Session admin = new Session(), reader = new Session(), other = new Session();
    private long uid, otherId, book, baseline;
    private String code;

    private static String field(String html, String regex) {
        var match = Pattern.compile(regex).matcher(html);
        assertTrue(match.find(), "页面缺少预期字段");
        return match.group(1);
    }

    private final class Session {
        private final HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .connectTimeout(Duration.ofSeconds(5)).build();
        private String csrf;

        private HttpRequest.Builder request(String path) {
            return HttpRequest.newBuilder(URI.create(base + path)).timeout(Duration.ofSeconds(12));
        }

        String get(String path) throws Exception {
            var response = http.send(request(path).GET().build(), HttpResponse.BodyHandlers.ofString(UTF_8));
            assertEquals(200, response.statusCode(), path);
            return response.body();
        }

        String post(String path, int status, String... pairs) throws Exception {
            var form = new StringJoiner("&").add("csrfToken=" + URLEncoder.encode(csrf, UTF_8));
            for (int i = 0; i < pairs.length; i += 2)
                form.add(pairs[i] + "=" + URLEncoder.encode(pairs[i+1], UTF_8));
            var req = request(path).header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form.toString())).build();
            var response = http.send(req, HttpResponse.BodyHandlers.ofString(UTF_8));
            assertEquals(status, response.statusCode(), path);
            return response.body();
        }

        void login(String name, String pass, String home) throws Exception {
            String token = "name=\"csrfToken\"\\s+value=\"([^\"]+)\"";
            csrf = field(get("/login"), token);
            post("/login", 302, "username", name, "password", pass);
            csrf = field(get(home), token);
        }

        String issue() throws Exception {
            post("/loans/code", 302);
            return field(get("/loans"), "class=\"desk-code\">([A-Za-z0-9]{10})<");
        }
    }

    private long number(String sql, Object... args) {
        return DeskDao.transact(db -> db.number(sql, args));
    }

    private long newReader(String suffix) {
        String name = title + suffix;
        new ReaderService(new JdbcReaderDao()).register(name, password, password);
        return number("SELECT id FROM users WHERE username=?", name);
    }

    @BeforeEach void setup() throws Exception {
        assertTrue(base.matches("http://127[.]0[.]0[.]1:[0-9]{1,5}/library"), "须指定本机 counter.base");
        String adminPass = System.getenv("LIBRARY_TEST_ADMIN_PASSWORD");
        assertNotNull(adminPass, "请配置演示管理员密码");
        try (var c = DBUtil.getConnection()) {
            assertEquals("library_demo_db", c.getCatalog());
            assertTrue(c.getMetaData().getURL().startsWith("jdbc:mysql://127.0.0.1:"));
        }
        uid = newReader("A");
        otherId = newReader("B");
        // 临时读者能通过 HTTP 登录，保证网页和 JDBC 读的是同一个实例。
        reader.login(title + "A", password, "/books");
        other.login(title + "B", password, "/books");
        admin.login("admin", adminPass, "/admin/books");
        code = reader.issue();
        admin.post("/admin/books/create", 302, "title", title, "author", "验收", "totalCopies", "1");
        book = number("SELECT id FROM books WHERE title=?", title);
        assertTrue(book > 0);
        baseline = total();
    }

    @AfterEach void clean() {
        if (uid == 0) return;
        DeskDao.transact(db -> {
            db.update("DELETE FROM pickup_holds WHERE user_id=? AND book_id=?", uid, book);
            db.update("DELETE FROM borrow_records WHERE user_id=? AND book_id=?", uid, book);
            db.update("DELETE FROM books WHERE id=? AND title=?", book, title);
            db.update("DELETE FROM users WHERE id IN (?,?) AND username IN (?,?)", uid, otherId, title+"A", title+"B");
            return null;
        });
    }

    private long total() throws Exception {
        return Long.parseLong(field(admin.get("/admin/reports"), "累计借阅</dt>\\s*<dd>(\\d+)</dd>"));
    }

    private long stock() {
        return number("SELECT available_copies FROM books WHERE id=?", book);
    }

    private void state(int available, int waiting, int active, int counted) throws Exception {
        assertEquals(available, stock(), "库存");
        assertEquals(waiting, number("SELECT COUNT(*) FROM pickup_holds WHERE book_id=?", book));
        assertEquals(active, number("SELECT COUNT(*) FROM borrow_records WHERE book_id=? AND returned_at IS NULL", book));
        assertEquals(counted, number("SELECT COUNT(*) FROM borrow_records WHERE book_id=?", book));
        assertEquals(waiting + active, ((Number)new ReaderDesk().overview(uid).get("used")).longValue());
        assertEquals(baseline + counted, total(), "统计只计算实际领取");
    }

    private void event(String key, int count) {
        assertEquals(count, number("SELECT COUNT(*) FROM messages WHERE recipient=? AND event_key=?", uid, key));
    }

    private long apply() throws Exception {
        String page = reader.get("/books?q=" + title);
        assertTrue(page.contains("申请借阅") && !page.contains(code));
        reader.post("/loans/borrow", 302, "bookId", Long.toString(book));
        long id = number("SELECT id FROM pickup_holds WHERE book_id=? AND user_id=?", book, uid);
        assertTrue(id > 0);
        assertEquals(172800, number("SELECT TIMESTAMPDIFF(SECOND,created_at,expires_at) FROM pickup_holds WHERE id=?", id));
        state(0, 1, 0, 0);
        event("hold:" + id, 1);
        return id;
    }

    private void collect(long id) throws Exception {
        admin.post("/admin/counter", 302, "action", "collect", "code", code, "holdId", Long.toString(id));
    }

    @Test void nextDayCollectionAndVerifiedReturn() throws Exception {
        long hold = apply();
        String search = "/books?q=" + title;
        assertTrue(reader.get(search).contains("待领取"));
        String second = other.get(search);
        assertTrue(second.contains("暂无可借") && !second.contains("待领取"));
        reader.post("/loans/borrow", 302, "bookId", Long.toString(book));
        state(0, 1, 0, 0);
        event("hold:" + hold, 1);
        System.out.println("PASS hold: stock 1->0, used 0->1, TTL 172800s, loans +0, duplicate rejected");

        // 只回拨本条待取的两个时间，保持完整 48 小时窗口。当天申请当天领取无法排除起算日错误。
        int changed = DeskDao.transact(db -> db.update("UPDATE pickup_holds SET created_at=NOW()-INTERVAL 1 DAY,"
                + " expires_at=NOW()+INTERVAL 1 DAY WHERE id=? AND user_id=?", hold, uid));
        assertEquals(1, changed);
        long applied = number("SELECT TO_DAYS(created_at) FROM pickup_holds WHERE id=?", hold);
        assertTrue(admin.post("/admin/counter", 200, "action", "lookup", "code", code).contains(title));
        long before = number("SELECT UNIX_TIMESTAMP()");
        collect(hold);
        long record = number("SELECT id FROM borrow_records WHERE book_id=? AND user_id=?", book, uid);
        assertTrue(record > 0);
        assertEquals(1, number("SELECT COUNT(*) FROM borrow_records WHERE id=? AND UNIX_TIMESTAMP(borrowed_at) "
                + "BETWEEN ? AND UNIX_TIMESTAMP() AND TO_DAYS(borrowed_at)>? AND DATEDIFF(due_date,borrowed_at)=14",
                record, before, applied));
        state(0, 0, 1, 1);
        event("collect:" + hold, 1);
        assertTrue(reader.get(search).contains("我已借阅"));
        collect(hold);
        state(0, 0, 1, 1);
        System.out.println("PASS collect: next calendar day, due=pickup+14d, stock 0, used 1, loans +1");

        admin.post("/admin/books/deactivate", 302, "bookId", Long.toString(book));
        assertEquals(0, number("SELECT is_active+0 FROM books WHERE id=?", book));
        String path = "/admin/loans/return";
        String id = Long.toString(record);
        admin.post(path, 302, "recordId", id);
        state(0, 0, 1, 1);
        admin.post(path, 302, "recordId", id, "code", other.issue());
        state(0, 0, 1, 1);
        event("return:" + id, 0);
        assertEquals(0, number("SELECT streak FROM readers WHERE user_id=?", uid));
        for (int i = 0; i < 2; i++) {
            admin.post(path, 302, "recordId", id, "code", code);
            state(1, 0, 0, 1);
            event("return:" + id, 1);
            assertEquals(1, number("SELECT credit_settled+0 FROM borrow_records WHERE id=?", record));
            assertEquals(1, number("SELECT streak FROM readers WHERE user_id=?", uid));
        }
        System.out.println("PASS return: missing/foreign code rejected, off-shelf stock 0->1, used 0, settled once");
    }

    @Test void expiredHoldCannotBeCollectedDuringConcurrentRelease() throws Exception {
        long id = apply();
        // 三个请求同时处理同一笔到期记录。由“我的借阅”触发补查，避免直接调用清理方法。
        var pool = Executors.newFixedThreadPool(3);
        var start = new CyclicBarrier(4);
        try {
            var pickup = pool.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                collect(id);
                return null;
            });
            var cancel = pool.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                reader.post("/loans/cancel", 302, "holdId", Long.toString(id));
                return null;
            });
            var refresh = pool.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                reader.get("/loans");
                return null;
            });
            int changed = DeskDao.transact(db -> db.update("UPDATE pickup_holds SET created_at=NOW()-INTERVAL 48 HOUR,"
                    + " expires_at=NOW() WHERE id=? AND user_id=?", id, uid));
            assertEquals(1, changed);
            start.await(10, TimeUnit.SECONDS);
            pickup.get(15, TimeUnit.SECONDS);
            cancel.get(15, TimeUnit.SECONDS);
            refresh.get(15, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        state(1, 0, 0, 0);
        event("expired:" + id, 1);
        event("collect:" + id, 0);
        event("cancel:" + id, 0);
        assertFalse(reader.get("/books?q=" + title).contains("待领取"));
        System.out.println("PASS expiry race: collect/cancel/refresh, one release, no loan, one expiry notice");
    }

    @Test void listenerReleasesWithoutPageTraffic() throws Exception {
        long id = apply();
        // 留出真实的截止前窗口。之后只通过 JDBC 观察，不调用页面、scan 或清理服务。
        int changed = DeskDao.transact(db -> db.update("UPDATE pickup_holds SET created_at=NOW()-INTERVAL 172795 SECOND,"
                + " expires_at=NOW()+INTERVAL 5 SECOND WHERE id=? AND user_id=?", id, uid));
        assertEquals(1, changed);
        assertEquals(1, number("SELECT COUNT(*) FROM pickup_holds WHERE id=? AND expires_at>NOW()", id));
        assertEquals(0, stock());
        long cutoff = number("SELECT UNIX_TIMESTAMP(expires_at) FROM pickup_holds WHERE id=?", id);
        long stop = System.nanoTime() + Duration.ofSeconds(85).toNanos();
        while (stock() == 0 && System.nanoTime() < stop) Thread.sleep(500);
        assertEquals(1, stock(), "未收到定时扫描的库存回补");
        long delay = number("SELECT UNIX_TIMESTAMP(created_at) FROM messages WHERE recipient=? AND event_key=?",
                uid, "expired:" + id) - cutoff;
        assertTrue(delay >= 0, "超时通知缺失或提前释放");
        assertEquals(0, number("SELECT COUNT(*) FROM pickup_holds WHERE id=?", id));
        state(1, 0, 0, 0);
        collect(id);
        reader.post("/loans/cancel", 302, "holdId", Long.toString(id));
        state(1, 0, 0, 0);
        event("expired:" + id, 1);
        event("cancel:" + id, 0);
        event("collect:" + id, 0);
        System.out.println("PASS scheduled expiry: delay=" + delay + "s, stock 0->1, used 0, loans +0, one notice");
    }
}
