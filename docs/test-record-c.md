# C 组员测试记录（借阅管理、多表分页与事务验收）

- 记录人：C 组员
- 运行日期：2026-12-16
- 代码分支：`feature/c-borrow`，实现提交 `8ea3581`、`95e1850`（基于 `c961b1c`）
- 联调验证分支：本地临时分支 `verify/c-integration` = `origin/feature/b-book-pagination`（B 正式库存 DAO 与图书分页）+ `feature/c-borrow` + `origin/feature/a-auth`（A 登录权限、归档表 SQL）。该分支仅用于本地验证，不推送、不代入 `feature/c-borrow`。
- 本机环境：Windows 11，JDK 17.0.21.1（`D:\dev\jdk17`），Maven Wrapper 3.9.9，Tomcat 9.0.125（`D:\dev\tomcat9`，上下文 `/library`），MySQL 8.4.13（`127.0.0.1:3307`，应用账号 `library`，库 `library_db`、`library_demo_db`）。
- 证据目录：`docs/evidence/c/`

## 1. 完成项与文件

| 任务 | 状态 | 主要修改/新增文件 |
|---|---|---|
| C1 借阅增删改查、编辑应还日、归档删除 | 已完成并验证 | `BorrowRecordDao`、`JdbcBorrowRecordDao`、`BorrowRecordService`、`BorrowRecordView`、`BorrowRecordPage`、`ValidationException`、`LoansServlet`、`AdminLoansServlet`、`AdminLoanEditServlet`、`AdminLoanUpdateServlet`、`AdminLoanDeleteServlet`、`BorrowServlet`、`AdminReturnServlet`、`ServletSupport`、`reader/loans.jsp`、`admin/loans.jsp`、`admin/loan-edit.jsp`、`common/loan-pagination.jsp`、`loans.css`、`error.jsp` |
| C2 三表关联与条件分页 | 已完成并验证 | 同上 DAO/DTO/Service/两列表页/分页片段 |
| C3 事务异常与测试库保护 | 已完成并验证 | `BorrowRecordService.inTransaction / rollbackQuietly / translateFailure / isDuplicateKey`、`BorrowConcurrencyCheck`、`DemoDatabaseGuard` |
| 测试与文档 | 已完成 | `BorrowRecordServiceTest`（41 项）、`DemoDatabaseGuardTest`（5 项）、`JdbcBorrowRecordDaoTest`（1 项）、`FakeLibrary`、`docs/borrow.md`、本文件 |

## 2. 自动化测试

### 2.1 C 分支单独构建（不依赖数据库）

命令：`.\mvnw.cmd -B clean package`（`JAVA_HOME=D:\dev\jdk17`）

```text
Tests run: 1,  Failures: 0, Errors: 0, Skipped: 0  -- JdbcBorrowRecordDaoTest
Tests run: 41, Failures: 0, Errors: 0, Skipped: 0  -- BorrowRecordServiceTest
Tests run: 5,  Failures: 0, Errors: 0, Skipped: 0  -- DemoDatabaseGuardTest
Tests run: 2,  Failures: 0, Errors: 0, Skipped: 0  -- PasswordUtilTest
Tests run: 49, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

覆盖要点：
- 借出成功/图书不存在/库存不足/重复借阅/死锁；归还成功、记录不存在、重复归还、加库存失败回滚、锁死锁；
- 编辑：成功只改 `due_date`、同借出日允许、空值/格式/非法日历日期不开启事务、早于借出日、已归还拒绝、记录不存在、与归还竞争（归还先提交）、编辑后归还保留新日期、同值保存驱动返回 0 行仍成功；
- 归档删除：成功按 `lockRecord → archive → delete → commit` 且库存不变、未归还拒绝「请先归还图书」、无记录 404、归档失败回滚、删除失败回滚且归档一并撤销、重复删除 404 且归档仅 1 条；
- 事务异常：其他 1062（PRIMARY）不误报重复借阅、回滚失败时保留原异常并用 suppressed 保留回滚异常、死锁回滚失败不转重试提示、业务异常回滚失败转 `DataAccessException`、提交失败记录 SEVERE 日志并尝试一次回滚；
- 分页：读者范围仅本人、管理员全体、12 条样例 10+2/1/10+3、状态上海日期边界与已还优先、合法超末页取末页、空结果、非法 page/status/q、`%`/`_`/`!` 字面匹配、编辑改变状态统计、删除后页码回退有效页；
- `escapeLike` 顺序：先转义 `!` 再转义 `%`、`_`。

### 2.2 临时合并分支全量构建（A 权限 + B 正式 DAO/图书分页 + C）

命令：`.\mvnw.cmd -B clean package`

```text
JdbcBorrowRecordDaoTest   Tests run: 1,  Failures: 0
AuthServiceTest           Tests run: 2,  Failures: 0
BookServiceTest           Tests run: 15, Failures: 0
BorrowRecordServiceTest   Tests run: 41, Failures: 0
DemoDatabaseGuardTest     Tests run: 5,  Failures: 0
PasswordUtilTest          Tests run: 2,  Failures: 0
Tests run: 66, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

