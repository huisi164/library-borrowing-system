# B 图书管理与条件分页验收记录

## 2026-12-16 五项必做版

代码提交 `03408ed`，本地分支 `feature/b-book-complete`，基于组长界面分支 `d18b21c`。主线核对时为 `bb59c2f`，A 的 #6 为 `4dff374`，C 的 #7 为 `c961b1c`，B 的 #8 为 `af2fd39`。联调版已有正式 JdbcBookDao 和 A 的登录、注册、读者管理、角色导航。

### 复现环境

- Windows 11、JDK 17、Maven Wrapper 3.9.9、Tomcat 9.0.109、MySQL 8.4.11。使用新建的本机独立实例和空库 library_demo_db，先导入 01_schema.sql，再导入 02_seed.sql。种子数据包括 3 本书。
- 新实例 MySQL 端口 13390，Tomcat 端口 18090。library_app 对 users、books、borrow_records 有 SELECT、INSERT、UPDATE、DELETE 权限，对 borrow_record_archive 仅有 SELECT 和 INSERT 权限。
- JDBC URL 使用 sslMode=REQUIRED，DBUtil 连接执行 SHOW SESSION STATUS LIKE 'Ssl_cipher' 得到 TLS_AES_256_GCM_SHA384。MySQL 客户端会话也确认开启 TLS。Tomcat 本轮通过进程环境变量运行。使用批处理配置时沿用 setenv.bat.example 的整行带引号赋值和 %%2B 转义。
- 部署时把本次构建的 target/library.war 放入独立 Tomcat 的 webapps，启动后访问 /library/login。以下脚本仅在可写入样本的演示库执行。按实际部署地址调整 Base。

```powershell
.\mvnw.cmd -B "-Dtest=BookServiceTest" test
.\mvnw.cmd -B clean package
pwsh -NoProfile -File .\scripts\smoke-test-b.ps1 -Base "http://127.0.0.1:18090/library"
```

### 本轮结果

图书服务测试 24/24，全工程 46/46，均无失败、错误和跳过。最终 HTTP 回归批次 1216182755094 通过 45/45。浏览器另用两个独立会话验证，样本批次 634075。截图和脚本使用各自批次。

| 操作 | 预期 | 实际和证据 |
|---|---|---|
| 公开注册后登录，查看各自导航，读者请求三个后台入口 | 读者 2 个入口，管理员 3 个入口，读者越权返回 403 | 新读者 readerB634075 登录成功，三个地址管理员均为 200，读者均为 403。退出后 GET 与过期 POST 均跳登录 |
| 同一作者林知秋634075 录入 12 本书，另录入 1 本干扰项，下架卷 12 | 按作者、书名“书海漫游634075”分别查询，管理员 10+2、读者 10+1 | 按 id 倒序逐项核对两页书名，无遗漏、无重复。翻页保留词，重新搜索回首页，999 回末页。[管理员首页](images/b/five/admin-1.png) · [末页](images/b/five/admin-2.png) · [读者首页](images/b/five/reader-1.png) · [末页](images/b/five/reader-2.png) · [手机宽度](images/b/five/mobile.png) |
| 新增 10000 册样书并修改书名，先取消删除再确认 | 取消保留、确认后两端消失 | 刷新后取消的书仍在。确认后两端查不到，重复删除 404。[删除成功](images/b/five/deleted.png) |
| 11 本同条件样本翻到末页，删除唯一一条 | 查询条件保留并回到有效页 | 末页830594 剩 10 本，显示第 1 / 1 页 |
| 1 册新书借出后尝试删除，再下架、归还、重试删除 | 在借、已还均保护，下架仍可还 | 库存 1 → 0 → 1，读者看不到下架书，管理员收到提示。[在借拒删](images/b/five/blocked.png) |
| 仅保留归档历史 | 归档外键继续保护，库存为 1 | 独立测试事务把编号 23 对应的已还记录复制到归档表并移出业务表，随后网页拒绝删除并保留图书。库存仍为 1，三本种子库存 1、2、2，库存不一致记录数为 0。[归档拒删](images/b/five/archive-protected.png) |
| 清空《活着》书名并伪造总册数，另测临时书错误回填 | 400，保留作者，显示数据库总册数 | 《活着》仍显示 2 册。批次临时书验证无残留成功提示，修改请求不能覆盖库存 |
| 并发下架与删除冲突 | 下架失败按最新状态提示，删除遇 1451 提示历史冲突 | 单元测试模拟下架与删除时序及 1451、1062 错误分类。未进行双连接并发删书压力测试 |

