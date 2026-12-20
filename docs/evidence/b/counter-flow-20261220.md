# 预约与柜台借还补验

2026-12-20 北京时间，`local/counter-complete`，HEAD `a2827ff`，应用代码 `64a696a`。远端 H00 和三份任务书版本 `06b7908`，H01 与 H06 版本 `4f594c4`。本记录是本机补测，未代签 H06。

复用已构建的 library.war，部署包、target 和完整演示版三处 SHA-256 均为
`2905B9BDE1EFA2F757CC25F408831C526FE1BEC0D7B29F4D2F4E92B0DD2310E7`。
使用 Java 17、Tomcat 9.0.125、MySQL 8.4.11 和 TLS。测试实例只监听本机，数据库端口 13423，HTTP 端口 18122。

## 本次增加的证据

[CounterFlowHttpIT](../../../src/test/java/com/example/library/service/CounterFlowHttpIT.java) 使用三个独立 HTTP 会话。通过实际页面取 CSRF 令牌并提交表单，读取页面、数据库和通知事件验证结果。以下数字均为单笔样书的变化。

| 阶段 | 可借 | 待取 | 在借 | 读者占用 | 报表累计增量 | 观察结果 |
|---|---:|---:|---:|---:|---:|---|
| 单册申请 | 0 | 1 | 0 | 1 | 0 | 有效期 172800 秒。本人待领取，另一读者暂无可借。重复提交未多占名额 |
| 跨日领取 | 0 | 0 | 1 | 1 | 1 | 把待取创建时间设为前一天，仍保留 48 小时窗口。借出时间在领取请求期间，应还日比领取日晚 14 天。重复领取未增加统计 |
| 下架后缺码、他人有效码归还 | 0 | 0 | 1 | 1 | 1 | 两次拒绝，未发归还通知，连续按时归还次数未增加 |
| 本人有效码归还、重复提交 | 1 | 0 | 0 | 0 | 1 | 归还量、结算标志、连续按时归还次数和通知均只记一次 |
| 独立预约自然到期扫描 | 1 | 0 | 0 | 0 | 0 | 将样本的 48 小时窗口平移到距截止 5 秒。期间仅用 JDBC 观察，截止后 15 秒生成超时通知并回补库存。旧页面再领或取消不重复释放 |
| 另一笔预约在截止时并发处理 | 1 | 0 | 0 | 0 | 0 | 将截止时间设为数据库当前时间，用同步屏障同时发起领取、取消和我的借阅页补查。只生成一次超时通知 |

定时任务每轮结束后等待 60 秒。15 秒是本次观察值，实际延迟取决于扫描时机。没有修改系统时钟，也没有真实等待 48 小时。并发用例验证了本轮交错下的结果，无法穷举所有调度顺序。

## 复验

在专用的本机九表 `library_demo_db` 导入 01、02 并配置应用授权。Tomcat 和 Maven 进程的三个 LIBRARY_DB 环境变量指向同一测试库，连接时区设置为北京时间。设置环境变量 `LIBRARY_TEST_ADMIN_PASSWORD` 为该库演示管理员的密码。运行时不要同时办理其他借阅，以免影响全库报表增量。

```powershell
.\mvnw.cmd -o -B -ntp "-Dtest=CounterFlowHttpIT" "-Dcounter.base=http://127.0.0.1:18122/library" test
```

每项新建两位临时读者与一本单册样书，结束时清理本批记录。独立库执行前后均为 3 个账号、15 种书、1 条借阅、0 条待取、0 条消息。最终逐书核对总册数与可借、待取、未还之和，差异 0。自动编号可能前进。

## Maven 脱敏输出

先执行跨日取还和无人访问时定时释放两项，再定向执行新增的 `CounterFlowHttpIT#expiredHoldCannotBeCollectedDuringConcurrentRelease`。共 3 项通过，无失败、错误或跳过。

```text
PASS hold: stock 1->0, used 0->1, TTL 172800s, loans +0, duplicate rejected
PASS collect: next calendar day, due=pickup+14d, stock 0, used 1, loans +1
PASS return: missing/foreign code rejected, off-shelf stock 0->1, used 0, settled once
PASS scheduled expiry: delay=15s, stock 0->1, used 0, loans +0, one notice
[INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Finished at: 2026-12-20T06:33:53+08:00
PASS expiry race: collect/cancel/refresh, one release, no loan, one expiry notice
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Finished at: 2026-12-20T06:34:45+08:00
```
