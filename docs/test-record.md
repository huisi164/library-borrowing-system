# 图书借阅管理系统 全组测试汇总

- 汇总人：C 组员
- 整理日期：2026-12-17
- 依据：A、B、C 各自分支的测试记录与 C 本地临时合并验证证据
- 说明：截至本文件整理时，`main` 仍只有工程骨架，PR #6（A）、#7（C）、#8（B 分页合入 B 分支）均未合并到 `main`。最终发布前需在合入后的版本上按本文件复验，并标记 `v1.0-final`。

## 1. 版本与环境

| 模块 | 负责人 | 分支与最新提交 | PR | 状态 |
| --- | --- | --- | --- | --- |
| 注册、登录、角色权限、读者管理、归档表 SQL | A | `feature/a-auth` `4dff374` | #6 | 未合入 `main` |
| 图书管理、检索、图书分页 | B | `feature/b-book-pagination` `af2fd39` | #8（合入 `feature/b-book`） | 待 B 提交面向 `main` 的最终 PR |
| 借阅管理、三表条件分页、事务与并发验收 | C | `feature/c-borrow` `f7d8361` | #7 | 未合入 `main` |
| 全组联合验证（仅本地） | C | 本地临时分支 `verify/c-integration` `4ace58b`，合并 A `4dff374`、B `af2fd39`、C `95e1850` | 不推送 | 仅用于本地复验 |

| 环境项 | 联合验证（C 本机，最新） | A 记录（2026-12-16） | B 记录（2026-12-15） |
| --- | --- | --- | --- |
| 操作系统 | Windows 11 | Windows | Windows |
| JDK | 17.0.21.1（`D:\dev\jdk17`） | JDK 17 | JDK 17.0.21 |
| 构建工具 | Maven Wrapper 3.9.9 | Maven Wrapper 3.9.9 | Maven Wrapper 3.9.9 |
| Web 容器 | Tomcat 9.0.125，`http://127.0.0.1:8080/library` | Tomcat 9.0.109，隔离实例 HTTP 18087 | Tomcat 9.0.109，临时实例 `127.0.0.1:18089` |
| 数据库 | MySQL 8.4.13，`127.0.0.1:3307`，`library_db`、`library_demo_db` | 隔离 MySQL 8.4.11 | MySQL 8.0.46，`127.0.0.1:13389`，`library_demo_db` |
| 应用账号 | `library`（本机开发账号，库级 ALL PRIVILEGES；最小权限验证见 A、B 记录） | `library_app`（仅 SELECT/INSERT/UPDATE；归档表可增查、不可改删） | `library_app`（仅 SELECT/INSERT/UPDATE） |

演示账号：`admin / admin123`、`reader1 / reader123`、`reader2 / reader123`。仅用于本机课程演示，数据库只保存 PBKDF2 哈希，请勿在其他系统复用。

## 2. 自动化测试总览

| 范围 | 测试类（项数） | 结果 | 证据 |
| --- | --- | --- | --- |
| A 分支单独构建 | `AuthServiceTest` 2、`ReaderServiceTest` 5、`PasswordUtilTest` 2 | 9 项通过，0 失败 | `docs/test-record-a.md` |
| B 分支单独构建 | `BookServiceTest` 15 等（B 分支合计 30 项；加入 A 登录后 32 项） | 30 / 32 项通过，0 失败 | `docs/test-record-b.md` |
| C 分支单独构建 | `BorrowRecordServiceTest` 41、`DemoDatabaseGuardTest` 5、`JdbcBorrowRecordDaoTest` 1、`PasswordUtilTest` 2 | 49 项通过，0 失败 | `docs/test-record-c.md` 第 2.1 节 |
| 三方合并（2026-12-16 首次） | A 旧提交 + B `af2fd39` + C `95e1850` | 66 项通过 | `docs/evidence/c/integration-package-summary.txt` |
| **三方最新合并（2026-12-17）** | `JdbcBorrowRecordDaoTest` 1、`AuthServiceTest` 2、`BookServiceTest` 15、`BorrowRecordServiceTest` 41、`ReaderServiceTest` 5、`DemoDatabaseGuardTest` 5、`PasswordUtilTest` 2 | **71 项通过，0 失败，`BUILD SUCCESS`** | `docs/evidence/c/final-integration-2026-12-17.log` |

并发验收（C，`library_demo_db` 种子基线上运行 `BorrowConcurrencyCheck`）：

