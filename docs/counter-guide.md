# 图书借阅管理系统 · 演示与答辩指南

本地整合代码为 `64a696a`。本页说明九表版实际行为。旧报告中的直接借出、按编号归还、四列模板等描述保留作历史记录。

## 五分钟演示

1. **打开两个独立会话。** 管理员用普通窗口，读者用隐私窗口，避免后一次登录覆盖前一个 Session。演示账号见 [README](../README.md)。读者在“我的借阅”点“申请借阅码”，已有借阅码时直接展开。投屏时不要展示真实凭据。
2. **先展示检索。** 本机演示库用“校园出版社”加“计算机”分类，管理员再选“在架”。第一页 10 种、第二页 1 种。导出应有 11 条数据，清空条件后还可找到下架的《旧版实验手册》。读者看不到下架书。“数据库课程设计参考资料”仅馆内阅览，“算法练习手册”要求 4 分。默认 3 分的读者可以比较两种限制。
3. **演示管理。** 新增一本书，填 2 册，ISBN 可用 `978-0-306-40615-7`，再上传 PNG 或 JPG。编辑时只改出版社，核对封面和册数不变。再新增同一 ISBN 应提示重复。点击“批量导入”，下载示例，检查后确认，重复检查时三行都应跳过。演示数据会保留。
4. **用最后一册讲清事务。** 读者查《三体》，点“申请借阅”。此时库存从 1 变成 0，自己的列表显示“待领取”，其他读者显示“暂无可借”。在“我的借阅”取消一次，库存回到 1。再次申请。
5. **柜台取还。** 管理员点“借阅管理 → 取还书柜台”，输入读者出示的码，核对书名后确认领取。此时才出现借阅记录，库存仍为 0。读者刷新“我的借阅”，选 7 天并续借一次。展示应还日顺延、剩余次数减少。管理员重新核码归还，库存回到 1。读者查看消息，管理员查看统计。若演示归档，归档后借阅列表移除记录，统计总量不减。

## 在答辩中怎么解释

**可以用《三体》开场。** “我用一本只有一册的书说明系统怎么避免重复借出。读者申请时，数据库先把可借数减到零，同时生成一条待取记录。到柜台领取时，把待取转换为借阅记录，库存不再变化。取消、超时和归还才会把书补回。这样，馆员和读者在不同页面看到的状态都有对应的数据库记录。”

| 操作 | 可借 | 待取 | 未还 | 借阅统计累计 |
|---|---:|---:|---:|---:|
| 初始 | 1 | 0 | 0 | 0 |
| 申请成功 | 0 | 1 | 0 | 0 |
| 柜台领取 | 0 | 0 | 1 | 1 |
| 续借 | 0 | 0 | 1 | 1 |
| 归还 | 1 | 0 | 0 | 1 |
| 已还记录归档 | 1 | 0 | 0 | 1 |

取消或超时从申请状态直接回到初始状态。核对公式为 **总册数 = 可借册数 + 待取册数 + 未还册数**。已超时但尚未清理的行仍占一册，清理完成后只剩有效待取。书单查询本身只读。

### 顺着一次请求讲代码

Java 源码从 [com/example/library](../src/main/java/com/example/library) 开始，页面在 [WEB-INF/views](../src/main/webapp/WEB-INF/views)。

| 课堂追问 | 可以打开的文件与回答重点 |
|---|---|
| 浏览器输入搜索词后发生什么？ | [BookListServlet](../src/main/java/com/example/library/servlet/BookListServlet.java) 读取关键词、分类、页码，从 Session 获取当前用户。BookService 校验参数。[JdbcBookDao](../src/main/java/com/example/library/dao/impl/JdbcBookDao.java) 用占位符绑定条件。Servlet 把结果交给 JSP，JSTL 循环输出。 |
| 为什么翻页和导出结果一致？ | 统计与列表复用 matching，前者计数，后者按 id 倒序加 LIMIT 和 OFFSET。页大小是 10，第二页跳过 10 行。两条查询使用同一事务快照。导出沿用同样的条件，去掉分页。特殊字符 !、% 和 _ 先做字面转义。 |
| 为什么库存为 0 还能看到“我已借阅”？ | [ReaderBookDao](../src/main/java/com/example/library/dao/impl/ReaderBookDao.java) 只查询当前账号和本页书号，一次查出未还与有效待取。[ReaderBooks](../src/main/java/com/example/library/service/ReaderBooks.java) 先判断本人记录，再看库存、信誉及额度。客户端传 userId 无法切换身份。 |
| 怎么保证图书编辑不会把借出的书加回来？ | updateMeta 不更新总册数、可借数或上下架标志。未选择新图也未勾选移除时，更新语句不写封面列。旧表单缺少新字段时保留原值。ISBN 先规范化校验，再靠数据库唯一索引防并发重复。空 ISBN 写 NULL。 |
| 封面和 Excel 如何处理？ | BookCover 校验图片并转为 JPEG。列表只取是否有图，图片请求独立检查权限。BookExcel 用 POI 解析文件，BookImportService 先预览，再在确认事务里复查并批量写入。预览令牌限当前会话，十分钟内只能使用一次。见 [Excel 说明](book-excel.md)。 |
| 两个人抢最后一册怎么办？ | [CounterService.apply](../src/main/java/com/example/library/service/CounterService.java) 先锁读者，再锁图书，然后检查记录和额度。decrementAvailable 还要求上架、允许外借、可借数大于 0，影响行数必须为 1。写待取、扣库存和通知共用同一 Connection，失败整体回滚。 |
| 为什么不能只凭记录号归还？ | [柜台入口](../src/main/java/com/example/library/servlet/AdminCounterServlet.java) 限管理员。领取和归还时从记录重查所属用户，在锁内核验有效借阅码。旧码、错人、已处理的记录都会被拒绝。所有写入走 POST 并检查 CSRF。 |
| 多点一次续借或重复归还会怎样？ | 续借把页面看到的次数 used 与锁内实际次数比对，更新还带上旧版本。归还只改 returned_at 为空的行，回补不超过总册数。已下架的书允许归还。 |
| 关机后错过了提醒怎么办？ | [CounterListener](../src/main/java/com/example/library/listener/CounterListener.java) 在数据库检查成功后扫描，随后每轮结束等 60 秒。逾期与到期通知有事件唯一键，扣分和归还有单独结算标记。停机跨过的提醒时点按重启时的当前状态处理。 |
| 怎样证明实现有效？ | 打开 [库存竞争测试](../src/test/java/com/example/library/service/BookStockMysqlIT.java) 和 [业务并发测试](../src/test/java/com/example/library/service/CounterMysqlIT.java)，解释同步起跑、只成功一次、最终库存和记录数三种断言。 |

