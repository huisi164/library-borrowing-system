<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ taglib prefix="fn" uri="http://java.sun.com/jsp/jstl/functions" %>
<c:set var="activeCount" value="${0}"/>
<c:forEach var="loan" items="${requestScope.borrowRecords}">
    <c:if test="${empty loan.returnedAtText}"><c:set var="activeCount" value="${activeCount+1}"/></c:if>
</c:forEach>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
    <meta name="theme-color" content="#FAF9F5">
    <title>借阅管理 · 图书借阅管理系统</title>
    <link rel="preload" href="<c:url value='/assets/fonts/library-serif.woff2'/>" as="font" type="font/woff2" crossorigin>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
    <script defer src="<c:url value='/assets/interface.js'/>"></script>
</head>
<body class="library">
<jsp:include page="/WEB-INF/views/common/header.jsp">
    <jsp:param name="section" value="loans"/>
</jsp:include>
<main class="loans admin">
    <div class="page-head">
        <h1>借阅管理</h1>
        <a href="<c:url value='/admin/books'/>" class="sub-link">图书管理 <svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#arr"/></svg></a>
    </div>
    <p class="voice"><span aria-hidden="true" class="ribbon"></span>办理归还前，请核对读者和书名。</p>
    <div class="list-heading"><span>全部记录 · ${fn:length(requestScope.borrowRecords)} 条</span><span>在借 <b>${activeCount}</b> 册</span></div>
    <c:choose>
        <c:when test="${empty requestScope.borrowRecords}">
            <p class="empty">暂无借阅记录。</p>
        </c:when>
        <c:otherwise>
            <div class="table-wrap">
                <table class="data-table loans-table">
                    <thead>
                    <tr>
                        <th>读者</th>
                        <th>书名</th>
                        <th>作者</th>
                        <th>借出时间</th>
                        <th>应还日期</th>
                        <th>归还时间</th>
                        <th>状态</th>
                        <th>操作</th>
                    </tr>
                    </thead>
                    <tbody>
                    <c:forEach var="record" items="${requestScope.borrowRecords}">
                        <tr>
                            <td><c:out value="${record.username}"/></td>
                            <td><c:out value="${record.bookTitle}"/></td>
                            <td><c:out value="${record.bookAuthor}"/></td>
                            <td><c:out value="${record.borrowedAtText}"/></td>
                            <td><c:out value="${record.dueDateText}"/></td>
                            <td><c:out value="${empty record.returnedAtText ? '—' : record.returnedAtText}"/></td>
                            <td>
                                <span class="status status-${record.statusCode}"><c:out value="${record.statusText}"/></span>
                            </td>
                            <td>
                                <c:choose>
                                    <c:when test="${record.returnable}">
                                        <form class="inline-form" action="<c:url value='/admin/loans/return'/>" method="post">
                                            <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>">
                                            <input type="hidden" name="recordId" value="${record.id}">
                                            <button class="link-button" type="submit">归还</button>
                                        </form>
                                    </c:when>
                                    <c:otherwise>—</c:otherwise>
                                </c:choose>
                            </td>
                        </tr>
                    </c:forEach>
                    </tbody>
                </table>
            </div>
        </c:otherwise>
    </c:choose>
</main>
</body>
</html>