| 场景 | 轮数 | 预期 | 实测 |
| --- | --- | --- | --- |
| 两人同抢最后 1 册 `book1` | 20 | 恰 1 成功，失败提示「图书暂不可借」，库存 1→0→1，未归还记录复原 | 20/20 PASS |
| 同一读者并发借 2 册 `book2` | 20 | 恰 1 成功，失败提示「你已借阅此书，请归还后再借」，库存 2→1→2，未归还仅 1 条 | 20/20 PASS |
| 同一记录并发归还 | 20 | 恰 1 成功，失败提示「该记录已归还」，`returned_at` 写入一次，库存 0→1 | 20/20 PASS |
| 同一已归还记录并发归档删除 | 10 | 恰 1 成功，另一请求 404「借阅记录不存在」，归档恰 1 条，库存不变 | 10/10 PASS |

对账 SQL（`HAVING total_copies <> available_copies + 未归还记录数`）结果零行；日志 `docs/evidence/c/concurrency-verify.log`，其中 `jdbc:` 出现 0 次。测试库保护拒绝测试：相似库名 `library_demo_db_review` 退出码 1、零写入，日志 `docs/evidence/c/guard-reject-verify.log`。

## 3. 五项课程必做逐项验收

### ① 注册、登录、退出、Session 拦截

负责人：A 实现公开注册与认证，B、C 验证受保护页面。

| 检查点 | 步骤与预期 | 实测 | 证据位置 |
| --- | --- | --- | --- |
| 公开注册 | `POST /register` 新建读者；附带 `role=ADMIN` 仍只能是读者；空白/超长/过短/确认不一致/重名（含大小写差异）返回 400 且不回显密码 | 新账号可登录、只进入 `/books`，菜单无读者管理，访问后台与提交删除均 403；非法输入 400；并发同名注册仅写入 1 人 | `docs/test-record-a.md`（2026-12-16 节）、`scripts/check-auth.ps1` |
| 登录与退出 | 三个种子账号分别登录；`GET /logout` 应 405，错误令牌 403，有效令牌退出后旧会话失效 | 管理员跳 `/admin/books`、读者跳 `/books`；退出后再访问业务页要求重新登录 | `docs/test-record-a.md`、`docs/test-record-c.md` 第 4.1 节 |
| 未登录与过期 | 匿名访问业务页应跳登录；保留表单 122 秒后提交应提示会话过期；停库后提交登录只显示通用 500 | 匿名访问 `/loans` 302 到 `/library/login`；超时 302 到 `/login?expired=1` 且库存仍为 1、2、2，借阅总数仍 1；停库 500 页面不含堆栈/SQL，日志记原因 | `docs/test-record-a.md`、`docs/test-record-c.md` 第 4.1 节 |
| 受保护页面复验 | 读者访问 `/admin/loans`、`/admin/users`、`/admin/loans/edit` 及写接口，管理员访问 `/loans` | 全部 403（读者对 `POST /admin/loans/delete` 亦 403、不写库）；2026-12-17 最新合并版本复验结果相同 | `docs/test-record-c.md` 第 4.1 节、`docs/evidence/c/final-integration-2026-12-17.log` |

### ② 至少两个角色且权限有差异

负责人：A 负责认证与角色过滤，B 负责公共导航，C 负责借阅数据范围。

| 检查点 | 步骤与预期 | 实测 | 证据位置 |
| --- | --- | --- | --- |
| 角色首页与菜单 | `admin` 登录进入 `/admin/books`，`reader1` 进入 `/books`；读者菜单无管理入口 | 角色跳转正确；读者页无 `admin/loans` 等管理链接与按钮 | `docs/test-record-c.md` 第 4.1 节、`docs/evidence/c/final-integration-2026-12-17.log` |
| 越权请求 | 读者构造 `GET /admin/loans`、`/admin/users`、`/admin/loans/edit`、`POST /admin/loans/update`、`POST /admin/loans/delete`；管理员访问 `/loans` | 全部 403，数据库无变化 | `docs/test-record-c.md` 第 4.1 节、`docs/test-record-a.md` |
| 借阅数据范围 | 读者列表与总数只限定 Session 用户，忽略客户端传入的 `userId`；管理员可看全体 | `reader1` 只看到本人 12 条（10+2）；`reader2` 仅 1 条，附加 `userId=2` 仍为 1 条；管理员看到 13 条（10+3） | `docs/test-record-c.md` 第 5 节 |
| 读者管理保护 | 管理员不能改/删自己，不能删除有在借、已还或仅有归档历史的读者 | 三类历史均提示「该读者有借阅记录，无法删除」，库中账号保留；改为 SQL 模拟归档后仍拒绝 | `docs/test-record-a.md`（2026-12-16 节） |

### ③ 每个核心模块完整增删改查，查询分页

负责人：A 管读者账号，B 管图书，C 管借阅记录。