摘要日志：`docs/evidence/c/integration-package-summary.txt`

### 2.3 2026-12-17 最新三方合并复验（A `4dff374` + B `af2fd39` + C `95e1850`）

在本地临时分支 `verify/c-integration`（`4ace58b`）重新 `mvnw -B clean package`：71 项通过（新增 `ReaderServiceTest` 5 项），`BUILD SUCCESS`；部署到 Tomcat 9 后完成只读页面冒烟与借阅写操作全流程（借出→编辑应还日非法 400/合法保存→归还→归档删除，库存 1→0→0→1→1），随后清除实测归档行使 `library_db` 恢复种子基线。日志：`docs/evidence/c/final-integration-2026-12-17.log`。

## 3. 实际库名保护拒绝测试（C3）

先用 root 建立临时库 `library_demo_db_review`，导入 `sql/01_schema.sql`、`sql/02_seed.sql`，再将 `LIBRARY_DB_URL` 指向该相似库运行并发工具。

| 检查项 | 预期 | 实测 |
|---|---|---|
| 运行结果 | 拒绝执行、非 0 退出 | EXIT=1，`=== CONCURRENCY CHECK FAILED ===` |
| 拒绝信息 | 指出实际库名不匹配且已停止 | `实际数据库不匹配：期望 library_demo_db，getCatalog() 返回 library_demo_db_review，已停止且未执行任何写入` |
| 数据库写入 | 零写入 | `borrow_records` 1→1 条，book1 可借数 1→1，归档 0 条 |
| 输出泄露 | 不含 JDBC URL/密码 | 日志中 `jdbc:` 出现 0 次 |
| 清理 | 删除临时库 | 已 `DROP DATABASE library_demo_db_review` |

日志：`docs/evidence/c/guard-reject-verify.log`

## 4. 页面级联调（`library_db`，白名单账号与种子基线）

部署 `verify/c-integration` 构建的 `target/library.war` 到 Tomcat 9，URL 连接 `library_db` 并配置 `useAffectedRows=false`。测试前 `library_db` 为种子状态，测试结束后已清除本次业务记录、归档测试行并恢复书1可借数 1（种子记录 #1 保留）。

### 4.1 权限与入口

| 操作 | 预期 | 实测 |
|---|---|---|
| `reader1` 登录 | 302 → `/library/books` | 302 `/library/books` |
| `reader1 GET /loans` | 200，仅本人记录，无管理按钮 | 200，显示「平凡的世界」与「借阅中」，页面不含 `admin/loans` |
| `reader1 GET /admin/loans` | 403 | 403 |
| `reader1 POST /admin/loans/delete`（带合法 csrf） | 403，不写库 | 403 |
| `reader1 GET /admin/loans/edit` / `POST /admin/loans/update` | 403 | 403 / 403 |
| `admin GET /loans`（读者路由） | 403 | 403 |
| 未登录 `GET /loans` | 302 登录页 | 302 `/library/login` |
| `admin` 登录 | 302 → `/library/admin/books` | 302 `/library/admin/books` |

### 4.2 借出、编辑、归还、归档删除（库存 1 → 0 → 0 → 1 → 1）

