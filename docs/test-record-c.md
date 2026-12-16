# C 组员测试记录（借出、归还与并发验收）

- 记录人：C 组员
- 运行日期：2026-12-15
- 代码分支：`feature/c-borrow`（基于 `main` 骨架 `2db6bec`）
- 本机环境：Windows 11，JDK 17.0.21.1（`D:\dev\jdk17`），Maven Wrapper 3.9.9，MySQL 8.4.13（127.0.0.1:3307），账号 `library`，并发库 `library_demo_db`

## 1. 数据库准备

`library_db`、`library_demo_db` 均为空库，按顺序导入 `sql/01_schema.sql`、`sql/02_seed.sql` 后基线一致：

| 图书 id | 书名 | total_copies | available_copies | 未归还记录 |
|---|---|---|---|---|
| 1 | 三体 | 1 | 1 | 0（用于最后一册场景） |
| 2 | 活着 | 2 | 2 | 0（用于同一读者并发重复借） |
| 3 | 平凡的世界 | 3 | 2 | 1（种子借阅，record id=1，user_id=2） |

## 2. 单元测试（不依赖数据库）

命令：`.\mvnw.cmd -B test`

结果：

```text
Tests run: 15, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

- `BorrowRecordServiceTest`：13 项通过。覆盖借出成功（库存扣减 + 同连接写入 + 提交、应还日 +14 天）、图书不存在 404、库存为 0 回滚并提示「图书暂不可借」、重复借阅触发 1062 后回滚库存、插入死锁 1213 提示「操作冲突，请重试」、归还成功（锁图书 → markReturned → 加库存 → 提交的顺序断言）、记录不存在、重复归还、加库存失败回滚 `returned_at`、归还锁死锁回滚、读者/管理员列表字段、日期格式、借阅中/已逾期/已归还状态与应还日当天边界。
- `PasswordUtilTest`：原有 2 项通过。

测试替身位于 `src/test/java/com/example/library/support/FakeLibrary.java`，只在测试作用域使用，未进入正式构件。

## 3. 并发验收（真实 JDBC + `library_demo_db`）

环境变量：`LIBRARY_DB_URL=jdbc:mysql://127.0.0.1:3307/library_demo_db?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8`，`LIBRARY_DB_USER=library`，`LIBRARY_DB_PASSWORD` 为本机配置。

命令：

```powershell
.\mvnw.cmd test-compile org.codehaus.mojo:exec-maven-plugin:3.5.0:java '-Dexec.mainClass=com.example.library.tool.BorrowConcurrencyCheck' '-Dexec.classpathScope=test'
```

执行入口：`src/test/java/com/example/library/tool/BorrowConcurrencyCheck.java`。两个线程共享真实 `BorrowRecordService`，各自从 `DBUtil.getConnection()` 获取独立连接并开启事务，用 `CountDownLatch` 同时开始，主线程 `Future.get(15s)` 限时收集结果。

### 场景与结果

| 场景 | 轮数 | 通过标准 | 实测结果 | 结论 |
|---|---|---|---|---|
| 1. `reader1`、`reader2` 同时借最后 1 册（book 1） | 20 | 恰有一次成功，失败提示「图书暂不可借」，库存 1→0，新增 1 条未归还记录；归还后 0→1，复借并归还通过 | 20/20 轮通过：每轮成功=1、失败=1（BusinessException），未归还记录=1，`1→0→1`，复借再归还后基线恢复 | PASS |
| 2. 同一读者同时借有 2 册的同一本书（book 2） | 20 | 恰有一次成功，失败提示「你已借阅此书，请归还后再借」，库存 2→1，只有 1 条未归还记录，失败扣减已回滚；归还后 1→2，复借并归还通过 | 20/20 轮通过：每轮成功=1、失败=1（BusinessException），库存 `2→1→2`，未归还记录=1，`total(2)=available(1)+active(1)` | PASS |
| 3. 同一记录被同时归还 | 20 | 恰有一次生效，失败提示「该记录已归还」，`returned_at` 写入一次，库存只加 1 | 20/20 轮通过：每轮成功=1、失败=1（BusinessException），`returned_at` 非空，库存 `0→1`，未归还记录=0 | PASS |

日志节选（UTF-8）：

