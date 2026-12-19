# B 组员任务书｜图书、检索、库存与列表状态

**可以立即独立完成自己的部分。** 个人分支 `feature/b-counter-books`，PR 目标 `integration/counter-v2`，本人交接单 [H02](https://github.com/huisi164/library-borrowing-system/blob/integration/counter-v2/docs/handoffs/H02.md)。三人同时开发，个人自测和提交都不需要别人先交付。

## 给本人使用的 AI

1. 用通俗中文先说明负责范围、已有成果、今天第一步、独立完成标准和联测内容。核对 [H00](https://github.com/huisi164/library-borrowing-system/blob/docs/counter-team/docs/handoffs/H00.md)、[H01](https://github.com/huisi164/library-borrowing-system/blob/integration/counter-v2/docs/handoffs/H01.md)、[H03](https://github.com/huisi164/library-borrowing-system/blob/integration/counter-v2/docs/handoffs/H03.md) 及本人分支最新交接与 PR，区分已完成、待验证和未开发。按第一项未完成工作推进，每一步说明文件位置、目的和成功标志，完成一项简短汇报。
2. 仓库 [huisi164/library-borrowing-system](https://github.com/huisi164/library-borrowing-system)。先 `git status -sb`、`git remote -v`、`git fetch origin`，保留本机改动。按 H01 用含 `dacb05c` 的整合分支最新版建个人分支。已有分支沿用。不要从 main、文档分支或其他人的功能分支起步。
3. 使用 JDK 17、Tomcat 9、javax.servlet、JSP/JSTL、JDBC、MySQL 8.4、Maven Wrapper。每人独立测试实例，新空库按 H01 运行 01 和演示用 02，已有数据先核对结构。严禁重置持久库。先执行 `.\mvnw.cmd -B -ntp clean package` 确认基准构建，部署 `target/library.war` 到 `/library`。记录基准和环境。

**先做一份可重复的书单样例。** 基准已有九表、封面、Excel、账号摘要及库存方法。你可以独立完成图书表单、查询、库存、两端页面和自动化测试。直接用隔离库模拟已有借阅记录，读者书单的状态查询由你负责。

## B1 · 图书资料与管理

- [ ] 在 `Book`、`BookForm`、`BookService`、`JdbcBookDao`、图书 Servlet 和 `admin/book-form.jsp` 接入 `isbn`、`publisher`、`publishedOn`、`minScore`。对应列见 H01，空 ISBN 存 NULL，去空格和连字符，校验 ISBN-10/13 校验位与唯一性。出版社最长 120 字，日期合法，旧书未知字段留空。
- [ ] 保留书目、分类的增删改查和分页。最低分 1～5，0 表示仅馆内阅览。书目编辑不能重置可借册数、封面或原外借设置。待取、在借、有历史或归档书目不可误删，给出明确提示。
- [ ] 管理员可按 `shelf=on`、`shelf=off` 或空值看上架、下架或全部，组合 `q/categoryId/page`。保持书名、作者检索，支持 ISBN 与出版社。总数、翻页、操作返回和 Excel 导出条件一致。兼容旧模板与新字段，回归封面上传、移除、缺图和导入失败提示。

## B2 · 读者书单由自己完成

- [ ] `BookListServlet` 只取 Session 用户。用本模块独立的查询类按本页书号批量读取本人的 `borrow_records` 和 `pickup_holds`。未还显示“我已借阅”，有效待取显示“待领取”，两者优先于零库存。过期待取不显示待领取。不得改动业务记录或释放库存。
- [ ] 从 `new ReaderDesk().overview(uid)` 仅取 credit、cap、used、hasCode。列表不得输出借阅码。只展示上架书，显示出版资料、库存、最低分。馆内阅览、无借阅码、低分、满额和无库存分别提示原因。允许申请时提交 `POST /loans/borrow`，只传 `bookId` 和 `csrfToken`。
- [ ] 维护 `reader/books.jsp`、`admin/books.jsp`、公共导航、书单分页与公共样式。保留消息角标和借阅管理入口。柜台链接由 C 放在借阅管理页。检查手机和电脑上的长书名、角标和筛选控件。

## B3 · 库存和独立测试

1. 保持 `BookDao.lockById`、`decrementAvailable`、`incrementAvailable` 原签名和返回值。使用调用方连接，不自行提交、回滚或关闭。扣减应防下架、馆内阅览和零库存，恢复不得超过总册数且允许下架后归还。不要让 C 依赖新增抽象方法。
2. 准备两位读者和至少 11 本同条件样书。测试数据在独立库按同一事务构造待取、在借、已还、超时、他人借阅，同步对应库存。切换账号看同一本书，验证本人已借即使余量为零也正确，乙看不到甲的状态。再测第二页、清空条件、导入导出。
3. 两条 JDBC 连接竞争最后一册，只一次成功。主动回滚验证库存恢复，回补到上限后再次回补影响 0 行。保存去标识化结果。
4. 拆分 `scripts/smoke-test-b.ps1` 对旧直接借还的依赖，图书独测检查表单和真实记录展示。原来实际借还的覆盖点登记 H06，不把直接借出当作新版成功。复跑 `scripts/check-book-excel.ps1`。以上完成即可提交 H02，真实点击申请到归还在 [H06](https://github.com/huisi164/library-borrowing-system/blob/integration/counter-v2/docs/handoffs/H06.md) 一起验证。

## 共同规则与完成标准

| 信誉分 | 1 | 2 | 3 | 4 | 5 |
|---|---|---|---|---|---|
| 同时占用上限 | 1 | 3 | 5 | 7 | 10 |
| 单本可续次数 | 0 | 0 | 1 | 1 | 2 |

默认 3 分。待取和在借都占名额，48 小时未取释放。取书后借期 14 天。每次续 1～7 天，到期当天可续，逾期不可续。北京时间提前 3 天、当天、逾期后各提醒一次，逾期第 4 天每笔只扣 1 分，连续按时还 5 本加 1 分。降分保留在借。清理超时后，总册数应等于可借、待取、在借三项之和。

- [ ] 本人分支单独构建成功，页面、权限、业务、数据库和异常场景有真实自测证据。只信 Session 身份，POST 校验 `csrfToken`，不在生产放测试替身。沿用现有界面风格。
- [ ] 按 H01 只修改本人范围。对方未完成的真实联动登记为“待联测”。遇到临时依赖即时更新本人单，写清问题编号、交给谁、复现和解除条件，继续未受影响的工作。
- [ ] 先提交本人代码和测试，记录 `git rev-parse HEAD`。再更新 `docs/handoffs/H02.md` 顶部状态和末尾历史，附代码 SHA、命令、预期与实际、脱敏证据、未测项和下一步。用 `git add -- docs/handoffs/H02.md`、`git diff --cached --check` 检查并单独提交文档。确认个人分支后 `git push -u origin HEAD`，提交至整合分支的 PR，补回链接并核验 GitHub。不得上传账号密码、借阅码、密钥、备份、个人资料或 WAR。
- [ ] 每次交接、接收、阻塞、退回、修复和复验都在 GitHub 更新原单，保留历史，按 H00 规则由 A 同步索引。个人交付后，三人用 [H06](https://github.com/huisi164/library-borrowing-system/blob/integration/counter-v2/docs/handoffs/H06.md) 指定的相同候选版联合测试，各自提交本人回执。仅组长负责 [H07](https://github.com/huisi164/library-borrowing-system/blob/integration/counter-v2/docs/handoffs/H07.md)。