### 交接与依赖

- A 的 #6 已在本地检查注册固定角色、管理员路由、旧会话复核、退出和归档表外键。当前新版导航已包含 /admin/users。请 A 确认 10000 册上限。主线需要先具备四表和表级权限。
- C 可沿用 03408ed 的 BookDao 和 JdbcBookDao，四个库存接口与调用方式保持兼容。C 的 c961b1c 尚缺编辑应还日和删除归档页面。完整 1 → 0 → 0 → 1 → 1 序列须等 C 更新后联调。上述归档样本只验证 B 的历史保护。
- 本轮为本机独立空库复装。换电脑、最终标签复装、GitHub 正式评审和合并仍待完成。

### 45 项 HTTP 回归输出

```text
[PASS] 管理员登录 :: status=302 location=/library/admin/books
[PASS] 管理员图书列表含演示样书 :: status=200 命中3本=True
[PASS] 新增图书，初始可借=总册数 :: status=302 bookId=35 行数据正确=True
[PASS] 读者登录 :: status=302 location=/library/books
[PASS] 读者中文检索命中新书 :: bookId=35
[PASS] 借出后库存 1 → 0，按钮变暂无可借 :: bookId=35
[PASS] 在借 图书禁止删除 :: bookId=35
[PASS] 下架后读者列表不再展示 :: status=302 管理员显示已下架=True 读者结果行数=0
[PASS] 重复下架给友好提示 :: 提示出现=True
[PASS] 已归还 图书禁止删除 :: bookId=35
[PASS] 已下架图书仍可归还，库存 0 → 1 :: recordId=4 status=302 库存回到1=True
[PASS] 字面匹配 % :: 命中行数=1
[PASS] 字面匹配 _ :: 命中行数=1
[PASS] 字面匹配 ! :: 命中行数=1
[PASS] 超长关键词返回 400 :: status=400
[PASS] 总册数为 0 返回 400 并回填 :: status=400 提示=True
[PASS] 原值编辑保存成功 :: status=302 提示=True
[PASS] 编辑不存在的图书返回 404 :: status=404
[PASS] 读者访问管理端返回 403 :: status=403
[PASS] 编辑忽略伪造库存 :: bookId=39
[PASS] 空书名回填总册数及输入，清除旧提示 :: status=400
[PASS] GET 删除被拒绝 :: status=405
[PASS] 缺失或错误令牌被拒绝 :: status=403/403
[PASS] 读者越权删除被拒绝 :: status=403
[PASS] 非法编号 0 :: status=400
[PASS] 非法编号 -1 :: status=400
[PASS] 非法编号 abc :: status=400
[PASS] 非法编号 9223372036854775808 :: status=400
[PASS] 真实删除后两端无结果，再删返回 404 :: bookId=39
[PASS] 非法册数 -1 :: status=400
[PASS] 非法册数 1.5 :: status=400
[PASS] 非法册数 10001 :: status=400
[PASS] 非法册数 99999999999999999999 :: status=400
[PASS] 非法样本未入库 :: status=200
[PASS] 非法页码 0 :: status=400
[PASS] 非法页码 -1 :: status=400
[PASS] 非法页码 abc :: status=400
[PASS] 非法页码 1.2 :: status=400
[PASS] 非法页码 9223372036854775808 :: status=400
[PASS] /admin/books 条件分页 中文作者1216182755094 :: 10+2
[PASS] /admin/books 条件分页 分页书目1216182755094 :: 10+2
[PASS] /books 条件分页 中文作者1216182755094 :: 10+1
[PASS] /books 条件分页 分页书目1216182755094 :: 10+1
[PASS] 退出后拦截旧页面和过期表单 :: GET=302 POST=302
[PASS] 未登录访问 /books 跳登录页 :: status=302 location=/library/login
```

