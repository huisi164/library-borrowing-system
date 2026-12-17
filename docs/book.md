# 图书管理与检索模块（B）

## 1. 模块范围

| 内容 | 负责 | 说明 |
|---|---|---|
| 库存 DAO 四方法 | B（契约）、C（事务调用） | `lockById` / `decrementAvailable` / `incrementAvailable` / `findById` |
| 图书列表与检索 | B | 读者只看在架，管理员看全部 |
| 新增、编辑、下架、删除 | B | 编辑只改书名、作者和分类。没有借阅历史的图书可删除，有历史的可下架 |
| 借还事务 | C | B 只提供库存契约与 `POST /loans/borrow` 入口对接 |
| 登录与角色 | A | 管理端页面依赖 `SESSION.currentUser.role == ADMIN` |

## 2. 路由清单

| 方法与路径 | 处理类 | 行为 |
|---|---|---|
| `GET /books` | `BookListServlet` | 读者按 `q` 和 `categoryId` 组合过滤、按 `page` 翻页，只返回 `is_active = 1` |
| `GET /admin/books` | `AdminBookListServlet` | 管理员按 `q` 和 `categoryId` 组合过滤、按 `page` 翻页，包含已下架图书 |
| `GET /admin/books/new` | `AdminBookFormServlet` | 新增表单，`bookForm` 为空对象 |
| `POST /admin/books/create` | `AdminBookSaveServlet` | 提交 `title`、`author`、`categoryId`、`totalCopies`，初始可借 = 总册数 |
| `GET /admin/books/edit?bookId=` | `AdminBookFormServlet` | 编辑表单，图书不存在返回 404 |
| `POST /admin/books/update` | `AdminBookSaveServlet` | 提交 `bookId`、`title`、`author`、`categoryId`，总册数不可改 |
| `POST /admin/books/deactivate` | `AdminBookDeactivateServlet` | 下架，重复下架给友好提示 |
| `POST /admin/books/delete` | `AdminBookDeleteServlet` | 按图书编号确认后删除，重定向保留搜索词和页码 |

管理员通过公共导航访问读者管理、图书管理、借阅管理。读者可查找图书、查看我的借阅。两种角色都显示用户名，退出使用 POST。AuthFilter 拦截未登录访问，GET 跳登录页，失效的业务 POST 跳带 expired=1 的登录页。读者进入管理端返回 403。管理端图书 Servlet 还调用 AdminGuard 校验身份。

### 分类与分页

管理员从图书管理打开 /admin/categories，按页查看分类。新建、改名和删除均需 POST 和 CSRF 令牌。分类名称去除首尾空白，长度 1 至 40，数据库禁止重名。已有关联图书的分类禁止删除。书目允许暂未分类，左连接 categories 显示分类名。更新请求缺少 categoryId 时保留原分类，传空值可清空分类。检索总数与结果使用同样的分类条件和关键词，翻页链接保留两者。

## 3. DAO 契约

`BookDao` 分两类方法：

- **自建连接**包括 findById、searchActive、searchAll、searchPage、insert、updateMeta、deactivate、countBorrowHistory、deleteById。各方法负责释放自己创建的资源。
- **使用传入事务连接**：`lockById`、`decrementAvailable`、`incrementAvailable`，DAO 只关闭自己创建的语句和结果集，提交、回滚、关闭连接都由 C 的 Service 负责。

库存 SQL 的关键点：

```sql
-- 借出：一次 UPDATE 内完成判断与扣减，避免「还剩 1 册两个人同时借」
UPDATE books SET available_copies = available_copies - 1
 WHERE id = ? AND is_active = 1 AND available_copies > 0;

-- 归还：允许已下架图书归还，但不能超过总册数
UPDATE books SET available_copies = available_copies + 1
 WHERE id = ? AND available_copies < total_copies;

-- 加锁：在事务连接上按 ID 锁定图书记录，已下架也允许加锁
SELECT id FROM books WHERE id = ? FOR UPDATE;
```

返回值语义：`lockById` 查到返回 `true`、不存在返回 `false`；两个库存方法返回影响行数，`1` 表示成功，`0` 表示条件不满足。

## 4. 检索规则

