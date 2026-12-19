# 图书借阅管理系统课程设计报告

**本地联合验收稿 · 2026-12-17**　范围包括用户与读者、馆藏与分类、借还、站内催还、借阅统计。部署见[运行说明](../README.md)，实测及复现见[验收表](course-acceptance.md)。

## 一、使用场景与分工

图书管理员在柜台登记馆藏，读者按书名或作者检索并借书。还书时由管理员在系统登记归还。要解决的关键问题是同一册图书不能同时借给两个人，归还也只能增加一次库存。

| 成员 | 职责 | 验收依据 |
| --- | --- | --- |
| A | 工程部署、数据库脚本、用户认证、读者管理、角色权限和报告汇总 | [部署说明](../README.md)与[个人测试记录](test-record-a.md) |
| B | 馆藏维护、检索、库存 DAO 和页面导航 | [#8 分页](https://github.com/huisi164/library-borrowing-system/pull/8)，[图书说明](book.md) |
| C | 借阅、归还、列表查询、事务和并发验证 | [#7 借还](https://github.com/huisi164/library-borrowing-system/pull/7)，[借还说明](borrow.md) |

以上为原任务分工。[图书封面上传](book.md#8-封面上传)由图书管理模块提供。该功能使用 Servlet 文件上传和 Java ImageIO，相关改动与测试需纳入 AI 使用声明。本轮整合涉及三个模块，实际贡献、个人修改和测试情况由成员分别核对。

读者只能查看自己的借阅记录和借阅中的催还留言，不能访问管理入口。柜台管理员办理归还，修改应还日时不得早于借出日。管理员需要知道累计借出次数、参与借阅人数、已还、在借和逾期数量，以便安排催还。已归档借阅仍计入统计，避免清理业务列表后历史数据丢失。

## 二、请求如何经过 MVC 各层

以读者登录为例。浏览器提交表单，三个过滤器依次处理 UTF-8、访问权限与表单令牌。`LoginServlet` 取得用户名和密码，调用 `AuthService.authenticate`。服务层委托 `JdbcUserDao` 用参数化查询读取用户，核对密码哈希后只返回登录所需的编号、用户名与角色。DAO 使用 try-with-resources 关闭连接、语句和结果集。

登录失败时，Servlet 将统一的错误提示和用户名放入 request，再转发给 JSP。登录成功时更新会话编号及令牌，把 `LoginUser` 放入 `currentUser`，重定向到角色首页。JSP 用 EL 与 JSTL 展示数据，`web.xml` 禁止 Java 脚本片段。表单令牌和登录身份分别验证，拥有正确令牌的读者仍不能访问管理页。

注册和管理员新增共用 ReaderService，角色由写入语句固定为 READER。表单错误保留用户名并清空密码。改名和删除只针对读者，数据库通过唯一键和外键处理并发重名以及历史依赖。读者下次访问业务页时，过滤器按会话中的编号复核身份，更新名称或使已删除账号的会话失效。

读者列表使用同样的角色限制与关键词条件分别统计和取页。查询按编号倒序，每页 10 条。先将过大的合法页码限制到末页，再计算偏移量。翻页时保留关键词。

## 三、数据模型

```mermaid
erDiagram
    users ||--o| readers : identifies
    categories |o--o{ books : groups
    readers ||--o{ borrow_records : borrows
    books ||--o{ borrow_records : appears_in
    readers ||--o{ borrow_record_archive : has_history
    books ||--o{ borrow_record_archive : retained_in
    readers {
        bigint user_id PK,FK
        timestamp enrolled_at
    }
    categories {
        bigint id PK
        varchar name UK
    }
    loan_reports {
        bigint id PK
        varchar name UK
        date start_date
        date end_date
    }
    borrow_record_archive {
        bigint record_id PK
        bigint user_id FK
        bigint book_id FK
        datetime borrowed_at
        date due_date
        datetime returned_at
        datetime deleted_at
    }
    users {
        bigint id PK
        varchar username UK
        varchar password_hash
        varchar role
    }
    books {
        bigint id PK
        bigint category_id FK
        varchar title
        varchar author
        mediumblob cover_jpeg
        int total_copies
        int available_copies
        boolean is_active
    }
    borrow_records {
        bigint id PK
        bigint user_id FK
        bigint book_id FK
        datetime borrowed_at
        date due_date
        datetime returned_at
        varchar reminder
        bigint active_book_id
    }
```

| 表 | 字段与约束 |
| --- | --- |
| users | id 主键，username 唯一，password_hash 存 PBKDF2 哈希，role 仅允许 ADMIN 或 READER |
| readers | user_id 既是主键也是用户外键，enrolled_at 记录档案创建时间。删除账号级联删除无历史的档案 |
| categories | id 主键，name 唯一，最多 40 个字符。仍有图书时外键禁止删除 |
| books | id 主键，category_id 可空。书名、作者上限为 200、100。cover_jpeg 保存可选的压缩封面。总册数为正，可借数不超过总册数 |
| borrow_records | id 主键，user_id 指向 readers，book_id 指向 books，应还日为 DATE，归还时间可空，reminder 记录可撤销的催还留言 |
| borrow_record_archive | record_id 保留原记录编号，外键与业务表相同。保存借出、应还、归还和删除时间 |
| loan_reports | 名称唯一，开始日不晚于结束日。存储时间区间，按借出时间动态匹配，无需关联固定记录编号 |

一本书目可以有多册，系统按书目维护总册数和可借数。借阅记录将用户与书目关联。归还时间为空时，数据库生成列 `active_book_id` 等于图书编号，组合唯一索引 `(user_id, active_book_id)` 限制同一读者重复借阅。归还后生成列变成 NULL，历史记录保留，允许再次借出。

归档表只存已还记录的快照，保留指向读者和图书的外键。删除操作在同一事务先归档再删除原记录，不增减库存。归档表不参与在借统计。

开发库和演示库使用同一套结构。初始化时，《平凡的世界》共 3 册，reader1 有一条未归还记录，因此可借 2 册。可用以下查询找出账目不符的书目，正常结果为零行。

```sql
SELECT b.id, b.title, b.total_copies, b.available_copies, COUNT(r.id) AS on_loan
FROM books b
LEFT JOIN borrow_records r ON r.book_id = b.id AND r.returned_at IS NULL
GROUP BY b.id
HAVING b.total_copies <> b.available_copies + COUNT(r.id);
```

## 四、图书与借还模块设计

图书列表按编号倒序展示，书名或作者关键词可与分类组合，分页时保留两个条件。读者只看在架书目，管理员可以维护书名、作者和分类，支持下架或删除无借阅历史的书目。查询参数去除首尾空白，按字面处理 !、% 和下划线。下架后保留历史借阅，柜台仍可受理归还。

C 的借期按上海日期计算 14 天。借书时在同一事务内有条件地扣减可借数，再插入借阅记录。重复借阅触发唯一约束时必须回滚。归还时先锁图书行，只更新未归还的记录，成功后才增加库存。两种操作都先处理图书行，以减少锁顺序不一致造成的冲突。

### 借阅和归还的核心时序

```mermaid
sequenceDiagram
    actor R as 读者
    actor A as 管理员
    participant W as Servlet
    participant S as BorrowRecordService
    participant B as JdbcBookDao
    participant L as JdbcBorrowRecordDao
    R->>W: 提交 bookId 和令牌
    W->>S: 使用会话中的读者编号借书
    S->>B: 同一连接，条件扣减可借数
    alt 扣减成功
        S->>L: 插入借阅，设置 14 天借期
        alt 写入成功
            S-->>W: 提交并重定向到我的借阅
        else 重复借阅或数据库异常
            S-->>W: 回滚，恢复库存并提示
        end
    else 已下架或库存不足
        S-->>W: 回滚并提示不可借
    end
    A->>W: 提交 recordId 和令牌
    W->>S: 办理归还
    S->>L: 读取图书编号
    S->>B: 锁定图书行
    S->>L: 仅更新未归还记录，清除催还留言
    alt 首次归还
        S->>B: 在总册数限制内恢复库存
        S-->>W: 恢复成功则提交，异常则回滚
    else 重复归还
        S-->>W: 回滚，库存保持不变
    end
```

### 逾期提醒与借阅统计

系统在查找图书和我的借阅页按会话编号查询本人逾期总数，在管理端查询全馆逾期总数。借阅状态满足“尚未归还且应还日期早于上海当天”时显示提醒，点击进入已逾期分页列表。管理员可以添加、编辑和撤销留言。撤销只清除文字，逾期提示由事实决定。归还或重新保存应还日会清除旧留言。

统计页从当前借阅和已归档记录中取数，使用 UNION ALL 汇总每次借阅。每次正常归档将一行从业务表转移到归档表，查询不会重复计算。借阅读者数按 user_id 去重。累计借阅等于已还加在借，逾期属于在借。区间按借出日选取，包含结束日全天。即使之后才还书，当前状态也会随之更新。报表的新增、改名、调整区间和删除只影响查询配置。

### Excel 批量入库与导出

管理员可以从图书管理下载带分类选项的模板。Apache POI 读取上传的单元格，业务层用现有书目规则检查字段，按书名和作者去重。浏览器展示行号、待新增、重复和错误明细。预览阶段只查询，确认时从 Session 提取一次性批次，复核分类和馆藏，在一个 JDBC 事务中批量写入。导出共用列表筛选条件，逐行写入所有页的书目和当前库存。[设计及验收记录](book-excel.md)列出边界与复现步骤。该扩展的 AI 辅助范围包括设计、实现、测试与文档，请按本人实际参与情况申报。

## 五、验收与提交

验收覆盖注册和登录拦截、两种角色、图书和读者管理、借阅归还、逾期提醒、报表、分页、多表关联、错误输入和并发竞争。详见[实际测试记录和现场演示步骤](course-acceptance.md)。原始阶段记录见 [A](test-record-a.md)、[B](test-record-b.md)、[C](test-record-c.md)。

小组提交时补全分工、代码量估算和贡献度自评，互评按附件 3 单独提交教师。每人独立完成不少于 800 字的技术总结，记录本人遇到的 2 至 3 个问题、原理、自学路径和不足。附件 4 需如实登记工具、使用环节、占比、本人修改与验证说明并签名。此次 Codex 辅助涉及数据库升级、DAO、Service、Servlet、JSP、测试及文档，不能仅声明为文字润色。

## 六、当前限制与改进

演示账号仅用于本机课程实验。当前按书目汇总库存，无法追溯某一册的条码和流转过程。若接入真实馆藏管理，可为每册分配条码，将盘点和损坏登记与单册关联。
