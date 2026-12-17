# 借阅、归还与事务设计（C 组员）

## 1. 模块范围与分层

- `com.example.library.entity.BorrowRecord`：借阅记录实体，`returnedAt == null` 表示借阅中，借期 14 天。
- `dto.BorrowRecordRow`：DAO 三表关联 `borrow_records r JOIN users u ON u.id = r.user_id JOIN books b ON b.id = r.book_id` 后的查询行，图书下架不影响历史展示。
- `dto.BorrowRecordView`：页面展示对象，含 `borrowedAtText`、`borrowedDateText`、`dueDateText`、`returnedAtText`、`statusText`、`statusCode`，以及 `returnable`（未归还，可归还/编辑）与 `deletable`（已归还，可归档删除）。
- `dto.BorrowRecordPage`：单页结果、总数、当前页、总页数、关键词、状态，每页固定 `SIZE = 10`，空结果总页数为 1。
- `dao.BorrowRecordDao` / `dao.impl.JdbcBorrowRecordDao`：借阅读写、条件统计与 SQL 分页、编辑条件更新、归档写入与删除；事务内方法全部使用调用方传入的 `Connection`，不关闭连接。
- `service.BorrowRecordService`：开启/提交/回滚事务，统一处理失败；业务时钟 `Asia/Shanghai`；日期严格解析 `uuuu-MM-dd`；参数校验与分页计算。
- `BookDao` / `JdbcBookDao`：B 组员的库存契约与本分支临时实现；`feature/b-book` / `feature/b-book-pagination` 提供正式实现，联调验收在本地临时合并分支上使用 B 的正式 DAO，`feature/c-borrow` 不覆盖 B 的代码。

## 2. 接口与权限

| 入口 | 方法 | 权限 | 说明 |
|---|---|---|---|
| `/loans` | GET | READER | 参数 `q`、`status`、`page`；范围强制取 Session 用户 ID，忽略客户端传入的 `userId` |
| `/loans/borrow` | POST | READER | 参数 `bookId`、`csrfToken`；借阅人只取 Session |
| `/admin/loans` | GET | ADMIN | 参数 `q`、`status`、`page`；查看全体读者 |
| `/admin/loans/edit` | GET | ADMIN | 参数 `recordId`；仅未归还记录可进入编辑表单 |
| `/admin/loans/update` | POST | ADMIN | 参数 `recordId`、`dueDate`、`csrfToken`；仅更新未归还记录 `due_date` |
| `/admin/loans/return` | POST | ADMIN | 参数 `recordId`、`csrfToken`；柜台归还并恢复一册库存 |
| `/admin/loans/delete` | POST | ADMIN | 参数 `recordId`、`csrfToken`；仅已归还记录，事务内先归档再删除 |

- 角色守卫：A 的 `AuthFilter` 对路径做角色拦截；C 的 Servlet 通过 `ServletSupport.requireRole` 再做一次角色校验，未登录转登录页，角色不符（含直接构造 POST）返回 403。
- 写操作只走 POST 并经过 `CsrfFilter` 校验隐藏字段 `csrfToken`；成功后重定向，失败用 flash 或 400/404 提示。
- ID 参数必须是纯数字正整数，否则 400；记录不存在返回 404。
- 读者页只展示本人记录且没有管理按钮；管理员页未归还显示「编辑应还日」「归还」，已归还显示「删除」，删除按钮 `confirm` 中显示记录号，取消不写库。

## 3. 借出与归还事务（同一 Connection）

借出 `/loans/borrow`：

```text
bookDao.findById(bookId) -> null 则 404（不开启事务）
开启连接 setAutoCommit(false)
  ├─ decrementAvailable(conn, bookId)  WHERE id=? AND is_active=1 AND available_copies>0
  │    影响 0 行 -> 回滚并提示「图书暂不可借」
  ├─ borrowRecordDao.insert(conn, record)  borrowed_at=now，due_date=借出日+14
  │    唯一键 uk_borrow_active_book 冲突(1062)
  │    -> 回滚（库存扣减一并撤销），提示「你已借阅此书，请归还后再借」
  └─ 两步都成功 -> commit
```

归还 `/admin/loans/return`：先 `findBookId`（不存在 404）→ `lockById` 锁图书行 → `markReturned`（`WHERE id=? AND returned_at IS NULL`，影响 0 行提示「该记录已归还」）→ `incrementAvailable`（`available_copies < total_copies`，影响 0 行抛数据异常并回滚）→ `commit`。下架图书仍可归还（`lockById` 不限制 `is_active`，`incrementAvailable` 只比较总册数与可借数）。加锁顺序统一为先锁图书行、再改借阅记录，与编辑/删除只锁借阅记录行不构成环形等待。

## 4. 编辑应还日期

