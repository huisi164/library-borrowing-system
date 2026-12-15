# B 组自测记录（图书管理与检索）

## 0. 结论

| 项目 | 结果 |
|---|---|
| `mvn clean package` | 通过，`target/library.war` |
| 单元测试 | 29 个全绿（B 新增 `BookServiceTest` 12 个） |
| 页面级联调（Tomcat 9 + MySQL 8） | **18 个场景全部通过** |
| 联调所用分支 | 本地 `test/b-book-with-auth`（`feature/b-book` 合并 `feature/a-auth`，仅为验证登录后页面） |

## 1. 环境

| 项 | 值 |
|---|---|
| JDK | Microsoft OpenJDK 17.0.21（`java -version` 17.0.21.0.2） |
| Maven | Apache Maven 3.9.16 |
| Tomcat | 9.0.125，端口 8080，上下文 `/library` |
| MySQL | 8.0.46，独立测试实例 `127.0.0.1:3307`，库 `library_db` |
| 应用账号 | `library_app`，只有 SELECT / INSERT / UPDATE 权限 |
| 演示账号 | `admin / admin123`、`reader1 / reader123` |
| 基线数据 | 三体 1/1、活着 2/2、平凡的世界 2/3，reader1 有 1 条在借 |

JDBC 参数：`sslMode=DISABLED&characterEncoding=UTF-8&connectionTimeZone=%2B08:00&forceConnectionTimeZoneToSession=true&useAffectedRows=false`。

## 2. 单元测试（`mvn -B clean package`）

```text
Tests run: 29, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

`BookServiceTest` 12 项覆盖：读者检索只返回在架、管理员检索含下架、书名/作者命中与倒序、关键词超长、首尾空白、书名必填、总册数非正整数、书名超长、原值保存不改库存、编辑不存在、重复下架、下架不存在。

## 3. 页面级联调（真实 Tomcat + MySQL，18/18 通过）

| # | 场景 | 预期 | 实际 | 结论 |
|---|---|---|---|---|
| 1 | 管理员登录 | 302 跳 `/admin/books` | 302 → `/library/admin/books` | 通过 |
| 2 | 管理员列表 | 列出三体、活着、平凡的世界 | 三本都在，状态在架 | 通过 |
| 3 | 新增「测试书」1 册 | 302 回列表，可借 1、总册 1 | 302，bookId=4，行数据正确 | 通过 |
| 4 | 读者登录 | 302 跳 `/books` | 302 → `/library/books` | 通过 |
| 5 | 中文检索「测试」 | 命中「测试书」 | 200 且命中 | 通过 |
| 6 | 借出 | 库存 1 → 0，按钮变「暂无可借」 | 302，页面出现「暂无可借」 | 通过 |
| 7 | 下架 | 管理员显示已下架，读者列表不再出现 | 两处表现均符合 | 通过 |
| 8 | 重复下架 | 提示「该图书已下架，无需重复操作」 | 提示出现，无 500 | 通过 |
| 9 | 已下架图书归还 | 归还成功，库存 0 → 1 | recordId=2 归还成功，库存回到 1 | 通过 |
| 10 | 检索 `%` | 只命中书名含 `%` 的一行 | 命中 1 行 | 通过 |
| 11 | 检索 `_` | 只命中书名含 `_` 的一行 | 命中 1 行 | 通过 |
| 12 | 检索 `!` | 只命中书名含 `!` 的一行 | 命中 1 行 | 通过 |
| 13 | 关键词 101 字符 | 400 | 400 | 通过 |
| 14 | 总册数 0 | 400 并回填提示 | 400，提示「总册数必须大于 0」 | 通过 |
| 15 | 原值编辑 | 保存成功且库存不变 | 302 + 「图书信息已更新」 | 通过 |
| 16 | 编辑不存在图书 | 404 | 404 | 通过 |
| 17 | 读者访问 `/admin/books` | 403 | 403 | 通过 |
| 18 | 未登录访问 `/books` | 302 跳登录 | 302 → `/library/login` | 通过 |

脚本：`scripts/smoke-test-b.ps1`（HttpClient + CookieContainer，逐条断言状态码与页面文字）。

## 4. 待 C / A 确认

- C：`POST /loans/borrow` 字段为 `bookId`，失败信息以 flash 显示在「我的借阅」，与读者列表一致。
- A：`/admin/*` 的角色判断由 `AuthFilter` 负责，`AdminGuard` 作为第二道校验保留。
- A：`header.jsp` 合并时在管理员页补「图书管理 / 借阅管理」入口。
