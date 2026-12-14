# 图书借阅管理系统课程设计报告

**阶段稿**　工程骨架已发布。登录权限模块已完成本机测试。图书和借还章节记录的是小组设计，联合验收后补充实现结果。

## 一、使用场景与分工

图书管理员在柜台登记馆藏，读者按书名或作者检索并借书。还书时由管理员在系统登记归还。要解决的关键问题是同一册图书不能同时借给两个人，归还也只能增加一次库存。

| 成员 | 职责 | 验收依据 |
| --- | --- | --- |
| A | 工程部署、数据库脚本、用户认证、角色权限和报告汇总 | [部署说明](../README.md)与[个人测试记录](test-record-a.md) |
| B | 馆藏维护、检索、库存 DAO 和页面导航 | 图书模块 PR、搜索结果和录入截图，待补 |
| C | 借阅、归还、列表查询、事务和并发验证 | 借还模块 PR、并发结果及库存对账，待补 |

## 二、请求如何经过 MVC 各层

以读者登录为例。浏览器提交表单，三个过滤器依次处理 UTF-8、访问权限与表单令牌。`LoginServlet` 取得用户名和密码，调用 `AuthService.authenticate`。服务层委托 `JdbcUserDao` 用参数化查询读取用户，核对密码哈希后只返回登录所需的编号、用户名与角色。DAO 使用 try-with-resources 关闭连接、语句和结果集。

登录失败时，Servlet 将统一的错误提示和用户名放入 request，再转发给 JSP。登录成功时更新会话编号及令牌，把 `LoginUser` 放入 `currentUser`，重定向到角色首页。JSP 用 EL 与 JSTL 展示数据，`web.xml` 禁止 Java 脚本片段。表单令牌和登录身份分别验证，拥有正确令牌的读者仍不能访问管理页。

## 三、数据模型

```mermaid
erDiagram
    users ||--o{ borrow_records : borrows
    books ||--o{ borrow_records : appears_in
    users {
        bigint id PK
        varchar username UK
        varchar password_hash
        varchar role
    }
    books {
        bigint id PK
        varchar title
        varchar author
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
        bigint active_book_id
    }
```

一本书目可以有多册，系统按书目维护总册数和可借数。借阅记录将用户与书目关联。归还时间为空时，数据库生成列 `active_book_id` 等于图书编号，组合唯一索引 `(user_id, active_book_id)` 限制同一读者重复借阅。归还后生成列变成 NULL，历史记录保留，允许再次借出。

开发库和演示库使用同一套结构。初始化时，《平凡的世界》共 3 册，reader1 有一条未归还记录，因此可借 2 册。可用以下查询找出账目不符的书目，正常结果为零行。

```sql
SELECT b.id, b.title, b.total_copies, b.available_copies, COUNT(r.id) AS on_loan
FROM books b
LEFT JOIN borrow_records r ON r.book_id = b.id AND r.returned_at IS NULL
GROUP BY b.id
HAVING b.total_copies <> b.available_copies + COUNT(r.id);
```

## 四、图书与借还模块设计

B 的图书列表应按编号倒序展示。读者只看在架书目，管理员可以维护书名、作者并下架。查询参数去除首尾空白，按字面处理 !、% 和下划线。下架后保留历史借阅，柜台仍可受理归还。

C 的借期按上海日期计算 14 天。借书时在同一事务内有条件地扣减可借数，再插入借阅记录。重复借阅触发唯一约束时必须回滚。归还时先锁图书行，只更新未归还的记录，成功后才增加库存。两种操作都先处理图书行，以减少锁顺序不一致造成的冲突。

## 五、验收和演示安排

A 已实测三组账号登录、双向越权、退出、过期表单及错误页，详见[测试记录](test-record-a.md)。答辩可用两个独立浏览器会话，分别以读者和管理员访问同一个后台地址，展示 403 与正常进入的差异。随后退出，再次访问受保护地址，说明服务端会话已失效。

| 尚待验收 | 负责人和应记录的证据 |
| --- | --- |
| 主流程 | A 新增一本仅 1 册的书，B 检索并借出，A 登记归还，C 记录库存 1 → 0 → 1 和归还时间 |
| 并发与回滚 | C 提供最后一册、同人重复借、并发归还三组请求结果、记录数和上方对账结果 |
| 独立重装 | B 在新目录与空库部署候选版本，记录提交号、运行版本和关键截图。C 复核借还事务 |
| 发布 | 主流程通过后再标记 v0.2-mvp。全部验收通过后发布 v1.0-final，必要修复使用后续版本 |

## 六、当前限制与改进

演示账号仅用于本机课程实验。当前按书目汇总库存，无法追溯某一册的条码和流转过程。若接入真实馆藏管理，可为每册分配条码，将盘点和损坏登记与单册关联。