- `GET /admin/loans/edit?recordId=` 展示记录号、读者、图书/作者、借出时间、当前状态与 `dueDate` 日期输入；`min` 为借出日期。
- `POST /admin/loans/update` 只执行：
  `UPDATE borrow_records SET due_date = ? WHERE id = ? AND returned_at IS NULL`
  不修改借阅人、图书、借出时间、库存与归还状态。
- 日期规则：去首尾空白后必须匹配 `\d{4}-\d{2}-\d{2}` 并用 `ResolverStyle.STRICT` 解析；空值、格式错误、非法日历日期（如 `2026-02-30`）返回 400 并回填表单；早于借出日期同样返回 400，提示具体借出日期。
- 已归还记录：GET 重定向列表并提示「已归还的记录不能编辑」；POST 条件更新影响 0 行后提示同一信息并回滚，不修改 `due_date`。
- 编辑与归还竞争：编辑先提交则归还保留新应还日；归还先提交则编辑条件更新 0 行并回滚。若驱动 `useAffectedRows=true` 导致同值保存影响 0 行，会重新 `SELECT ... FOR UPDATE` 确认：记录仍存在、未归还且日期相同则视为成功；已归还仍提示不能编辑。验收连接同时配置 `useAffectedRows=false`。

## 5. 归档删除

`POST /admin/loans/delete` 同一事务：

```text
SELECT ... FROM borrow_records WHERE id=? FOR UPDATE   // 仅锁借阅记录行
  ├─ 无行 -> 404
  ├─ returned_at IS NULL -> 回滚，提示「请先归还图书」
  ├─ INSERT INTO borrow_record_archive(record_id,user_id,book_id,borrowed_at,due_date,returned_at,deleted_at)
  │    影响必须为 1 行
  └─ DELETE FROM borrow_records WHERE id=? AND returned_at IS NOT NULL
       影响必须为 1 行 -> commit；否则整体回滚
```

- 归档表由 A 在 `sql/01_schema.sql`（已有库用 `sql/03_add_borrow_archive.sql` 升级）建立，字段与上表一致，`record_id` 为主键，保留用户/图书外键。
- 全程不调用任何库存增减方法，库存不变；归档表不参与普通列表、统计与库存恒等式。
- 并发的两次删除由 `FOR UPDATE` 行锁串行化：先到事务归档并删除提交，后到事务锁定读看不到记录返回 404，归档最多 1 条。模拟归档或删除失败时抛出 `DataAccessException`，事务回滚后原业务记录仍可见且归档表无残留。
- 列表删除表单携带当前 `q`、`status`、`page`，删除后重定向保留筛选；若删的是最后一页最后一行，服务端计算出新总页数后把越界页码钳制到末页。

## 6. 三表关联、条件筛选与分页

- 基础查询固定为三表内连接（不按 `is_active` 过滤，不使用归档表）：

```sql
SELECT r.id, r.user_id, r.book_id, u.username, b.title AS book_title, b.author AS book_author,
       r.borrowed_at, r.due_date, r.returned_at
FROM borrow_records r
JOIN users u ON u.id = r.user_id
JOIN books b ON b.id = r.book_id
WHERE ...
ORDER BY r.borrowed_at DESC, r.id DESC
LIMIT ? OFFSET ?
```

- COUNT 与单页查询共用同一个 `buildQuery(...)` 生成的 WHERE 与参数顺序，保证总数和结果条件一致。
- 范围：读者固定追加 `r.user_id = ?`（Session 用户 ID）；管理员不限制用户。
- 关键词 `q`：去首尾空白，最多 100 字，超过返回 400；读者匹配 `b.title LIKE ? ESCAPE '!'`，管理员匹配 `u.username LIKE ? ESCAPE '!' OR b.title LIKE ? ESCAPE '!'`；`escapeLike` 按 `!` → `!!`、`%` → `!%`、`_` → `!_` 顺序转义，`%`、`_`、`!` 按字面匹配。
- 状态 `status`：缺省/空为 `all`；非法值返回 400。`returned` 优先判断 `r.returned_at IS NOT NULL`；未归还记录用同一个上海业务日期 `today` 判定：`r.due_date >= today` 为 `active`，`r.due_date < today` 为 `overdue`。Service 展示状态使用同一次计算的 `today`，与 SQL 筛选一致。
- 页码 `page`：缺省为 1；非数字、0、负数、溢出返回 400；合法但超过末页时取末页；无结果时当前页 1、总页数 1 并展示空状态。每页 10 条，排序固定 `borrowed_at DESC, id DESC`。

## 7. 事务失败与异常处理

`BorrowRecordService.inTransaction` 是唯一事务边界：