1. `q` 先去掉两端空白，空串表示不过滤。
2. 超过 100 个字符返回 `400`（`ValidationException`，字段 `q`）。
3. 匹配书名或作者，SQL 固定 `LIKE ? ESCAPE '!'`；转义顺序是先 `!` 再 `%`、`_`，因此 `%`、`_`、`!` 都按字面匹配。
4. 结果按 `id DESC` 排序，新书在前。
5. 每页 10 本。省略 `page` 时从第 1 页开始，空值、非正整数和超出 long 范围的输入返回 400。有效页码超过总页数时显示末页。无匹配时展示空结果提示。

### 4.1 条件分页的实现

以读者访问 `/books?q=中文检索&page=2` 为例。Servlet 取得关键词和页码，BookService 校验输入，并从读者入口指定只显示在架图书。JdbcBookDao 在同一事务内复用筛选条件，先用 COUNT(*) 取得总数，再按 id 降序执行 LIMIT 和 OFFSET。每页 10 本时，第 2 页跳过前 10 本。假设管理员能查到 12 本，其中 1 本已下架，读者看到的总数就是 11，第 2 页只展示 1 本。

BookPage 把当前页的图书、总数、页码和总页数传回 Servlet。两个列表共用 book-pagination.jsp，通过 c:url 和 c:param 编码并保留关键词。重新提交搜索表单会从第 1 页开始。列表上下架状态由各自的服务入口决定。

### 4.2 管理和借阅流程

管理员新增图书时，总册数与可借册数相同。编辑表单只允许修改书名、作者和分类，库存由借还事务维护。下架保留图书及其借阅记录，读者检索会过滤这条记录。借出时，数据库在一次更新里判断上架状态和可借册数。两人同时借最后一本时，第一笔成功扣减后，第二笔更新影响 0 行。归还时允许锁定已下架图书，并检查可借册数小于总册数。借阅服务统一处理提交和回滚。

### 4.3 删除与下架

管理员点击删除时，确认框会显示图书编号。取消操作后浏览器不发送删除请求。确认后，Servlet 校验权限和正整数编号，CSRF 过滤器核验表单令牌。BookService 先查图书，再合计 borrow_records 与 borrow_record_archive 的历史数。只有两表均无记录才执行参数化的 DELETE FROM books WHERE id = ?。

若检查后另一笔借阅先写入，数据库的 RESTRICT 外键会阻止删除。MySQL 1451 映射为“该书存在借阅记录，无法删除，可改为下架”。目标不存在返回 404，其他数据库错误走通用 500 页面。下架请求若更新 0 行，重新查库区分并发下架和已删除。末页最后一条被删除后，列表按新的总页数回到有效页。

页面实测见 [图书模块验收记录](test-record-b.md)。截图中的作者为分页验收用的演示数据。

## 5. 表单校验

| 字段 | 规则 | 失败结果 |
|---|---|---|
| `title` | 去空白后必填，≤ 200 字符 | 400 + 回填表单 |
| `author` | 去空白后必填，≤ 100 字符 | 400 + 回填表单 |
| `totalCopies` | 正整数，≤ 10000 | 400 + 回填表单 |
| `bookId` | 正整数 | 400；图书不存在 404 |

书名、作者和关键词用 strip() 去除两端空白，包括全角空格。原值保存使用 useAffectedRows=false。编辑失败时清除旧提示，保留书名和作者输入，从数据库重新读取总册数。10000 册沿用当前前后端约定，待 A 最终确认。

## 6. 页面约定

- 列表属性固定为 `books`，表单回填用 `bookForm`，错误提示用 `errorMessage`。
- 每个 POST 表单都带隐藏字段 `csrfToken`，值取自 `${sessionScope.csrfToken}`。
- 链接统一用 `<c:url>`，文本统一用 `<c:out>`，沿用 A 的 `header.jsp` 与 `BaseServlet`。
- 读者列表的借书表单提交到 `POST /loans/borrow`，字段为 `bookId`，与 C 对齐。
- 公共导航沿用新版 common/header.jsp，图书操作列样式位于 assets/css/style.css。

## 7. 本地验证

```powershell
.\mvnw.cmd clean package     # 产物 target/library.war
```

BookServiceTest 共 26 项，覆盖角色过滤、分页、输入边界、原值保存、并发下架、历史保护与外键异常分类。

本轮使用 MySQL 8.4.11 和独立演示库。请按 README 为七张表分别授权。全新空库导入 01、02，三表旧库先应用 03，再按四表库步骤执行 04。