| 步骤 | 操作 | 预期 | 实测 |
|---|---|---|---|
| 1 | `reader1` `POST /loans/borrow` `bookId=1`（附带 `userId=3` 试图越权） | 只按 Session 用户借出，库存 1→0 | 302 → `/loans`，提示「借阅成功」；新记录 id=3、user_id=2、book_id=1、borrowed_at 2026-12-16 15:36:43、due_date 2026-12-30；book1 可借 1→0 |
| 2 | 再次借 bookId=1 | 提示不可借，不新增记录 | 302，提示「图书暂不可借」；可借保持 0，未归还记录仍 1 条 |
| 3 | `admin GET /admin/loans/edit?recordId=3` | 200，表单显示可保存字段 | 200；`action=/library/admin/loans/update`，字段显示记录号 #3、reader1、三体/刘慈欣、借出时间 2026-12-16 15:36、当前状态借阅中，`min=2026-12-16`、`value=2026-12-30` |
| 4 | `POST /admin/loans/update` `dueDate=`（空） | 400，提示具体修正办法，保留空回显，库不变 | 400，提示「应还日期不能为空，请按 yyyy-MM-dd 填写」，`value=""`，库仍 2026-12-30、库存 0 |
| 5 | `POST update` `dueDate=2026/12/30` | 400，格式提示，回显原输入 | 400，提示「应还日期格式应为 yyyy-MM-dd，例如 2026-12-30」，回显 `2026/12/30`，库不变 |
| 6 | `POST update` `dueDate=2026-12-15`（早于借出日） | 400，指出借出日期，库不变 | 400，提示「应还日期不能早于借出日期（2026-12-16）」，回显 `2026-12-15`，库存 0 |
| 7 | `POST update` `dueDate=2027-01-05` | 302，更新应还日，其余字段与库存不变 | 302；DB：id=3 user_id=2 book_id=1 borrowed_at=2026-12-16 15:36:43 due_date=2027-01-05 returned_at=NULL；book1 可借仍 0；提示「应还日期已更新」 |
| 8 | `POST /admin/loans/return` `recordId=3` | 302，记录归还时间，库存 0→1 | 302；book1 可借 0→1；id=3 returned_at=2026-12-16 15:37:06，due_date 保持 2027-01-05；提示「归还成功」，列表显示「已归还」 |
| 9 | 再次归还 `recordId=3` | 业务拒绝，库存不再增加 | 302，提示「该记录已归还」，book1 可借保持 1 |
| 10 | `GET /admin/loans/edit?recordId=3`（已归还） | 拒绝编辑 | 302 → `/admin/loans`，提示「已归还的记录不能编辑」 |
| 11 | `POST /admin/loans/update` `recordId=3` 已归还 | 拒绝修改，日期不变 | 302 回列表提示同上，due_date 仍 2027-01-05 |
| 12 | `POST /admin/loans/delete` `recordId=1`（未归还种子记录） | 提示先归还，业务表与归档不变 | 302，提示「请先归还图书」；记录 #1 仍在，归档 0 条 |
| 13 | `POST /admin/loans/delete` `recordId=3`（已归还） | 归档后删除，库存保持 1 | 302，提示「已归还记录已归档并删除，库存不变」；归档新增 record_id=3、user_id=2、book_id=1、borrowed_at=2026-12-16 15:36:43、due_date=2027-01-05、returned_at=2026-12-16 15:37:06、deleted_at=2026-12-16 15:37:08；业务表 id=3 为 0 行；book1 可借仍 1 |
| 14 | 再次删除 `recordId=3` | 404，归档仍 1 条 | 404；归档 record_id=3 仍 1 条 |
| 15 | `reader1 GET /loans` 与管理端列表 | #3 消失 | 读者页不再出现「三体」，无管理链接；管理端列表不含 #3 |
| 16 | `GET /admin/loans/edit?recordId=abc` / `9999` | 400 / 404 | 400 / 404 |
| 17 | `POST delete/update recordId=9999` | 404 | 404 / 404 |
| 18 | `GET /loans?page=0`、`?status=bogus`、`?q=`101 字 | 400 并显示具体提示 | 400，分别显示「页码必须是正整数」「状态筛选只能是 all、active、overdue、returned」「搜索关键词不能超过 100 个字符」 |
| 19 | `GET /admin/loans?q=nonexistent-book` | 200 空状态 | 200，显示「没有符合条件的借阅记录」 |

## 5. 隔离样本库多表分页验证（C2）

临时库 `library_c_sample_db`：由 `sql/01_schema.sql`、`sql/02_seed.sql` 初始化后，为 `reader1`（user_id=2）构造 12 条书名含「三体」的历史（1 条未归还、11 条已归还，id 1001–1012），为 `reader2`（user_id=3）构造 1 条同关键词记录（id 2001）；测试后已删除该临时库。

