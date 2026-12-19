# C 组员任务书｜借阅、续借与归还

**可以立即独立完成自己的部分。** 个人分支 `feature/c-counter-loans`，PR 目标 `integration/counter-v2`，本人交接单 [H04](https://github.com/huisi164/library-borrowing-system/blob/integration/counter-v2/docs/handoffs/H04.md)。三人同时开发，个人自测和提交都不需要别人先交付。

## 给本人使用的 AI

1. 用通俗中文先说明负责范围、已有成果、今天第一步、独立完成标准和联测内容。核对 [H00](https://github.com/huisi164/library-borrowing-system/blob/docs/counter-team/docs/handoffs/H00.md)、[H01](https://github.com/huisi164/library-borrowing-system/blob/integration/counter-v2/docs/handoffs/H01.md)、[H03](https://github.com/huisi164/library-borrowing-system/blob/integration/counter-v2/docs/handoffs/H03.md) 及本人分支最新交接与 PR，区分已完成、待验证和未开发。按第一项未完成工作推进，每一步说明文件位置、目的和成功标志，完成一项简短汇报。
2. 仓库 [huisi164/library-borrowing-system](https://github.com/huisi164/library-borrowing-system)。先 `git status -sb`、`git remote -v`、`git fetch origin`，保留本机改动。按 H01 用含 `dacb05c` 的整合分支最新版建个人分支。已有分支沿用。不要从 main、文档分支或其他人的功能分支起步。
3. 使用 JDK 17、Tomcat 9、javax.servlet、JSP/JSTL、JDBC、MySQL 8.4、Maven Wrapper。每人独立测试实例，新空库按 H01 运行 01 和演示用 02，已有数据先核对结构。严禁重置持久库。先执行 `.\mvnw.cmd -B -ntp clean package` 确认基准构建，部署 `target/library.war` 到 `/library`。记录基准和环境。

**先用现有服务跑第一笔申请。** 基准已经有九表、可用借阅码和三个库存方法。你可以独立写完真实业务事务、柜台页面、定时处理和并发测试。测试书直接写入自己的隔离库，申请可从现有表单或正常登录的 HTTP 测试发起。

## C1 · 申请、取消和超时

- [ ] 核对 `BorrowServlet`、`BorrowRecordService`、`JdbcBorrowRecordDao`、`AdminReturnServlet`。把旧的立即借出改成申请待取，堵住只凭记录号归还的路径。保留兼容的既有调用，不能保留绕过核码的业务入口。
- [ ] 先按 [H03](https://github.com/huisi164/library-borrowing-system/blob/integration/counter-v2/docs/handoffs/H03.md) 复验账号接口。申请前独立短事务执行 `CreditService.checkDue`，处理已超时待取。业务事务先 `ReaderDesk.lock` 锁读者，`requireCode` 确认有码。用自己 DAO 按 H01 的 `SELECT … FOR UPDATE` 锁书并读取上架、门槛和库存，无需新增 Book 属性。再锁具体业务行，核对同人同书无在借或待取，按 `ReaderDesk.occupied` 和 `LoanPolicy.checkLoan` 判定资格。
- [ ] `POST /loans/borrow` 只取本人和 bookId。现有 `BookDao.decrementAvailable` 成功 1 行后写 `pickup_holds`，保留 48 小时，投递申请通知。一次事务一起提交，任何失败全部回滚。禁止另开连接查旧快照代替锁内复核。
- [ ] `POST /loans/cancel` 传 holdId。本人取消、到期自动释放、管理员领取只有一种能成功。到达截止时刻即不可领取。取消或超时回补库存和名额并通知。独立监听器定时扫描、启动补查、停止时清理任务，反复扫描不得重复处理。

## C2 · 柜台、续借和归还

- [ ] 在 `admin/loans.jsp` 放柜台入口，`GET /admin/counter` 展示空表，POST 按 H01 的 action 和 code 查询或领取。展示用户、书名、待领截止、借出时间、应还日、距到期或已逾期时长、续借次数。每次写操作从真实记录取归属并 `ReaderDesk.verify`，拒绝旧码、错码、错人、伪造编号。
- [ ] 领取时复核在架、门槛、额度和有效期。名额扣除当前待取后再判断，不重复扣库存，也不因余量为零拒绝已保留的一册。移除待取并建立借阅记录，领取日起算 14 天。只有实际领取计入借阅统计。
- [ ] 保留 `reader/loans.jsp` 的账号组件。在“我的借阅”上方原样显示以下文字。

> 还书请前往线下实际借阅点柜台处归还书籍并出示借阅码。

- [ ] `POST /loans/renew` 逐本传 recordId、days、used。重读本人在借状态和实际次数，校验提交版本，调用 `LoanPolicy.checkRenewal`。按原应还日顺延，不动库存，显示剩余次数和新日期。拒绝越权、重复、0 天和 8 天。
- [ ] `POST /admin/loans/return` 须有 code、recordId，核码后条件更新归还时间，`incrementAvailable` 回补 1 册，同连接调用 `CreditService.settleReturn` 再提交。旧记录可补申请码再还，下架也可还。禁止重复加库存、加分、发信。
- [ ] 调度调用 `checkDue`。申请、取消、过期、领取、续借调用 `MessageService.deliver`，用稳定 ASCII 事件键。归还、信誉和到期类通知由 A 的现有服务生成。保留管理员编辑、已还归档、三表关联、条件分页、催还和统计。

## C3 · 独立测试

准备两位读者、一个管理员、最后一册书及不同门槛和在架状态。用真实库和固定时间覆盖 48 小时前后、换码、逾期第 3／4 天、连续第 4／5 本、重启补查。并发测最后一册、最后一个名额、领取与取消竞争、重复续还。注入通知失败验证整笔回滚。逐本核对库存，核对归档后统计不减。自测通过即可提交 H04。联合测试时再从 B 的新书单发起完整流程。

## 共同规则与完成标准

| 信誉分 | 1 | 2 | 3 | 4 | 5 |
|---|---|---|---|---|---|
| 同时占用上限 | 1 | 3 | 5 | 7 | 10 |
| 单本可续次数 | 0 | 0 | 1 | 1 | 2 |

默认 3 分。待取和在借都占名额，48 小时未取释放。取书后借期 14 天。每次续 1～7 天，到期当天可续，逾期不可续。北京时间提前 3 天、当天、逾期后各提醒一次，逾期第 4 天每笔只扣 1 分，连续按时还 5 本加 1 分。降分保留在借。清理超时后，总册数应等于可借、待取、在借三项之和。

- [ ] 本人分支单独构建成功，页面、权限、业务、数据库和异常场景有真实自测证据。只信 Session 身份，POST 校验 `csrfToken`，不在生产放测试替身。沿用现有界面风格。
- [ ] 按 H01 只修改本人范围。对方未完成的真实联动登记为“待联测”。遇到临时依赖即时更新本人单，写清问题编号、交给谁、复现和解除条件，继续未受影响的工作。
- [ ] 先提交本人代码和测试，记录 `git rev-parse HEAD`。再更新 `docs/handoffs/H04.md` 顶部状态和末尾历史，附代码 SHA、命令、预期与实际、脱敏证据、未测项和下一步。用 `git add -- docs/handoffs/H04.md`、`git diff --cached --check` 检查并单独提交文档。确认个人分支后 `git push -u origin HEAD`，提交至整合分支的 PR，补回链接并核验 GitHub。不得上传账号密码、借阅码、密钥、备份、个人资料或 WAR。
- [ ] 每次交接、接收、阻塞、退回、修复和复验都在 GitHub 更新原单，保留历史，按 H00 规则由 A 同步索引。个人交付后，三人用 [H06](https://github.com/huisi164/library-borrowing-system/blob/integration/counter-v2/docs/handoffs/H06.md) 指定的相同候选版联合测试，各自提交本人回执。仅组长负责 [H07](https://github.com/huisi164/library-borrowing-system/blob/integration/counter-v2/docs/handoffs/H07.md)。
