# 图书借阅管理系统

Java Web 课程小组项目。A 负责部署、注册、登录权限与读者管理，B 负责图书管理与检索，C 负责借还和事务。

**本分支支持读者注册、登录退出、角色权限、读者管理和条件分页。** 公开注册入口 `/register`，管理端读者列表 `/admin/users`。 管理员进入 `/admin/books`，读者进入 `/books`。在图书和借还 Servlet 注册前，对应页面显示登录成功、角色和退出按钮。拟用答辩标签为 `v1.0-final`，通过联合验收后再发布。

## 1. 准备环境

A 在 Windows 上验证了 Microsoft OpenJDK 17.0.21.1、Tomcat 9.0.109、MySQL 8.4.11 和 Maven 3.9.9。项目使用 `javax.servlet`，请选 Tomcat 9。仅在本机开发使用演示数据。首次构建需要联网。设置 `JAVA_HOME`、`CATALINA_HOME`，将 JDK 和 MySQL 的 `bin` 加入 PATH，确认 8080、3306 端口可用。独立 Tomcat 实例请同时设置 `CATALINA_BASE`。

在 PowerShell 中克隆并进入仓库。已有仓库的组员请先保存本地修改并同步 `main`。

```powershell
git clone https://github.com/huisi164/library-borrowing-system.git
Set-Location library-borrowing-system
java -version
.\mvnw.cmd -v
```

两个命令都应该显示 Java 17。若 #6 尚未合入，请从干净克隆执行 `git switch feature/a-auth` 验收 A 的功能。首次验收可运行 `git switch --detach v0.1-skeleton` 检查指定版本。开发前切回 `main`，执行 `git pull --ff-only`，再创建自己的功能分支。

## 2. 数据库准备

### 全新安装

在本机 MySQL 8.4 的管理员会话执行以下 SQL。先将两处密码占位符换成相同的本机随机密码。若库或用户已存在，请先核对数据与权限，避免在已有数据上重复初始化。

```sql
CREATE DATABASE library_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE library_demo_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'library_app'@'localhost' IDENTIFIED BY 'REPLACE_WITH_LOCAL_PASSWORD';
CREATE USER 'library_app'@'127.0.0.1' IDENTIFIED BY 'REPLACE_WITH_LOCAL_PASSWORD';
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

已使用三张表的同学先备份。**不要重跑 01、02 或 99**。每个需要升级的库由管理员单独执行一次，下面以演示库为例。旧库升级不改原有用户、图书、借阅数据。

```powershell
mysql.exe --default-character-set=utf8mb4 -u root -p library_demo_db --execute="source sql/03_add_borrow_archive.sql"
```

### 新装和升级都要配置应用权限

先建表再授权。用管理员检查 `SHOW GRANTS FOR 'library_app'@'localhost'` 和对应的 `127.0.0.1` 账号。旧模板曾授予库级 SELECT、INSERT、UPDATE。若仍有这些权限，请先授予下列表级权限，再对确实存在旧授权的账号和库收回旧的库级授权。MySQL 权限会叠加。仅配置已创建的账号及目标库。

```sql
GRANT SELECT, INSERT, UPDATE, DELETE ON library_db.users TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON library_db.books TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON library_db.borrow_records TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
GRANT SELECT, INSERT ON library_db.borrow_record_archive TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON library_demo_db.users TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON library_demo_db.books TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON library_demo_db.borrow_records TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
GRANT SELECT, INSERT ON library_demo_db.borrow_record_archive TO 'library_app'@'localhost', 'library_app'@'127.0.0.1';
```

例如旧版演示库的 localhost 账号原有上述三项库级授权时，执行 `REVOKE SELECT, INSERT, UPDATE ON library_demo_db.* FROM 'library_app'@'localhost';`。复查 SHOW GRANTS，确认归档表只有 SELECT、INSERT，三张业务表允许 DELETE。应用账号不负责建表。

```powershell
foreach ($db in 'library_db','library_demo_db') {
    mysql.exe --default-character-set=utf8mb4 --protocol=TCP -h 127.0.0.1 -u library_app -p $db --execute="SHOW TABLES; SELECT username,role FROM users; SELECT title,available_copies FROM books ORDER BY id; SELECT COUNT(*) FROM borrow_records WHERE returned_at IS NULL;"
}
```

预期每库有 4 张表，三体、活着、平凡的世界分别可借 1、2、2 册，reader1 有 1 条在借记录。网站演示账号为 `admin / admin123`、`reader1 / reader123`、`reader2 / reader123`。数据库只存 PBKDF2 哈希。请勿在其他系统复用演示密码。

`library_db` 用于日常开发。`library_demo_db` 留给并发测试。**sql/99_reset_demo.sql 会删除演示库四张表**，仅当演示数据可丢弃且需要重测时由管理员执行，之后只对演示库重导 01、02。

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

## 4. 开发交接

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

端口 8080 用于常规部署。A 电脑早期中期包使用 18086，本轮独立验收实例使用 18087。对应启动脚本位于仓库外。不要把旧 WAR 的测试结果记到新提交。

参阅 [A 验收记录](docs/test-record-a.md) 与 [项目报告及五项证据索引](docs/project-report.md)。
