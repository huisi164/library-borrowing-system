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
    <title>我的借阅 · 图书借阅管理系统</title>
    <link rel="preload" href="<c:url value='/assets/fonts/library-serif.woff2'/>" as="font" type="font/woff2" crossorigin>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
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
    <p class="voice"><span aria-hidden="true" class="ribbon"></span>每本书可借 14 天，逾期后仍可到柜台归还。</p>
    <div class="list-heading"><span>全部记录 · ${fn:length(requestScope.borrowRecords)} 条</span><span>在借 <b>${activeCount}</b> 册</span></div>
    <c:choose>
        <c:when test="${empty requestScope.borrowRecords}">
            <p class="empty">还没有借阅记录，去图书列表挑一本吧。</p>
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
                            <td><c:out value="${record.bookTitle}"/></td>
                            <td><c:out value="${record.bookAuthor}"/></td>
                            <td><c:out value="${record.borrowedAtText}"/></td>
                            <td><c:out value="${record.dueDateText}"/></td>
                            <td><c:out value="${empty record.returnedAtText ? '—' : record.returnedAtText}"/></td>
                            <td>
                                <span class="status status-${record.statusCode}"><c:out value="${record.statusText}"/></span>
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
