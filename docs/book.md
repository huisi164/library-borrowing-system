# 图书管理与检索模块（B）

## 1. 模块范围

| 内容 | 负责 | 说明 |
|---|---|---|
| 库存 DAO 四方法 | B（契约）、C（事务调用） | `lockById` / `decrementAvailable` / `incrementAvailable` / `findById` |
| 图书列表与检索 | B | 读者只看在架，管理员看全部 |
| 新增、编辑、下架 | B | 编辑只改书名和作者，库存只由借还变化 |
| 借还事务 | C | B 只提供库存契约与 `POST /loans/borrow` 入口对接 |
| 登录与角色 | A | 管理端页面依赖 `SESSION.currentUser.role == ADMIN` |

## 2. 路由清单

| 方法与路径 | 处理类 | 行为 |
|---|---|---|
| `GET /books` | `BookListServlet` | 读者检索，参数 `q`；只返回 `is_active = 1` |
| `GET /admin/books` | `AdminBookListServlet` | 管理员列表，可选 `q`；上架与下架都返回 |
| `GET /admin/books/new` | `AdminBookFormServlet` | 新增表单，`bookForm` 为空对象 |
| `POST /admin/books/create` | `AdminBookSaveServlet` | 提交 `title`、`author`、`totalCopies`，初始可借 = 总册数 |
| `GET /admin/books/edit?bookId=` | `AdminBookFormServlet` | 编辑表单，图书不存在返回 404 |
| `POST /admin/books/update` | `AdminBookSaveServlet` | 只提交 `title`、`author`，总册数不可改 |
| `POST /admin/books/deactivate` | `AdminBookDeactivateServlet` | 下架，重复下架给友好提示 |

管理端三个入口统一经过 `AdminGuard`：未登录跳 `login?expired=1`，非 `ADMIN` 直接 403。
A 的 `AuthFilter` 合并后仍保留这层校验，避免路由先于过滤器放行。

## 3. DAO 契约

`BookDao` 分两类方法：

- **自建连接**：`findById`、`searchActive`、`searchAll`、`insert`、`updateMeta`、`deactivate`，方法内部从 `DBUtil` 取连接并关闭自己创建的语句和结果集。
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

## 5. 表单校验

| 字段 | 规则 | 失败结果 |
|---|---|---|
| `title` | 去空白后必填，≤ 200 字符 | 400 + 回填表单 |
| `author` | 去空白后必填，≤ 100 字符 | 400 + 回填表单 |
| `totalCopies` | 正整数，≤ 10000 | 400 + 回填表单 |
| `bookId` | 正整数 | 400；图书不存在 404 |

编辑沿用 `useAffectedRows=false`：原值保存同样返回 1，返回 0 只可能是记录已不存在，映射为 404。

## 6. 页面约定

- 列表属性固定为 `books`，表单回填用 `bookForm`，错误提示用 `errorMessage`。
- 每个 POST 表单都带隐藏字段 `csrfToken`，值取自 `${sessionScope.csrfToken}`。
- 链接统一用 `<c:url>`，文本统一用 `<c:out>`，沿用 A 的 `header.jsp` 与 `BaseServlet`。
- 读者列表的借书表单提交到 `POST /loans/borrow`，字段为 `bookId`，与 C 对齐。
- 新增样式集中在 `assets/css/books.css`，表格与按钮复用 C 的 `loans.css`。

## 7. 本地验证

```powershell
.\mvnw.cmd clean package     # 产物 target/library.war
```

自动化测试覆盖检索过滤、超长关键词、表单校验、原值保存、重复下架等 12 个用例（`BookServiceTest`），随 `mvn package` 一起执行。

页面级验证需要 Tomcat 9 + MySQL 8.4 演示库，步骤见 `docs/test-record-b.md`。