| 模块与负责人 | 步骤与预期 | 实测 | 证据位置 |
| --- | --- | --- | --- |
| 读者账号（A） | 公开注册新增、管理员新增/编辑/删除/搜索/分页；每页 10 条；无历史才能删除 | 公开 1 人 + 管理员新增 11 人，两页 10+2，翻页保留关键词；原值保存成功、重名拒绝、改名后旧会话显示新名；删除无历史读者后记录总数 11 且旧会话要求重新登录 | `docs/test-record-a.md`（2026-12-16 节），A 单独 9 项单测通过 |
| 图书（B） | 管理员新增、编辑、下架（删除）、检索、分页；读者只能检索在架图书；编辑不改库存 | 30 项单测通过；页面冒烟 18/18 两批次通过；12 本书两页 10+2（管理员，含下架）、11 本 10+1（读者，隐藏下架）；原值保存库存不变；下架后可归还，库存 0→1 | `docs/test-record-b.md`、PR #8 |
| 借阅（C） | 读者借出只扣 1 册；管理员设应还日（只改未归还记录的 `dueDate`）、归还、归档删除已归还记录；两端分页每页 10 条 | 41 项借阅测试通过；最新合并版本页面实测库存 1→0→0→1→1；编辑早于借出日 400 且回显；未归还删除提示「请先归还图书」；归档删除后业务行 0、归档 1、库存不变；已归还编辑被拒 | `docs/test-record-c.md` 第 4 节、`docs/evidence/c/final-integration-2026-12-17.log` |
| 分页边界（B、C） | 页码 0、负数、非数字、溢出返回 400；合法超末页回末页；空结果显示空状态；删除最后一行回有效页；筛选跨页保留 | 图书与借阅两端均符合；借阅 `page=0`、`status=bogus`、`q` 超 100 字分别 400 并给出具体提示；删除末页记录后请求 `page=2` 显示第 1/1 页 | `docs/test-record-b.md`、`docs/test-record-c.md` 第 4、5 节 |

### ④ 多表关联和条件分页

负责人：C 展示借阅记录关联用户、图书并分页筛选；B 展示图书按书名或作者筛选后分页。

| 检查点 | 步骤与预期 | 实测 | 证据位置 |
| --- | --- | --- | --- |
| 借阅三表关联（C） | `borrow_records r JOIN users u ON u.id=r.user_id JOIN books b ON b.id=r.book_id`；管理员页显示读者名、书名、作者、借出/应还/归还时间与状态；归档表不参加列表和库存统计 | 页面显示 `reader1`、`三体`、`刘慈欣` 及对应时间、状态；归档记录不出现在业务列表（删除实测后列表与详情均不再出现）；JOIN 未按 `is_active` 过滤，下架仍保留历史（代码核对） | `docs/borrow.md`、`docs/test-record-c.md` 第 4、5 节 |
| 条件分页（C） | `q`、`status`、`page` 每页 10 条，`ORDER BY borrowed_at DESC, id DESC`；读者 `q` 只匹配书名，管理员匹配读者名或书名；状态 `all/active/overdue/returned` 以上海时区当天判断、已还优先；`%`、`_`、`!` 按字面匹配；筛选在数据库分页前生效 | 12+1 样本：`reader1` 全部 10+2、`returned` 10+1、`active` 1；`reader2` 仅 1 条；管理员 10+3；归还逾期记录后状态统计联动；非法 `page/status/q` 400；`escapeLike` 单测与 MySQL `LIKE ... ESCAPE '!'` 语义验证通过 | `docs/test-record-c.md` 第 2.1、5 节，`docs/evidence/c/final-integration-2026-12-17.log` |
| 图书条件分页（B） | 管理员按书名/作者检索含下架书，读者只查在架书；翻页保留关键词，页间无重复 | 12 本书（含 1 本下架）管理员两页 10、2；读者 11 本两页 10、1；前后翻页保留关键词、顺序一致 | `docs/test-record-b.md`（2026-12-15 节）、`docs/book.md` |

### ⑤ 输入校验和友好错误

负责人：每人负责本模块，A 统一错误页。

