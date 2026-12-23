<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>图书检索 · 图书借阅管理系统</title>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
    <link rel="stylesheet" href="<c:url value='/assets/css/loans.css'/>">
    <link rel="stylesheet" href="<c:url value='/assets/css/books.css'/>">
</head>
<body>
<jsp:include page="../common/header.jsp"/>
<main class="panel wide">
    <div class="page-head">
        <h1>图书检索</h1>
        <a class="button-link" href="<c:url value='/loans'/>">我的借阅</a>
    </div>
    <p class="hint">按书名或作者搜索，可用中文；% 和 _ 按字面匹配。列表只展示在架图书。</p>
    <form class="search-form" method="get" action="<c:url value='/books'/>">
        <input type="search" name="q" maxlength="100" value="<c:out value='${requestScope.keyword}'/>"
               placeholder="输入书名或作者">
        <button class="button-link" type="submit">搜索</button>
        <c:if test="${not empty requestScope.keyword}">
            <a class="plain-link" href="<c:url value='/books'/>">清空条件</a>
        </c:if>
    </form>
    <c:choose>
        <c:when test="${empty requestScope.books}">
            <p class="empty">没有符合条件的在架图书。</p>
        </c:when>
        <c:otherwise>
            <div class="table-wrap">
                <table class="data-table">
                    <thead>
                    <tr>
                        <th>书名</th>
                        <th>作者</th>
                        <th>可借册数</th>
                        <th>总册数</th>
                        <th>操作</th>
                    </tr>
                    </thead>
                    <tbody>
                    <c:forEach var="book" items="${requestScope.books}">
                        <tr>
                            <td><c:out value="${book.title}"/></td>
                            <td><c:out value="${book.author}"/></td>
                            <td><c:out value="${book.availableCopies}"/></td>
                            <td><c:out value="${book.totalCopies}"/></td>
                            <td>
                                <c:choose>
                                    <c:when test="${book.availableCopies gt 0}">
                                        <form class="inline-form" action="<c:url value='/loans/borrow'/>" method="post">
                                            <input type="hidden" name="csrfToken"
                                                   value="<c:out value='${sessionScope.csrfToken}'/>">
                                            <input type="hidden" name="bookId" value="${book.id}">
                                            <button class="link-button" type="submit">借阅</button>
                                        </form>
                                    </c:when>
                                    <c:otherwise>
                                        <span class="status status-returned">暂无可借</span>
                                    </c:otherwise>
                                </c:choose>
                            </td>
                        </tr>
                    </c:forEach>
                    </tbody>
                </table>
            </div>
            <jsp:include page="../common/book-pagination.jsp"/>
        </c:otherwise>
    </c:choose>
</main>
</body>
</html>
