# 图书借阅管理系统

**本地完整演示版**　先看 [功能设计、演示路线与答辩](docs/counter-guide.md)。读者在“我的借阅”中申请借阅码，在书单申请图书，48 小时内到柜台领取。管理员从“借阅管理”进入“取还书柜台”，按码查询后核对书名并办理。领取日起借 14 天，续借从原应还日顺延。部署需要九表结构，已有数据请先阅读第 2 节。

本地整合版使用 JSP、EL、JSTL、Servlet 和 JDBC。读者可注册、检索、借阅并接收站内逾期提醒。管理员可维护读者、图书、分类、借还记录和分时段统计报表。注册入口为 /register，管理员首页为 /admin/books，读者首页为 /books。

| 演示账号 | 密码 | 建议操作 |
| --- | --- | --- |
| admin | admin123 | 图书管理 → 分类管理。借阅管理 → 借阅统计 |
| reader1 | reader123 | 查找图书 → 选择分类和关键词。我的借阅 → 查看《平凡的世界》 |
| reader2 | reader123 | 验证其他读者的记录和留言不可见 |

[项目说明、E-R 图和借还时序](docs/project-report.md) · [本轮复验与答辩操作](docs/course-acceptance.md)

**Excel 批量导入与导出**　管理员在图书管理中点“批量导入”，可下载模板和三条示例数据。上传检查后再确认写入。导出 Excel 包含当前条件下的所有页。[操作说明、限制和测试结果](docs/book-excel.md)。从已含封面的七表版本升级需执行 06。首次构建需联网下载 Apache POI。

