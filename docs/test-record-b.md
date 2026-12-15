# B 组自测记录（图书管理与检索）

## 0. 本次记录的状态

| 项目 | 状态 |
|---|---|
| 编译打包 `mvn clean package` | 通过，`target/library.war`，27 个单元测试全绿（其中 B 新增 12 个） |
| 页面级联调（Tomcat 9 + MySQL 8.4） | **待执行**，需要先按 README 建库并把 war 部署到 Tomcat |

第 2 节的单元测试结果是真实执行结果；第 3 节的手工场景表需要在部署后逐条勾选“实际结果”，未执行的保持空白，不要提前打勾。

## 1. 环境

| 项 | 值 |
|---|---|
| JDK | Microsoft OpenJDK 17.0.21（`java -version` 显示 17.0.21.0.2） |
| Maven | Apache Maven 3.9.16 |
| 数据库 | 本机 MySQL 8.4，演示库 `library_demo_db` |
| 容器 | Tomcat 9.0.x，入口 `http://localhost:8080/library/login` |
| 账号 | `admin / admin123`（管理员）、`reader1 / reader123`（读者） |

## 2. 单元测试（已执行）

命令：`mvn -B clean package`

| 用例 | 覆盖点 | 结果 |
|---|---|---|
| `readerSearchOnlyReturnsActiveBooks` | 读者检索不返回已下架图书 | 通过 |
| `adminSearchReturnsInactiveBooksToo` | 管理员检索包含已下架图书 | 通过 |
| `searchMatchesTitleOrAuthorAndKeepsNewestFirst` | 书名/作者命中，按 `id DESC` | 通过 |
| `keywordLongerThanLimitIsRejected` | `q` 超过 100 字符抛 `ValidationException` | 通过 |
| `createTrimsTextAndStartsWithFullStock` | 首尾空白被去掉，初始可借 = 总册数 | 通过 |
| `createRejectsBlankTitle` | 书名必填 | 通过 |
| `createRejectsNonPositiveCopies` | 总册数为 0、非数字、空值都被拒 | 通过 |
| `createRejectsOverlongTitle` | 书名超过 200 字符被拒 | 通过 |
| `updateSavesSameValuesWithoutTouchingStock` | 原值保存成功且库存不变 | 通过 |
| `updateMissingBookIsNotFound` | 编辑不存在的图书 → `NotFoundException` | 通过 |
| `deactivateTwiceGivesBusinessError` | 重复下架返回友好提示 | 通过 |
| `deactivateMissingBookIsNotFound` | 下架不存在的图书 → `NotFoundException` | 通过 |

汇总：`Tests run: 27, Failures: 0, Errors: 0, Skipped: 0`。

## 3. 页面级手工场景（待部署后执行）

| # | 场景 | 步骤 | 预期 | 实际 | 结论 |
|---|---|---|---|---|---|
| 1 | 管理员新增图书 | `admin` 登录 → 图书管理 → 新增图书 → 书名「测试书」、作者「B组」、总册数 1 | 列表出现该书，可借 1、总册 1、状态在架 | | |
| 2 | 读者搜索中文 | `reader1` 登录 → 图书检索 → 输入「测试」 | 命中「测试书」，显示可借 1 | | |
| 3 | 借出后库存 1 → 0 | 读者点「借阅」 | 跳转我的借阅并提示借阅成功；图书检索里该书可借 0，按钮变「暂无可借」 | | |
| 4 | 下架后读者看不到 | 管理员下架「测试书」 | 读者检索列表不再出现该书；管理员列表显示已下架 | | |
| 5 | 已有借阅仍可归还 | 管理员到借阅管理归还该书 | 归还成功，库存恢复为 1 | | |
| 6 | 重复下架 | 对同一本书再点一次下架 | 提示「该图书已下架，无需重复操作」，不报错 | | |
| 7 | `%` 字面匹配 | 新增书名含 `%` 的书，检索 `%` | 只命中含 `%` 的书，不是模糊通配 | | |
| 8 | `_` 与 `!` 字面匹配 | 检索 `_`、`!` | 均按字面命中，无异常 | | |
| 9 | 超长关键词 | 检索框粘贴 101 个字符 | 返回 400 错误页 | | |
| 10 | 总册数 0 | 新增时总册数填 0 | 400 并回填表单，提示「总册数必须大于 0」 | | |
| 11 | 原样编辑 | 编辑时书名作者不改直接保存 | 保存成功，提示已更新，库存不变 | | |
| 12 | 编辑不存在图书 | 手工访问 `/admin/books/edit?bookId=99999` | 404 错误页 | | |
| 13 | 读者访问管理端 | `reader1` 登录后访问 `/admin/books` | 403（A 的过滤器或 `AdminGuard` 拦截） | | |
| 14 | 未登录访问 | 退出后直接访问 `/books` | 跳转登录页 | | |

## 4. 待 C / A 确认

- C：`POST /loans/borrow` 的字段名与失败提示是否与读者列表表单一致（当前提交 `bookId`，错误以 flash 显示在「我的借阅」）。
- A：`AuthFilter` 合并后 `/admin/*` 的角色判断由过滤器负责，`AdminGuard` 作为第二道校验是否保留。
- A：`header.jsp` 导航合并时需要在管理员页加上「图书管理 / 借阅管理」入口。
