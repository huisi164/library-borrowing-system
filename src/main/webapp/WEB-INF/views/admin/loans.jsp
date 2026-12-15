<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>借阅管理 · 图书借阅管理系统</title>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
    <link rel="stylesheet" href="<c:url value='/assets/css/loans.css'/>">
</head>
<body>
<jsp:include page="../common/header.jsp"/>
<main class="panel wide">
    <div class="page-head">
        <h1>借阅管理</h1>
        <a class="button-link" href="<c:url value='/admin/books'/>">图书管理</a>
    </div>
    <p class="hint">柜台归还：核对读者与图书后点击归还，系统会在同一事务内标记归还并恢复库存。</p>
    <c:choose>
        <c:when test="${empty requestScope.borrowRecords}">
            <p class="empty">暂无借阅记录。</p>
        </c:when>
        <c:otherwise>
            <div class="table-wrap">
                <table class="data-table">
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