**封面版升级提示**　原七表库先检查 books.cover_jpeg 是否存在，缺少时按第 2 节执行 05。管理员可在新增和编辑图书时选择 JPG、PNG 图片。[示例图片](docs/images/b/covers/sample.png) · [封面功能及验收说明](docs/book.md#8-封面上传)

## 1. 准备环境

A 在 Windows 上验证了 Microsoft OpenJDK 17.0.21.1、Tomcat 9.0.109、MySQL 8.4.11 和 Maven 3.9.9。项目使用 `javax.servlet`，请选 Tomcat 9。仅在本机开发使用演示数据。首次构建需要联网。设置 `JAVA_HOME`、`CATALINA_HOME`，将 JDK 和 MySQL 的 `bin` 加入 PATH，确认 8080、3306 端口可用。独立 Tomcat 实例请同时设置 `CATALINA_BASE`。

在 PowerShell 中进入本次交付的源码根目录，确认可见 pom.xml、src 和 sql。仅使用已包含本轮改动的版本。

```powershell
java -version
.\mvnw.cmd -v
```

两个命令都应显示 Java 17。项目使用 Java 17 的 record 和文本块。已安装 Maven 3.9 时也可直接使用 mvn。构建会将 WEB-INF 下的 web.xml、JSP、编译后的 classes 以及依赖放入 target/library.war。WEB-INF/lib 包含 JSTL 1.2、MySQL Connector/J 8.4.0 及其依赖 protobuf-java 3.25.1。Excel 读写采用 poi-ooxml 5.5.1，log4j-to-jul 将其日志交给容器。依赖由 Maven 打包，无需安装 Office。Servlet API 4.0.1 由 Tomcat 9 提供，JUnit 5.11.4 只用于测试。

## 2. 数据库准备

以下三条路径按实际情况选择一条，之后都要配置应用账号和权限。使用 MySQL 8.4 客户端和服务端，检查端口和目标实例。若本机使用非默认端口，请给 mysql.exe 增加 -h 127.0.0.1 -P 端口号，并同步调整 JDBC 地址。

### 一键重建独立演示库

**会删除 library_demo_db 的九张项目表及其数据。只在允许清空的演示实例执行。** 从项目根目录运行，脚本创建演示库，清理旧表，按顺序调用建表和初始化脚本。不操作 library_db。单库演示时后续授权和 JDBC URL 均选择 library_demo_db。

```powershell
mysql.exe --default-character-set=utf8mb4 -u root -p --execute="source sql/rebuild-demo.sql"
```

### 创建全新空库并保留其他数据库

在本机 MySQL 8.4 的管理员会话执行以下 SQL。若库或用户已存在，请先核对数据与权限，避免在已有数据上重复初始化。

```sql
CREATE DATABASE library_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE library_demo_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
```

回到项目根目录，在 PowerShell 中导入。先建表，再写入样本。按提示输入对应的 MySQL 密码。

```powershell
foreach ($db in 'library_db','library_demo_db') {
    foreach ($file in 'sql/01_schema.sql','sql/02_seed.sql') {
        mysql.exe --default-character-set=utf8mb4 -u root -p $db --execute="source $file"
        if ($LASTEXITCODE) { throw "导入失败 $db $file" }
    }
}
```

### 已有库升级

先备份、停应用并确认库名。脚本以所选数据库为目标，下面以 library_demo_db 为例。**只执行适用于当前结构的步骤。** 先运行 SHOW TABLES 和 SHOW COLUMNS FROM books LIKE 'cover_jpeg' 确认当前版本。

| 当前结构 | 执行顺序 |
| --- | --- |
| 三表旧库 | 03 → 04 → 05 → 06 |
| 已有归档表的四表库 | 04 → 05 → 06 |
| 原七表库，尚无 cover_jpeg | 05 → 06 |
| 已有 cover_jpeg 的七表库 | 只运行 06 |
| 已应用 06 或本版全新安装 | 跳过本节 |

06 增加读者信誉与借阅码、书目和借阅扩展字段、待取表与站内信表。先检查 readers.credit、books.isbn、borrow_records.credit_settled、messages 和 pickup_holds，部分存在时停止并对照备份。请勿重复执行。旧试验版 05_counter.sql 不能和本版叠加。

05 仅增加可空的 MEDIUMBLOB 列，无须重导演示数据，也无须额外的本地上传目录。应用沿用 books 表的读写权限。

```powershell
mysql.exe --default-character-set=utf8mb4 -u root -p library_demo_db --execute="source sql/03_add_borrow_archive.sql"
mysql.exe --default-character-set=utf8mb4 -u root -p library_demo_db --execute="source sql/04_course.sql"
mysql.exe --default-character-set=utf8mb4 -u root -p library_demo_db --execute="source sql/05_book_cover.sql"
mysql.exe --default-character-set=utf8mb4 -u root -p library_demo_db --execute="source sql/06_counter.sql"
```

04 仅执行一次，要求旧库沿用原脚本外键名、所有借阅人均为 READER。它按账号编号回填读者档案，旧书保留为未分类，历史和库存不重置。enrolled_at 为档案建档时间，旧用户按迁移时间记。MySQL DDL 会隐式提交，出错后先检查结构和备份，避免重复执行。

### 新装和升级都要配置应用权限

如未建立应用用户，将两处占位符替换为同一本机随机密码后运行。已有应用用户跳过。

```sql
CREATE USER 'library_app'@'localhost' IDENTIFIED BY 'REPLACE_WITH_LOCAL_PASSWORD';
CREATE USER 'library_app'@'127.0.0.1' IDENTIFIED BY 'REPLACE_WITH_LOCAL_PASSWORD';
```

先建表再授权。用管理员检查 `SHOW GRANTS FOR 'library_app'@'localhost'` 和对应的 `127.0.0.1` 账号。旧模板曾授予库级 SELECT、INSERT、UPDATE。若仍有这些权限，请先授予下列表级权限，再对确实存在旧授权的账号和库收回旧的库级授权。MySQL 权限会叠加。仅配置已创建的账号及目标库。

```sql
GRANT SELECT, INSERT, UPDATE, DELETE ON library_db.users TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON library_db.readers TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON library_db.messages TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON library_db.pickup_holds TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON library_db.categories TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON library_db.loan_reports TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON library_db.books TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON library_db.borrow_records TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
GRANT SELECT, INSERT ON library_db.borrow_record_archive TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON library_demo_db.users TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON library_demo_db.readers TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON library_demo_db.messages TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON library_demo_db.pickup_holds TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON library_demo_db.categories TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON library_demo_db.loan_reports TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON library_demo_db.books TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON library_demo_db.borrow_records TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
GRANT SELECT, INSERT ON library_demo_db.borrow_record_archive TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
```

例如旧版演示库的 localhost 账号原有上述三项库级授权时，执行 `REVOKE SELECT, INSERT, UPDATE ON library_demo_db.* FROM 'library_app'@'localhost';`。复查 SHOW GRANTS，确认归档表只有 SELECT、INSERT，其余业务表允许 DELETE。应用账号不负责建表。

```powershell
foreach ($db in 'library_db','library_demo_db') {
    mysql.exe --default-character-set=utf8mb4 --protocol=TCP -h 127.0.0.1 -u library_app -p $db --execute="SHOW TABLES; SELECT username,role FROM users; SELECT title,available_copies FROM books ORDER BY id; SELECT COUNT(*) FROM borrow_records WHERE returned_at IS NULL;"
}
```

预期新库有 7 张表，三体、活着、平凡的世界分别可借 1、2、2 册，reader1 有 1 条在借记录。网站演示账号为 `admin / admin123`、`reader1 / reader123`、`reader2 / reader123`。数据库只存 PBKDF2 哈希。请勿在其他系统复用演示密码。

`library_db` 用于日常开发。`library_demo_db` 留给并发测试。**sql/99_reset_demo.sql 会删除演示库九张表**，仅当演示数据可丢弃且需要重测时由管理员执行，之后只对演示库重导 01、02。

## 3. 配置 Tomcat 并打包

在 PowerShell 中确定部署目录。首次部署时把配置模板复制到 Tomcat 实例的 bin 目录，打开副本，将密码占位符改成本机应用账号密码。真实配置留在仓库外。

```powershell
$base = if ($env:CATALINA_BASE) { $env:CATALINA_BASE } else { $env:CATALINA_HOME }
$config = Join-Path $base 'bin\setenv.bat'
if (-not (Test-Path $config)) { Copy-Item setenv.bat.example $config }
notepad.exe $config
```

IDE 直接设置 `LIBRARY_DB_USER=library_app`、`LIBRARY_DB_PASSWORD` 和以下 `LIBRARY_DB_URL`。批处理文件中的 `%%2B` 对应环境变量里的 `%2B`。保持 MySQL 的 TLS 开启，业务日期统一按上海时间。使用演示库时只切换 URL 中的库名，然后重启应用。

```text
jdbc:mysql://127.0.0.1:3306/library_db?sslMode=REQUIRED&characterEncoding=UTF-8&connectionTimeZone=%2B08:00&forceConnectionTimeZoneToSession=true&useAffectedRows=false
```

在项目根目录构建并部署到空闲的本地 Tomcat。确认 HTTP Connector 的 `URIEncoding` 为 UTF-8。重新部署前先停止旧实例。

```powershell
.\mvnw.cmd -B clean package
if ($LASTEXITCODE) { throw '构建失败' }
jar tf target\library.war | Select-String 'WEB-INF/lib'
Copy-Item target\library.war (Join-Path $base 'webapps')
& (Join-Path $env:CATALINA_HOME 'bin\catalina.bat') run
```

控制台应显示 Tomcat 9 和 Java 17。`logs/localhost*.log` 应出现 `Library DB ready`。打开 [登录页](http://localhost:8080/library/login)，应显示中文用户名和密码输入框，查看页面源代码可见非空的 `csrfToken`。按 Ctrl+C 停止前台 Tomcat。若出现 404，请先检查 WAR 名称与启动日志，数据库检查失败时核对三个变量和应用账号授权。

### 数据库连接与页面耗时

每个应用实例使用一个 HikariCP 连接池，最少保留 1 条空闲连接，最多使用 10 条连接。沿用上述三个环境变量和 TLS 设置。调用方用 `try-with-resources` 归还连接，事务仍由业务层提交或回滚。Tomcat 卸载应用时先停止定时检查，再关闭连接池。

在本机使用 01 和 02 初始化的独立演示库，启动应用后用 PowerShell 7 运行以下脚本。它登录演示账号，对每个页面预热 20 次，再串行请求 100 次，检查样本书名并输出中位数和第 95 百分位耗时（毫秒）。计时包含 HTTP 响应正文，不含登录、静态资源和浏览器渲染。比较两个版本时请使用相同的数据库、JDBC 设置和 Tomcat 配置。读者访问会触发到期检查。

```powershell
./scripts/measure-pages.ps1 -Base http://127.0.0.1:8080/library
```

在配置了同一演示库环境变量的终端执行 `mvn test -Dtest=DBUtilMysqlIT` 可检查连接复用、未提交写入的回滚和事务设置的恢复。

## 4. 开发交接

### MVC 分层与实体

- Servlet 接收请求并调用 Service，JSP 通过 EL 和 JSTL 展示结果。以领取为例，`CounterService.collect` 负责核对借阅码、判断借阅资格和组织事务，`CounterDao` 负责锁定待取记录、删除有效预约和插入借阅记录，`MessageDao` 负责写入通知。三项写入共用同一条 JDBC 连接，任意一步失败都会回滚。
- `ReaderDeskDao` 负责读者资料和借阅码，`CreditDao` 负责到期检查和信誉结算的数据读写。是否扣分、是否奖励、何时提醒由 `CreditService` 判断。启动时的表结构检查由 `SchemaDao` 只读执行。
- `entity` 下的 `Book`、`BorrowRecord`、`User`、`Category` 和 `Publication` 提供公共无参构造方法及属性读写方法。`Role` 是角色枚举。Excel 预览保存出版资料副本，防止后续修改改变待确认的内容。执行 `mvn test -Dtest=EntityBeanTest` 可检查属性读写和副本隔离。

### 模块协作

- A 的读者管理入口为 `/admin/users`，已在管理员导航接入，B 合并公共样式时保留此链接。C 删除已归还借阅时，在同一事务先保存 `borrow_record_archive(record_id,user_id,book_id,borrowed_at,due_date,returned_at,deleted_at)`，再删除原记录。归档的两个外键禁止删除有历史的读者和图书。

- B 的图书模块和 C 的借还模块需使用同一份正式库存 DAO。事务内统一使用 Service 提供的连接。`DBUtil.getConnection()` 抛出 `SQLException`，连接由创建方关闭。
- Servlet 继承 `BaseServlet`。GET 调用 `moveFlash(request)` 后用 `render(request, response, "reader/books")` 进入视图。重定向前调用 `flash(request, "success", "操作成功")`。表单错误调用 `clearFlash(request)`，将 `errorMessage` 放在 request。
- JSP 参考 `WEB-INF/views/login.jsp`，表单使用 POST、`<c:url>` 和隐藏字段 `csrfToken`。页面引用 `common/header.jsp`。业务使用 `sessionScope.currentUser` 的 `id`、`username`、`role`。用户编号由服务端取得。
- 在自己的分支执行 `./mvnw -B clean package` 后提交 PR，附复现步骤和结果，请另一位成员评审。`main` 保持可部署。

## 5. 注册与读者管理验收

1. 打开 [注册页](http://localhost:8080/library/register)，用户名去掉首尾空白后为 1–50 个字符，密码为 8–64 个字符，两次输入须一致。公开注册固定为普通读者。注册成功后登录，读者无法查看管理页。
2. 在另一个独立浏览器会话登录管理员，从“读者管理”新增、查询、编辑和删除读者。每页 10 条，关键词按字面匹配。读者改名后原会话下次访问业务页会显示新名字。无借阅历史的读者可删除，已删除的账号不能继续使用原会话。
3. 有在借、已还或已归档记录的读者不可删除。注册密码仅保存 PBKDF2 加盐哈希。注册和管理操作都要求有效的 CSRF 令牌。
4. 在项目根目录用 PowerShell 7 执行下列命令。默认检查不创建新账号。第二条还要写入和清理本批临时读者，**仅限已确认指向独立、可丢弃的演示库的本机实例**。端口与实际部署一致。

```powershell
./scripts/check-auth.ps1 -Base http://127.0.0.1:8080/library
./scripts/check-auth.ps1 -Base http://127.0.0.1:8080/library -WriteDemoData
```

端口 8080 用于常规部署，验收时请换成实际端口。

参阅 [A 验收记录](docs/test-record-a.md) 与 [项目报告及五项证据索引](docs/project-report.md)。