```text
[环境] JDBC URL = jdbc:mysql://127.0.0.1:3307/library_demo_db?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8
[基线] 该书一册(id=1) total=1 available=1 active=0
[基线] 该书两册(id=2) total=2 available=2 active=0
[基线] 种子借阅图书(id=3) total=3 available=2 active=1
[PASS] 场景1 第01/20轮 成功=1 失败=1(图书暂不可借) 库存 1→0→1 未归还记录 1→0 复借并归还通过
...
[PASS] 场景2 第20/20轮 成功=1 失败=1(你已借阅此书，请归还后再借) 库存 2→1→2 未归还记录 1→0 复借并归还通过
...
[PASS] 场景3 第20/20轮 成功=1 失败=1(该记录已归还) returned_at 已写入 库存 0→1
[PASS] 原有种子借阅及对应库存保持不变
=== ALL CONCURRENCY CHECKS PASSED (3 个场景) ===
BUILD SUCCESS
```

说明：执行结束时 exec 插件会提示 Connector/J 的 `mysql-cj-abandoned-connection-cleanup` 线程告警，这是驱动清理线程未随隔离线程组立即销毁导致的插件提示，不影响断言结果与退出码（EXIT=0、BUILD SUCCESS）。

### 执行后数据库核对

| 检查项 | 结果 |
|---|---|
| books(id=1) | total=1，available=1，is_active=1 |
| books(id=2) | total=2，available=2，is_active=1 |
| books(id=3) 种子借阅 | total=3，available=2，未归还记录 1 条（id=1，user_id=2，book_id=3，returned_at=NULL），与测试前一致 |
| borrow_records 总量 | 101 条（1 条种子未归还 + 100 条前三场景完成归还的历史记录；其中 book 1 归还 60 条、book 2 归还 40 条） |
| 未归还记录 | 仅种子记录 1 条 |

## 4. 页面级联调（临时整合 A 的 feature/a-auth 本地验证）

为了在 A 的 PR #6 合并前验证 Servlet 与 JSP，本地临时分支将 A 的 `feature/a-auth` 快照与 C 的 `feature/c-borrow` 合并打包，部署到 Tomcat 9（`/library`，连接 `library_db`），用 HTTP 请求走完读者借还与管理端归还。该临时整合不进入 `feature/c-borrow` 提交。

| 操作 | 预期 | 实测 |
|---|---|---|
| `reader1` 登录 | 302 → `/books` | 302，跳转 `/library/books` |
| `GET /loans` | 200，显示种子借阅「平凡的世界」「借阅中」 | 200，字段与状态正确 |
| `POST /loans/borrow bookId=1` | 302 → `/loans`，提示「借阅成功」，库存 1→0 | 302，页面出现「借阅成功」「三体」，`books(id=1).available_copies` 1→0，新增未归还记录 |
| 再次借同一本 `bookId=1` | 业务拒绝，提示「图书暂不可借」并回滚 | 302，库存维持 0，未新增记录 |
| `bookId=abc` / `bookId=999` | 400 / 404 | 400 / 404 |
| `admin` 登录并 `GET /admin/loans` | 200，显示全部记录与归还按钮 | 200，含 reader1 的三体借阅、种子记录及归还表单 |
| `POST /admin/loans/return` 归还三体记录 | 302 → `/admin/loans`，提示「归还成功」 | 302，页面出现「归还成功」「已归还」，`returned_at=2026-12-15 13:46:17`，库存 0→1，该记录不再未归还 |
| 重复归还同一记录 | 业务拒绝「该记录已归还」 | 302，提示「该记录已归还」，库存保持 1 |
| `recordId=0` / `recordId=9999` | 400 / 404 | 400 / 404 |

页面验证后已删除本次在 `library_db` 生成的已归还测试记录，并将库存恢复为种子基线（book1=1、book2=2、book3=2；仅保留种子未归还记录 id=1）。

## 5. 等待正式合并后的事项

- A 的权限 PR #6 合并后，以 `main` 最新代码重新打包部署 Tomcat 9，补拍页面截图：读者登录 → 我的借阅 → 借书 → 库存变化 → 管理员归还 → 库存恢复。
- B 的库存 DAO PR（#3）合并后，用 B 的实现替换本分支的临时 `JdbcBookDao`，重新打包并复跑本文件第 3 节命令，确认并发验收仍全部通过。
- B 提交 PR 时由 C 主审；最终 `docs/test-record.md` 的汇总由 C 向 A 提供本节「事务与测试」内容。
