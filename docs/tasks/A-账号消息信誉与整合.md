# A 组员任务书｜用户、权限、信誉、消息与借阅码

**可以立即独立完成自己的部分。** 个人分支 `feature/a-counter-account`，PR 目标 `integration/counter-v2`，本人交接单 [H03](https://github.com/huisi164/library-borrowing-system/blob/integration/counter-v2/docs/handoffs/H03.md)。三人同时开发，个人自测和提交都不需要别人先交付。

## 给本人使用的 AI

1. 用通俗中文先说明负责范围、已有成果、今天第一步、独立完成标准和联测内容。核对 [H00](https://github.com/huisi164/library-borrowing-system/blob/docs/counter-team/docs/handoffs/H00.md)、[H01](https://github.com/huisi164/library-borrowing-system/blob/integration/counter-v2/docs/handoffs/H01.md)、[H03](https://github.com/huisi164/library-borrowing-system/blob/integration/counter-v2/docs/handoffs/H03.md) 及本人分支最新交接与 PR，区分已完成、待验证和未开发。按第一项未完成工作推进，每一步说明文件位置、目的和成功标志，完成一项简短汇报。
2. 仓库 [huisi164/library-borrowing-system](https://github.com/huisi164/library-borrowing-system)。先 `git status -sb`、`git remote -v`、`git fetch origin`，保留本机改动。按 H01 用含 `dacb05c` 的整合分支最新版建个人分支。已有分支沿用。不要从 main、文档分支或其他人的功能分支起步。
3. 使用 JDK 17、Tomcat 9、javax.servlet、JSP/JSTL、JDBC、MySQL 8.4、Maven Wrapper。每人独立测试实例，新空库按 H01 运行 01 和演示用 02，已有数据先核对结构。严禁重置持久库。先执行 `.\mvnw.cmd -B -ntp clean package` 确认基准构建，部署 `target/library.war` 到 `/library`。记录基准和环境。

**从现有成果起步。** 九表迁移、账号服务和消息功能已随 `ac95ff2` 交付。H03 留有当时的测试结果。先对照本机分支和记录，优先补缺失的权限边界和持久化证据，已有功能不用重写。作为组长，联合测试和发布是你的后续职责，不影响个人模块交付。

## A1 · 账号和权限

- [ ] 在 `AuthFilter`、`CsrfFilter`、`ReaderService`、`JdbcReaderDao`、`admin/users.jsp` 复查注册、登录、退出、Session 失效、角色入口差异、读者增删改查及条件分页。读者不能自行调分或访问柜台。检查上传的令牌处理，避免破坏封面和 Excel。
- [ ] 在独立库创建两个读者。验证新用户默认 3 分，同名、空值、错误令牌都有清楚提示。已借、待取、历史关联的账号删除必须安全拒绝，不丢原记录。直接插入测试待取样本即可覆盖外键场景。
- [ ] 维护 `ReaderDesk`、`LoanCodeServlet` 和 `common/reader-account.jsp`。同时仅一个有效码，10 位且含数字、大小写字母，大小写敏感、唯一冲突重试。验证重复申请、管理员查询与注销、旧码失效、重办后账号仍关联原记录。C 只引用组件和核码接口。

## A2 · 消息与信誉

- [ ] 在 `MessageService`、`MessagesServlet` 和读者管理页检查收件箱分页、未读数、批量已读和删除，管理员勾选多名读者群发、批量撤回本人已发消息。核对 1～800 字、中文、转义、空选、误选其他人的消息，确保不同账号互不影响。
- [ ] 在 `LoanPolicy`、`CreditService` 验证下表全部额度、续借和计分边界。用固定日期构造在借与已归还记录，直接调用 `checkDue` 和 `settleReturn`。分别试重复执行、事务回滚、逾期第 3／4 天、归还第 4／5 本、逾期打断连续次数以及上下限。
- [ ] 验证临期、到期、逾期、扣分、加分、归还和注销通知。系统消息正文支持中文，事件键使用 ASCII 并去重。A 提供事务方法，C 触发借阅事件与定时扫描，A 不再建第二个调度器。

## A3 · 独立验证与交付

1. 先在新建的独立 `library_demo_db` 导入 01、02，配置本机数据库环境变量。在原始演示数据上执行 `.\mvnw.cmd -B -ntp "-Dtest=AccountMysqlIT" test`。该测试需默认账号和记录 1，先于改写演示记录的脚本运行。
2. 部署到隔离 Tomcat，按 H03 运行 `scripts/check-auth.ps1`。保存新账号、码是否有效、消息和分数的脱敏对照，重启服务并复查。用隔离副本演练七表有、无封面两条升级路径，确认可还原。
3. A 独测通过即可更新 H03。没有代码差异时保留原代码 SHA，单独提交新增证据。不要改图书或借阅页面、库存 DAO 和调度器。

## 组长后续工作

个人交付后可立即准备测试样例与恢复演练。按各分支的最新交接记录同步 H00。三人代码齐备时按 [H06](https://github.com/huisi164/library-borrowing-system/blob/integration/counter-v2/docs/handoffs/H06.md) 组织同版本联测，核验分数、消息、权限和数据恢复。全部通过后按 [H07](https://github.com/huisi164/library-borrowing-system/blob/integration/counter-v2/docs/handoffs/H07.md) 发起至 main 的 PR，遵守审查与授权要求，逐项记录合并、升级和可访问性。

## 共同规则与完成标准

| 信誉分 | 1 | 2 | 3 | 4 | 5 |
|---|---|---|---|---|---|
| 同时占用上限 | 1 | 3 | 5 | 7 | 10 |
| 单本可续次数 | 0 | 0 | 1 | 1 | 2 |

默认 3 分。待取和在借都占名额，48 小时未取释放。取书后借期 14 天。每次续 1～7 天，到期当天可续，逾期不可续。北京时间提前 3 天、当天、逾期后各提醒一次，逾期第 4 天每笔只扣 1 分，连续按时还 5 本加 1 分。降分保留在借。清理超时后，总册数应等于可借、待取、在借三项之和。

- [ ] 本人分支单独构建成功，页面、权限、业务、数据库和异常场景有真实自测证据。只信 Session 身份，POST 校验 `csrfToken`，不在生产放测试替身。沿用现有界面风格。
- [ ] 按 H01 只修改本人范围。对方未完成的真实联动登记为“待联测”。遇到临时依赖即时更新本人单，写清问题编号、交给谁、复现和解除条件，继续未受影响的工作。
- [ ] 先提交本人代码和测试，记录 `git rev-parse HEAD`。再更新 `docs/handoffs/H03.md` 顶部状态和末尾历史，附代码 SHA、命令、预期与实际、脱敏证据、未测项和下一步。用 `git add -- docs/handoffs/H03.md`、`git diff --cached --check` 检查并单独提交文档。确认个人分支后 `git push -u origin HEAD`，提交至整合分支的 PR，补回链接并核验 GitHub。不得上传账号密码、借阅码、密钥、备份、个人资料或 WAR。
- [ ] 每次交接、接收、阻塞、退回、修复和复验都在 GitHub 更新原单，保留历史，按 H00 规则由 A 同步索引。个人交付后，三人用 [H06](https://github.com/huisi164/library-borrowing-system/blob/integration/counter-v2/docs/handoffs/H06.md) 指定的相同候选版联合测试，各自提交本人回执。仅组长负责 [H07](https://github.com/huisi164/library-borrowing-system/blob/integration/counter-v2/docs/handoffs/H07.md)。
