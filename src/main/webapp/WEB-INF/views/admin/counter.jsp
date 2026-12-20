<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
    <meta name="theme-color" content="#FAF9F5">
    <title>取还书柜台 · 图书借阅管理系统</title>
    <link rel="preload" href="<c:url value='/assets/fonts/library-serif.woff2'/>" as="font" type="font/woff2" crossorigin>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
    <link rel="stylesheet" href="<c:url value='/assets/css/course.css'/>">
    <script defer src="<c:url value='/assets/interface.js'/>"></script>
</head>
<body class="library">
<jsp:include page="/WEB-INF/views/common/header.jsp">
    <jsp:param name="section" value="loans"/>
</jsp:include>
<main class="desk">
    <div class="page-head">
        <h1>取还书柜台</h1>
        <a class="plain-link" href="<c:url value='/admin/loans'/>">借阅管理</a>
    </div>
    <section class="desk-box">
        <form class="desk-form" method="post" autocomplete="off" action="<c:url value='/admin/counter'/>">
            <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
            <label for="lookup-code">读者借阅码</label>
            <input id="lookup-code" name="code" required minlength="10" maxlength="10" pattern="[A-Za-z0-9]{10}"
                   placeholder="10 位，区分大小写" spellcheck="false" autocapitalize="off">
            <button type="submit" name="action" value="lookup">查询读者</button>
        </form>
        <small>请读者出示“我的借阅”中的借阅码，核对读者和书名后逐本办理。</small>
    </section>
    <c:if test="${not empty desk}">
        <div class="desk-line">
            <h2><c:out value="${desk.username}"/></h2>
            <a class="plain-link" href="<c:url value='/admin/counter'/>">清空查询</a>
        </div>
        <section class="desk-box">
            <h2>待领取</h2>
            <c:if test="${empty desk.holds}"><p>没有待领取的图书。</p></c:if>
            <c:forEach var="hold" items="${desk.holds}">
                <div class="desk-line">
                    <div><strong><c:out value="${hold.title}"/></strong><small>领取截止 ${hold.deadline}</small></div>
                    <form class="desk-form" method="post" action="<c:url value='/admin/counter'/>">
                        <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
                        <input type="hidden" name="code" value="<c:out value='${verifiedCode}'/>">
                        <input type="hidden" name="holdId" value="${hold.id}">
                        <button type="submit" name="action" value="collect">确认领取</button>
                    </form>
                </div>
            </c:forEach>
        </section>
        <section class="desk-box">
            <h2>在借</h2>
            <c:if test="${empty desk.loans}"><p>没有未归还的图书。</p></c:if>
            <c:forEach var="loan" items="${desk.loans}">
                <div class="desk-line">
                    <div>
                        <strong><c:out value="${loan.title}"/></strong>
                        <small>借出 ${loan.started} · 应还 ${loan.due_date} · 已续 ${loan.renewals} 次</small>
                        <c:choose>
                            <c:when test="${loan.remaining lt 0}">已逾期 ${-loan.remaining} 天</c:when>
                            <c:when test="${loan.remaining eq 0}">今天到期</c:when>
                            <c:otherwise>距到期 ${loan.remaining} 天</c:otherwise>
                        </c:choose>
                    </div>
                    <form class="desk-form" method="post" action="<c:url value='/admin/loans/return'/>">
                        <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
                        <input type="hidden" name="code" value="<c:out value='${verifiedCode}'/>">
                        <input type="hidden" name="recordId" value="${loan.id}">
                        <button type="submit">确认归还</button>
                    </form>
                </div>
            </c:forEach>
        </section>
    </c:if>
</main>
</body>
</html>