| 场景 | 预期 | 实测（Tomcat HTTP） |
|---|---|---|
| `reader1` `q=三体&status=all&page=1` | 10 条，共 12 条，1/2 页 | 10 行；`共 12 条，第 1 / 2 页`；下一页链接带 `q=%e4%b8%89%e4%bd%93&status=all&page=2` |
| `reader1` 第 2 页 | 2 条，条件不丢 | 2 行；2/2 页；上一页链接保留 `q`、`status=all`；两页合计 12 条 |
| `reader1` `status=returned` | 11 条，10+1 | 第 1 页 10 行（共 11 条，1/2）；第 2 页 1 行（2/2），链接保留 `q` 与 `status=returned` |
| `reader1` `status=active` | 1 条 | 1 行，`共 1 条，第 1 / 1 页` |
| `reader2` `q=三体&status=all&page=1` | 仅本人 1 条，不泄露他人数量 | 1 行，`共 1 条，第 1 / 1 页` |
| `reader2` 额外携带 `userId=2` | 仍只返回本人 1 条 | 1 行，总数 1，忽略外部 `userId` |
| `admin` `q=三体&status=all&page=1` | 13 条，10+3 | 10 行（ID 2001、1012–1004），`共 13 条，第 1 / 2 页` |
| `admin` 第 2 页 | 3 条，条件不丢 | 3 行（ID 1003、1002、1001），`共 13 条，第 2 / 2 页`，上一页链接保留 `q`、`status` |
| `admin` `q=reader1&status=returned&page=2` | 匹配读者名，第 2 页 1 条 | 1 行（ID 1001），`共 11 条，第 2 / 2 页` |
| `admin` `q=不存在` | 空状态 | 0 行，显示「没有符合条件的借阅记录」 |
| 删除末页记录后回退有效页 | 删除后页码钳制到有效页 | 在 `q=三体&status=returned&page=2` 删除 #1001、#1002（带 `confirm` 确认与隐藏 `q/status/page`），重定向保留筛选；删至总数 10 后请求 `page=2` 显示 10 行、`共 10 条，第 1 / 1 页`；归档表可查到 #1001 |

## 6. 并发验收（C4，实际库名保护通过后）

前置：已用相似库名 `library_demo_db_review` 验证拒绝；`verify/c-integration` 使用 B 正式 `JdbcBookDao`；`library_demo_db` 以 `sql/99_reset_demo.sql` 后重导本版本 `sql/01_schema.sql`、`sql/02_seed.sql`，处于种子基线（book1 1/1、book2 2/2、book3 3/2，种子未归还记录 1 条，归档 0 条）。

命令（PowerShell 环境变量指向 `library_demo_db`，不打印密码）：

```powershell
.\mvnw.cmd test-compile org.codehaus.mojo:exec-maven-plugin:3.5.0:java '-Dexec.mainClass=com.example.library.tool.BorrowConcurrencyCheck' '-Dexec.classpathScope=test'
```

| 场景 | 轮数 | 预期 | 实测 |
|---|---|---|---|
| 1. `reader1`/`reader2` 同抢最后 1 册 book1 | 20 | 恰 1 成功，失败提示「图书暂不可借」，库存 1→0→1，未归还记录 1→0，复借归还通过 | 20/20 PASS |
| 2. 同一读者同时借有 2 册的 book2 | 20 | 恰 1 成功，失败提示「你已借阅此书，请归还后再借」，库存 2→1→2，active 仅 1 条，失败扣减回滚 | 20/20 PASS |
| 3. 同一记录同时归还 | 20 | 恰 1 成功，失败提示「该记录已归还」，`returned_at` 写入一次，库存 0→1 | 20/20 PASS |
| 4. 同一已归还记录并发归档删除 | 10 | 恰 1 成功，另一请求 404「借阅记录不存在」，归档恰 1 条，库存保持 2 | 10/10 PASS |