- `rollbackQuietly` 在每次事务失败（业务异常、运行时异常、提交失败、连接 `setAutoCommit` 失败）时只尝试回滚一次，返回回滚异常或 `null`。
- `translateFailure` 只在确认回滚成功后调用：
  - `BusinessException` / `NotFoundException` 原样上抛；
  - `isDuplicateKey` 必须同时满足：异常链/`nextException` 中是唯一键冲突（MySQL 1062 或 SQLState 23505，或测试替身的 23000 完整性约束）**且**消息包含 `uk_borrow_active_book`。其他 1062（如 `PRIMARY`）保持 `DataAccessException`；
  - 1213 死锁或 SQLState `40001` 且回滚成功才转「操作冲突，请重试」；回滚失败时不转业务提示；
  - 其余 `DataAccessException` 原样上抛，未知运行时异常包装为 `DataAccessException`。
- 回滚失败：记录日志，构造 `DataAccessException(fallback, 原异常)`，用 `addSuppressed(rollbackException)` 保留回滚异常，同时原业务/SQL 异常保留为 cause，页面统一 500。测试覆盖重复借阅回滚失败、死锁回滚失败、库存不足回滚失败。
- 提交失败：记录 SEVERE 日志「提交事务失败」，同样只回滚一次并转 `DataAccessException` 交容器通用 500 页；测试验证日志与回滚后库存/记录恢复。
- 异常日志只记录操作与记录 ID，不拼接连接串、密码或页面输出堆栈。

## 8. `BorrowConcurrencyCheck` 实际库名保护

- 运行前只检查环境变量非空；随后用真实连接执行 `DemoDatabaseGuard.requireExpected(conn)`：
  1. `conn.getCatalog()` 必须精确等于 `library_demo_db`；
  2. `SELECT DATABASE()` 必须同样精确等于 `library_demo_db`；
  3. 任一为空、不匹配、连接或查询异常立即抛错退出，发生在 `checkBaseLine` 与任何写入之前。
- 不再通过 URL 是否包含 `/library_demo_db` 子串判定（该判断会把 `library_demo_db_review` 误放行）。输出只打印确认后的实际库名与 DB 用户，不打印 JDBC URL；驱动异常文本也不回显，避免泄露连接串。
- `DemoDatabaseGuardTest` 使用替身连接验证相似库名 `library_demo_db_review`、空 catalog、`SELECT DATABASE()` 返回不同值/空值、元数据查询失败均被拒绝且零写入。另用临时真实库 `library_demo_db_review` 导入 01+02 后运行工具，确认退出码 1、拒绝信息出现、`borrow_records` 保持 1 条、book1 可借数保持 1、归档保持 0，日志不含 `jdbc:`。

## 9. 验证命令

单元测试（不依赖数据库）：

```powershell
$env:JAVA_HOME = "D:\dev\jdk17"
.\mvnw.cmd -B "-Dtest=BorrowRecordServiceTest" test
.\mvnw.cmd -B clean package
```

并发验收（连接 `library_demo_db`，库中按顺序导入本版本 `sql/01_schema.sql`、`sql/02_seed.sql`，若需页面归档删除功能再导入 `feature/a-auth` 的 `sql/03_add_borrow_archive.sql`，导入后处于种子基线）：

```powershell
$env:JAVA_HOME = "D:\dev\jdk17"
$env:LIBRARY_DB_URL = "jdbc:mysql://127.0.0.1:3307/library_demo_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai&characterEncoding=utf8&useAffectedRows=false"
$env:LIBRARY_DB_USER = "library"
$env:LIBRARY_DB_PASSWORD = "本机 library 密码"
.\mvnw.cmd test-compile org.codehaus.mojo:exec-maven-plugin:3.5.0:java '-Dexec.mainClass=com.example.library.tool.BorrowConcurrencyCheck' '-Dexec.classpathScope=test'
```

并发检查四组：场景 1 最后一册 20 轮、场景 2 同一读者重复借 20 轮、场景 3 同一记录重复归还 20 轮、场景 4 同一已归还记录并发归档删除 10 轮。运行后 `borrow_records` 保留 1 条种子未归还记录与 100 条已归还历史，归档表 10 条删除测试归档；库存校验 SQL 返回零行。演示前若需回到纯净种子：先 `DROP TABLE IF EXISTS library_demo_db.borrow_record_archive;`（该表有指向 `books`/`users` 的外键，须先删或临时 `SET FOREIGN_KEY_CHECKS=0`），再执行 `sql/99_reset_demo.sql` 后重导 `01`、`02`，需要归档删除功能时补导 `03_add_borrow_archive.sql`。当前仓库已按此将 `library_demo_db` 重置为种子基线（3 本书、1 条种子未归还记录、归档 0 条）。

页面联调使用本地临时合并分支（A 的权限+归档表、B 的正式库存 DAO 与图书页、C 的本次改动），不把合并提交推入 `feature/c-borrow`。本次记录的日志位于 `docs/evidence/c/`。