## 2026-12-15 分页与独立部署复验

基于 B 分支 179f6ef 和本地分页修改。联调在单独目录加入 A 分支 4046ead 的登录实现，B 分支已包含 C 分支 c961b1c。此次按候选代码进行独立部署演练。最终标签发布后仍需从该标签新建目录和空库复验。

使用 JDK 17、Maven Wrapper 3.9.9、Tomcat 9.0.109 和本机独立 MySQL 8.0.46。新库 library_demo_db 运行于 127.0.0.1:13389，按顺序执行 01_schema.sql 和 02_seed.sql。使用 library_app 和 TLS 连接。临时 Tomcat 在 127.0.0.1:18089 启动。测试结束后两个临时实例均已关闭。

| 检查 | 操作和预期 | 实际 |
|---|---|---|
| B 单独构建 | 执行 Maven Wrapper clean package，生成 WAR | 30 项通过，失败、错误、跳过均为 0 |
| 登录联调版 | 加入 A 登录代码重新打包 | 32 项通过，含 15 项图书服务测试 |
| 页面回归 | 在写入分页样本前后分别运行脚本 | 批次 1215194940 和 1215195312 均为 18/18 |
| 管理员检索 | 录入 12 本作者为“中文检索组”的书，修改最后一本书名并下架，搜索“中文检索” | 12 本，分两页显示 10、2 本，已下架书可见 |
| 读者检索 | reader1 搜索相同关键词，下架书应隐藏 | 11 本，分两页显示 10、1 本 |
| 前后翻页 | 点击下一页再返回，检查关键词与书名 | 两种角色均保留关键词，页间无重复，返回后顺序一致，首尾页隐藏无效链接 |
| 边界输入 | 两种角色分别请求 page 为 0、-2、abc、空串、超长整数、999 | 前五种为 400，999 显示末页。搜索无匹配书目显示空结果且无翻页链接 |
| 正常借还 | reader1 借《计算机网络》并查看我的借阅，管理员归还 | 可借数 1 → 0 → 1，借阅记录可见 |
| 下架后归还 | 新增 1 册，借出后下架，按本批次记录归还 | 两批次分别归还记录 2 和 4，库存恢复到 1 |
| JDBC 库存边界 | 事务内锁定存在及缺失 ID，满库存归还、最后一册扣减、零库存再借、下架后归还和再借，最后回滚 | 两轮均通过，原样书库存恢复为 1、2、2 |
| 一致性核对 | 浏览器联调后核对总册数等于可借册数加未还记录数 | 不一致的图书数为 0 |

### 复验入口

先用演示库部署包含登录和借还功能的 WAR。使用 PowerShell 7 在项目根目录执行以下命令，按实际端口调整 Base。脚本会新增测试书和借阅记录，归还时按本批次书名和读者定位。

```powershell
.\mvnw.cmd -B clean package
.\scripts\smoke-test-b.ps1 -Base 'http://127.0.0.1:18089/library'
```

分页复验按表中步骤另行录入 12 本书，用两个独立浏览器会话分别登录。库存边界复验使用独立空库的种子数据，在事务中调用 JdbcBookDao 并回滚。页面脚本的 18 项与分页和库存专项检查分开计数。

### 浏览器截图

![编辑图书并保留总册数](images/b/edit.png)

![管理员能看到已下架图书，共十二本](images/b/admin.png)

![读者检索第一页，共十一本](images/b/reader.png)

![读者检索第二页，仅一本](images/b/reader-last.png)

![借出后在我的借阅中查看记录](images/b/loans.png)