| 模块 | 步骤与预期 | 实测 | 证据位置 |
| --- | --- | --- | --- |
| 借阅（C） | 非法页码/状态/超长关键词、非法记录 ID、空/格式错误/早于借出日的应还日、已归还编辑、未归还删除、重复操作 | 400 分别提示「页码必须是正整数」「状态筛选只能是 all、active、overdue、returned」「搜索关键词不能超过 100 个字符」「应还日期不能为空，请按 yyyy-MM-dd 填写」「应还日期格式应为 yyyy-MM-dd，例如 2026-12-30」「应还日期不能早于借出日期（2026-12-17）」；回显安全值；`GET edit?recordId=abc` 400、9999 404；未归还删除提示「请先归还图书」；重复归还提示「该记录已归还」；页面不出现 SQL、堆栈 | `docs/test-record-c.md` 第 4 节、`docs/evidence/c/final-integration-2026-12-17.log` |
| 图书（B） | 总册数 0、关键词超过 100 字、非法页码、不存在图书、重复下架 | 总册数 0 返回 400 并回填「总册数必须大于 0」；非法页码 400；不存在图书 404；重复下架提示「该图书已下架，无需重复操作」 | `docs/test-record-b.md` |
| 认证与错误页（A） | 错误账号/密码、无效令牌、角色越权、不存在路径、停库时提交 | 统一中文错误页，不回显明文密码、不泄露堆栈/SQL；500 仅通用提示，日志保留原因；恢复数据库后正常 | `docs/test-record-a.md` |
| 事务异常（C） | 唯一键冲突分来源处理；回滚失败保留原异常；提交失败记录日志；死锁仅确认回滚成功后提示重试 | 仅命中 `uk_borrow_active_book` 才提示重复借阅，`PRIMARY` 等其他 1062 不误报；回滚失败转 `DataAccessException` 并 `addSuppressed` 保留回滚异常；提交失败记录 SEVERE「提交事务失败」并尝试一次回滚；1213/40001 仅在确认回滚后转重试提示 | `docs/test-record-c.md` 第 2.1 节、`docs/borrow.md` |

## 4. 联合验证与证据索引

2026-12-17 在本地临时分支 `verify/c-integration`（A `4dff374` + B `af2fd39` + C `95e1850`）重新打包部署到 Tomcat 9（`library_db` 种子基线）：

- `mvnw -B clean package`：71 项单测通过，打包成功；
- HTTP 冒烟：`/login`、`/register` 200；`reader1` 登录跳 `/books`，`/books`、`/loans` 200，`/admin/loans`、`/admin/users` 403；`admin` 登录跳 `/admin/books`，`/admin/books`、`/admin/loans`、`/admin/users` 200，`/loans` 403；
- 借阅全流程：`reader1` 借《三体》→ 库存 1→0；管理员编辑应还日，早于借出日返回 400 且库不变，合法保存后 `due_date=2027-01-05`、其余字段与库存不变；归还后库存 0→1；归档删除后业务表 0 行、归档 1 行且库存保持 1；实测后清除本次归档行，`library_db` 恢复种子基线（3 本书、1 条种子借阅、归档 0 条、书 1 可借 1）；
- 其余证据：
  - `docs/test-record-a.md`（A：认证、角色、注册与读者管理）
  - `docs/test-record-b.md`、`docs/images/b/*.png`、`scripts/smoke-test-b.ps1`（B：图书管理与检索、分页截图）
  - `docs/test-record-c.md`、`scripts/` 中的并发工具（C：借阅、分页、事务、并发）
  - `docs/evidence/c/concurrency-verify.log`（并发 4 场景完整日志）
  - `docs/evidence/c/guard-reject-verify.log`（相似库名拒绝日志）
  - `docs/evidence/c/integration-package-summary.txt`（2026-12-16 首次合并 66 项测试摘要）
  - `docs/evidence/c/final-integration-2026-12-17.log`（2026-12-17 最新合并 71 项测试、冒烟与全流程实测）
  - `scripts/check-auth.ps1`（A 的 118 条 HTTP 断言脚本）
  - 设计说明：`docs/book.md`（B）、`docs/borrow.md`（C）、`docs/project-report.md`（A，待汇入本汇总）

## 5. 尚待协同与未验证项

| 事项 | 状态 | 说明 |
| --- | --- | --- |
| PR #6、#7、#8 及 B 的最终 main PR 合并 | 待评审/合并 | 目前三支均未进入 `main`；需最新提交获得非作者批准且 `package` 通过后合并 |
| A 将本汇总与三方记录写入 `docs/project-report.md`，并勾选 Issue #5 第 3 项 | 待 A | 本文件已按五项必做好整理，供 A 汇总；C 的 `docs/test-record-c.md` 与证据已推送 |
| 合并后版本的空库重装彩排 | 待补 | 最新 71 项合并验证在本机 `library_db` 上完成，并在 `library_demo_db` 上完成并发与库名保护测试；合入 `main` 后仍需在全新空库与异机按 README 重装复核 |
| 归档表 SQL 进入 `main` | 待 A 合并 | `borrow_record_archive` 在 `feature/a-auth` 的 `sql/01_schema.sql` 与 `sql/03_add_borrow_archive.sql`（PR #6）；干净环境须先导入，归档删除功能才能使用 |
| 页面级 `%`、`_`、`!` 特殊字符书名样本 | 未做页面实测 | 数据库 `LIKE ... ESCAPE '!'` 语义、`escapeLike` 顺序服务测试与 `JdbcBorrowRecordDaoTest` 已覆盖；页面可再用含特殊字符书名点一次筛选确认 |
| 演示库基线 | 已完成 | `library_db`、`library_demo_db` 均为种子基线（3 本书、1 条未归还记录、归档 0 条） |