## 数据与业务规则

- users 保存身份与角色，readers 保存信誉、连续按时归还次数和借阅码。categories 和 books 维护分类与库存。pickup_holds 表示待领，borrow_records 记录真实借阅，borrow_record_archive 保存归档历史。messages 存站内通知，loan_reports 保存统计区间。
- 信誉 1～5 分对应额度 1、3、5、7、10，单本可续 0、0、1、1、2 次。待取和在借都占名额，降分保留已在借的书。领取复查资格时扣除本次已有名额。
- 每次续 1～7 天，到期当天可续，逾期不可续。临近到期、当天和逾期分阶段提醒。逾期第 4 天单笔扣 1 分，连续按时归还 5 本加 1 分。信誉保底 1 分、封顶 5 分。
- 柜台取还使用页面 POST。项目还保留旧事务测试工具兼容方法，业务网页均已接入 CounterService。旧直接借还测试不能替代本版验收。

## 本地验收记录

2026-12-20，Windows、JDK 17、Tomcat 9.0.125、MySQL 8.4.11、TLS。基准 4f594c4，书目提交 1315451，整合账号更新 a5dfa79，完整功能 64a696a。只在独立演示库执行。测试数据与本机展示库分开。

| 检查 | 实际结果 |
|---|---|
| Maven Wrapper clean package | 基准 100 项，最终 104 项，失败、错误、跳过均为 0 |
| 独立 JDBC 测试 | AccountMysqlIT 3 项、BookStockMysqlIT 1 项、CounterMysqlIT 6 项全部通过。覆盖最后一册、最后一个名额、领取与取消竞争、重复续还、过期、换码、归还结算 |
| HTTP 脚本 | 账号脚本输出 146 条 PASS，图书 57/57。Excel 写入模式 13 条 PASS，另在干净展示库验证预览取消 |
| Chrome 实操 | 两个读者会话与管理员会话。出版社、分类及上架筛选 10+1，导出 11 行。旧四列与新八列均确认入库。ISBN 重复、无效日期、非法门槛拒绝。三体申请、领取、续借 7 天、归还、再申请和取消均通过。核验归档行和消息页 |
| 异常与恢复 | 临时测试触发器拒绝消息写入时，申请返回 500，库存 1、待取 0。触发器已撤销。停机时构造到期待取，启动补查库存 0 → 1，重复扫描通知未重复。69 条书目对账差异 0 |

[电脑书单](images/counter/reader.png) · [手机书单](images/counter/reader-mobile.png) · [另一读者](images/counter/other-mobile.png) · [手机管理](images/counter/admin-mobile.png) · [取还书柜台](images/counter/counter.png)

### 复验顺序

先按 README 配好独立空库 library_demo_db、01 和 02、应用权限和环境变量。下列 JDBC 测试要在原始种子数据上执行。不要对日常使用的数据库运行造数或写入测试。

```powershell
.\mvnw.cmd -B -ntp clean package
.\mvnw.cmd -B -ntp "-Dtest=BookStockMysqlIT,CounterMysqlIT,AccountMysqlIT" test
```

在独立测试实例中导入 [书单样例](../src/test/resources/b-counter.sql) 一次。部署 WAR 后运行下列脚本，按实际端口修改地址。测试结束后停用该独立实例。演示用的“可选演示书目.sql”与测试样例用途不同。

```powershell
$base = 'http://127.0.0.1:18122/library'
./scripts/smoke-test-b.ps1 -Base $base
./scripts/check-book-excel.ps1 -Base $base -WriteDemoData
./scripts/check-auth.ps1 -Base $base -WriteDemoData
```

上述记录仅代表本地功能验证。手机视图使用 Chrome 的 390 像素宽度模拟，未覆盖实体手机或正式服务器。代码、测试和讲解由 AI 辅助完成，课程提交时按实际使用范围填写声明。
