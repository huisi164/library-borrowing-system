# 借阅、归还与事务设计（C 组员）

## 1. 模块范围与分层

- `com.example.library.entity.BorrowRecord`：借阅记录实体，`returnedAt == null` 表示借阅中。
- `com.example.library.dto.BorrowRecordRow`：DAO 关联 `users`、`books` 后的查询行。
- `com.example.library.dto.BorrowRecordView`：页面展示对象，字段为 `id`、`bookId`、`bookTitle`、`bookAuthor`、`username`、`borrowedAtText`、`dueDateText`、`returnedAtText`、`statusText`（另提供 `statusCode`、`returnable` 供 JSP 使用）。
- `com.example.library.dao.BorrowRecordDao` / `JdbcBorrowRecordDao`：借阅记录读写；事务内的 `insert`、`findBookId`、`markReturned` 使用调用方传入的 `Connection`，不关闭连接。
- `com.example.library.dao.BookDao` / `JdbcBookDao`：B 组员负责的库存契约（`findById`、`lockById`、`decrementAvailable`、`incrementAvailable`）。当前 `JdbcBookDao` 是按任务书签名落的临时桥接实现，B 的 PR 合并后以 B 的实现为准。
- `com.example.library.service.BorrowRecordService`：开启/提交/回滚事务，业务时钟固定为 `Asia/Shanghai`，应还日 = 借出日期 + 14 天。

## 2. 接口与权限

| 入口 | 方法 | 权限 | 说明 |
|---|---|---|---|
| `/loans` | GET | READER | 只查 `sessionScope.currentUser.id` 的记录，属性 `borrowRecords` |
| `/loans/borrow` | POST | READER | 参数 `bookId`、`csrfToken` |
| `/admin/loans` | GET | ADMIN | 查看全部记录及读者用户名，属性 `borrowRecords` |
| `/admin/loans/return` | POST | ADMIN | 参数 `recordId`、`csrfToken`，柜台归还 |

- ID 必须是正整数（纯数字且 > 0），否则返回 `400`。
- 图书或借阅记录不存在返回 `404`。
- 业务拒绝写入 `flash("error", message)` 后重定向；成功写入 `flash("success", ...)` 后重定向。
- 其他数据库异常交给容器 `500` 错误页，服务端日志保留原始原因。

## 3. 借出事务顺序（同一 Connection）

```text
bookDao.findById(bookId)  -> null 则抛 NotFoundException（404）
打开连接，setAutoCommit(false)
  ├─ decrementAvailable(conn, bookId)  条件：id=? AND is_active=TRUE AND available_copies>0
  │    影响 0 行 -> 回滚，提示「图书暂不可借」
  ├─ borrowRecordDao.insert(conn, record)  同一连接写入 borrow_records
  │    唯一键 uk_borrow_active_book(user_id, active_book_id) 冲突(1062)
  │    -> 回滚（库存扣减一并撤销），提示「你已借阅此书，请归还后再借」
  └─ 两步都成功 -> commit
任一步失败 -> rollback，finally 关闭连接
```

借出时间与应还日取同一次 `LocalDateTime.now(clock)`，应还日 = 借出当天 + 14 天。

## 4. 归还事务顺序（同一 Connection）

```text
打开连接，setAutoCommit(false)
  ├─ findBookId(conn, recordId)  -> null 则回滚并抛 NotFoundException（404）
  ├─ lockById(conn, bookId)      SELECT ... FOR UPDATE 锁图书行
  │    返回 false（图书行缺失）-> 回滚，按数据异常抛 DataAccessException（500）
  ├─ markReturned(conn, recordId, now)  条件：id=? AND returned_at IS NULL
  │    影响 0 行 -> 回滚，提示「该记录已归还」
  ├─ incrementAvailable(conn, bookId)   条件：id=? AND available_copies < total_copies
  │    影响 0 行 -> 回滚（刚写入的 returned_at 一并撤销），抛 DataAccessException
  └─ 两步都成功 -> commit
任一步失败 -> rollback，finally 关闭连接
```

加锁顺序统一为「先锁图书行，再改借阅记录」，与借出 `UPDATE books` 先锁图书行的顺序一致，避免交叉死锁。

## 5. 状态与异常

- 状态：`returnedAt != null` → 已归还；否则 `today.isAfter(dueDate)` → 已逾期；否则 → 借阅中。逾期当天不算逾期，逾期仍可归还。
- 列表 SQL：`borrowed_at DESC, id DESC`；关联 `users`、`books` 显示书名、作者、用户名。
- 并发冲突：事务已确认回滚后，若异常链中 MySQL 错误码为 `1213` 或 `SQLState` 为 `40001`，提示「操作冲突，请重试」；其余数据库异常转 `DataAccessException` 由 Servlet 走通用 `500`。

## 6. 验证命令

单元测试（不依赖数据库）：

```powershell
$env:JAVA_HOME = "D:\dev\jdk17"
.\mvnw.cmd -B test
```

并发验收（必须把 URL 指向 `library_demo_db`，库中需已导入 `sql/01_schema.sql`、`sql/02_seed.sql`）：

```powershell
$env:LIBRARY_DB_URL = "jdbc:mysql://127.0.0.1:3307/library_demo_db?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8"
$env:LIBRARY_DB_USER = "library"
$env:LIBRARY_DB_PASSWORD = "你的本机 library 密码"
.\mvnw.cmd test-compile org.codehaus.mojo:exec-maven-plugin:3.5.0:java '-Dexec.mainClass=com.example.library.tool.BorrowConcurrencyCheck' '-Dexec.classpathScope=test'
```

`BorrowConcurrencyCheck` 使用真实 Service 与独立事务，两个线程用 `CountDownLatch` 就绪并同时开始，主线程限时收集结果；每轮结束用正常归还流程清理，并核对 `total_copies = available_copies + 未归还记录数`。执行后 `library_demo_db` 中会留下已归还的历史记录，样书库存与原有种子借阅保持基线。
