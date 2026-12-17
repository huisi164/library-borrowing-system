<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>我的借阅 · 图书借阅管理系统</title>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
    <link rel="stylesheet" href="<c:url value='/assets/css/loans.css'/>">
</head>
<body>
<jsp:include page="../common/header.jsp"/>
<main class="panel wide">
    <div class="page-head">
        <h1>我的借阅</h1>
        <a class="button-link" href="<c:url value='/books'/>">去借书</a>
    </div>
    <p class="hint">借期 14 天，晚于应还日才算逾期；逾期记录仍可到柜台办理归还。这里只显示当前账号本人的记录。</p>
    <form class="search-form" method="get" action="<c:url value='/loans'/>">
        <input type="search" name="q" maxlength="100" value="<c:out value='${requestScope.keyword}'/>"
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
                <table class="data-table">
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
            <jsp:include page="../common/loan-pagination.jsp"/>
        </c:otherwise>
    </c:choose>
</main>
</body>
</html>