```text
[环境] 已确认实际数据库 = library_demo_db
[环境] DB 用户 = library
[基线] 该书一册(id=1) total=1 available=1 active=0
[基线] 该书两册(id=2) total=2 available=2 active=0
[基线] 种子借阅图书(id=3) total=3 available=2 active=1
...
[PASS] 场景4 第10/10轮 成功=1 失败=1(借阅记录不存在) 归档=1 库存保持=2
=== ALL CONCURRENCY CHECKS PASSED (4 个场景：借还竞争 3 项 + 归档删除竞争 1 项) ===
BUILD SUCCESS
```

完整日志：`docs/evidence/c/concurrency-verify.log`（日志中 `jdbc:` 出现 0 次）。

### 对账与运行后状态

对账 SQL：

```sql
SELECT b.id, b.total_copies, b.available_copies, COUNT(r.id) AS active_loans
FROM books b LEFT JOIN borrow_records r
  ON r.book_id = b.id AND r.returned_at IS NULL
GROUP BY b.id, b.total_copies, b.available_copies
HAVING b.total_copies <> b.available_copies + COUNT(r.id);
```

结果：零行。

| 检查项 | 结果 |
|---|---|
| books | id=1 total=1 available=1；id=2 total=2 available=2；id=3 total=3 available=2 |
| borrow_records | 共 101 条：1 条种子未归还（id=1，user_id=2，book_id=3）+ 100 条已归还并发历史（场景1 40、场景2 40、场景3 20；场景4 生成的记录已删除） |
| 未归还记录 | 仅种子记录 id=1 |
| borrow_record_archive | 10 条（场景4 每轮 1 条，验证归档表可写入且不参与库存/业务列表） |

说明：执行后 `library_demo_db` 留有必要并发历史。验收结束后已重置该库：因 `borrow_record_archive` 对 `books`/`users` 有外键，先 `DROP TABLE IF EXISTS borrow_record_archive`，再执行 `sql/99_reset_demo.sql`、重导 `01`、`02` 并补导 `sql/03_add_borrow_archive.sql`（取自 `feature/a-auth`）。重置后 `library_demo_db`：books 3 本（1/1、2/2、3/2），`borrow_records` 1 条种子未归还记录，归档 0 条。`library_db` 同期保持种子基线（3 本书、1 条借阅、归档 0 条、书1可借 1）。

## 7. 尚待协同 / 未验证项

| 事项 | 状态 | 说明 / 等谁 |
|---|---|---|
| 推送 `feature/c-borrow` 并更新 PR #7、关联 Issue #5 | 已完成 | 2026-12-16 已推送 `feature/c-borrow` 至远端（`f7d8361`）；PR #7 标题与描述更新为五项必做，已请求审核人 `huisi164`（A 主审）、`womanface`（B 会签）；Issue #5 关联并勾选前两项，第 3 项待 A 汇入报告后勾选 |
| 审核 B 的 PR #8 与后续完整图书 PR | PR #8 已复核通过 | 2026-12-17 已在 PR #8 提交通过复核意见；后续面向 `main` 的完整图书 PR 待 B 提交后再审 |
| 归档表进入 `main` | 待 A 合并 | A 的 `sql/01_schema.sql`（含 `borrow_record_archive`）与 `sql/03_add_borrow_archive.sql` 在 `feature/a-auth`（PR #6）；C 未改 A 的初始化 SQL，已在临时合并分支与本地 `library_db` 升级脚本上实测通过 |
| `docs/test-record.md` 全组汇总 | 已形成，待 A 汇入报告 | 已收齐 A/B/C 记录并形成 `docs/test-record.md`（按五项必做列出负责人、环境、步骤、预期、实测与证据位置），待 A 汇入 `docs/project-report.md` 并勾选 Issue #5 第 3 项 |
| 真实 MySQL 下 `%`/`_`/`!` 字面匹配 | SQL 语义已验证，页面特殊字符样例未实测 | 已用 MySQL `LIKE ... ESCAPE '!'` 验证 `100%_!` 匹配自身且不匹配 `1000`，另有 `JdbcBorrowRecordDaoTest` 与 Service 替身测试；未在页面逐字构造特殊字符书名，标为“未做页面实测” |
| 演示前重置 `library_demo_db` | 已执行 | 验收日志留存后已重建 `library_demo_db` 四表（先删归档表解除外键，再执行 `99_reset_demo.sql` 并重导 `01`、`02`、`03`），现为种子基线：books 1/1、2/2、3/2，`borrow_records` 1 条种子未归还，归档 0 条；`library_db` 亦为种子基线 |
