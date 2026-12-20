<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
    <meta name="theme-color" content="#FAF9F5">
    <title>我的借阅 · 图书借阅管理系统</title>
    <link rel="preload" href="<c:url value='/assets/fonts/library-serif.woff2'/>" as="font" type="font/woff2" crossorigin>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
    <link rel="stylesheet" href="<c:url value='/assets/css/course.css'/>">
    <script defer src="<c:url value='/assets/interface.js'/>"></script>
</head>
<body class="library">
<jsp:include page="/WEB-INF/views/common/header.jsp">
    <jsp:param name="section" value="loans"/>
</jsp:include>
<main class="loans reader">
    <div class="page-head">
        <h1>我的借阅</h1>
        <a class="add" href="<c:url value='/books'/>" aria-label="去借书"><svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#books"/></svg><span>去借书</span></a>
    </div>
    <p class="voice"><span aria-hidden="true" class="ribbon"></span>还书请前往线下实际借阅点柜台处归还书籍并出示借阅码。</p>
    <jsp:include page="../common/reader-account.jsp"/>
    <c:if test="${not empty holds}">
        <section class="desk-box">
            <h2>待领取</h2>
            <small>请在 48 小时内凭借阅码到柜台取书，领取日起借 14 天。</small>
            <c:forEach var="hold" items="${holds}">
                <div class="desk-line">
                    <div><strong><c:out value="${hold.title}"/></strong><small>领取截止 ${hold.deadline}</small></div>
                    <form class="desk-form" method="post" action="<c:url value='/loans/cancel'/>">
                        <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
                        <input type="hidden" name="holdId" value="${hold.id}">
                        <button type="submit" class="quiet">取消申请</button>
                    </form>
                </div>
            </c:forEach>
        </section>
    </c:if>
    <c:if test="${overdueCount gt 0}">
        <aside class="due-alert" role="status">
            <span>逾期提醒 · ${overdueCount} 本书已逾期，请尽快到柜台归还。</span>
            <a class="plain-link" href="<c:url value='/loans'/>?status=overdue">查看逾期图书</a>
        </aside>
    </c:if>
    <form class="search-form" method="get" action="<c:url value='/loans'/>">
        <input type="search" name="q" aria-label="搜索借阅记录" maxlength="100" value="<c:out value='${requestScope.keyword}'/>"
               placeholder="按书名筛选">
        <select name="status" aria-label="按状态筛选">
            <option value="all" ${requestScope.statusFilter eq 'all' ? 'selected' : ''}>全部状态</option>
            <option value="active" ${requestScope.statusFilter eq 'active' ? 'selected' : ''}>借阅中</option>
            <option value="overdue" ${requestScope.statusFilter eq 'overdue' ? 'selected' : ''}>已逾期</option>
            <option value="returned" ${requestScope.statusFilter eq 'returned' ? 'selected' : ''}>已归还</option>
        </select>
        <button class="button-link" type="submit">筛选</button>
        <c:if test="${not empty requestScope.keyword or requestScope.statusFilter ne 'all'}">
            <a class="plain-link" href="<c:url value='/loans'/>">清空条件</a>
        </c:if>
    </form>
    <div class="list-heading"><span>共 <b>${totalCount}</b> 条</span></div>
    <c:choose>
        <c:when test="${empty requestScope.borrowRecords}">
            <p class="empty">
                <c:choose>
                    <c:when test="${not empty requestScope.keyword or requestScope.statusFilter ne 'all'}">
                        没有符合条件的借阅记录，可调整关键词或状态后重试。
                    </c:when>
                    <c:otherwise>还没有借阅记录，去图书列表挑一本吧。</c:otherwise>
                </c:choose>
            </p>
        </c:when>
        <c:otherwise>
            <div class="table-wrap">
                <table class="data-table loans-table">
                    <thead>
                    <tr>
                        <th>书名</th>
                        <th>作者</th>
                        <th>借出时间</th>
                        <th>应还日期</th>
                        <th>归还时间</th>
                        <th>状态</th>
                    </tr>
                    </thead>
                    <tbody>
                    <c:forEach var="record" items="${requestScope.borrowRecords}">
                        <tr>
                            <td><c:out value="${record.bookTitle}"/><c:if test="${not empty record.reminder}">
                                    <small class="reader-message">馆员留言 · <c:out value="${record.reminder}"/></small>
                                </c:if></td>
                            <td><c:out value="${record.bookAuthor}"/></td>
                            <td><c:out value="${record.borrowedAtText}"/></td>
                            <td>
                                <c:out value="${record.dueDateText}"/>
                                <c:set var="loan" value="${currentLoans[record.id]}"/>
                                <c:if test="${not empty loan}">
                                    <c:set var="left" value="${account.renewLimit - loan.renewals}"/>
                                    <small class="book-details">已续 ${loan.renewals} 次 · 可续 ${loan.remaining lt 0 or left lt 0 ? 0 : left} 次</small>
                                    <c:if test="${loan.remaining ge 0 and left gt 0}">
                                        <form method="post" class="renew-form" action="<c:url value='/loans/renew'/>">
                                            <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
                                            <input type="hidden" name="recordId" value="${record.id}">
                                            <input type="hidden" name="used" value="${loan.renewals}">
                                            <select name="days" aria-label="续借天数">
                                                <c:forEach var="n" begin="1" end="7"><option value="${n}">${n} 天</option></c:forEach>
                                            </select>
                                            <button class="plain-link" type="submit">续借</button>
                                        </form>
                                    </c:if>
                                </c:if>
                            </td>
                            <td><c:out value="${empty record.returnedAtText ? '—' : record.returnedAtText}"/></td>
                            <td>
                                <span class="status status-${record.statusCode}"><c:out value="${record.statusText}"/></span>
                            </td>
                        </tr>
                    </c:forEach>
                    </tbody>
                </table>
            </div>
            <jsp:include page="../common/loan-pagination.jsp"/>
        </c:otherwise>
    </c:choose>
</main>
</body>
</html>
