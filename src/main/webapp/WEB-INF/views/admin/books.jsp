<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>图书管理 · 图书借阅管理系统</title>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
    <link rel="stylesheet" href="<c:url value='/assets/css/loans.css'/>">
    <link rel="stylesheet" href="<c:url value='/assets/css/books.css'/>">
</head>
<body>
<jsp:include page="../common/header.jsp"/>
<main class="panel wide">
    <div class="page-head">
        <h1>图书管理</h1>
        <div class="table-actions">
            <a class="button-link" href="<c:url value='/admin/books/new'/>">新增图书</a>
            <a class="button-link" href="<c:url value='/admin/loans'/>">借阅管理</a>
        </div>
    </div>
    <p class="hint">下架图书不会出现在读者列表里，但已有的借阅记录仍可正常归还。</p>
    <form class="search-form" method="get" action="<c:url value='/admin/books'/>">
        <input type="search" name="q" maxlength="100" value="<c:out value='${requestScope.keyword}'/>"
               placeholder="按书名或作者筛选">
        <button class="button-link" type="submit">筛选</button>
        <c:if test="${not empty requestScope.keyword}">
            <a class="plain-link" href="<c:url value='/admin/books'/>">清空条件</a>
        </c:if>
    </form>
    <c:choose>
        <c:when test="${empty requestScope.books}">
            <p class="empty">没有符合条件的图书。</p>
        </c:when>
        <c:otherwise>
            <div class="table-wrap">
                <table class="data-table">
                    <thead>
                    <tr>
                        <th>书名</th>
                        <th>作者</th>
                        <th>总册数</th>
                        <th>可借册数</th>
                        <th>状态</th>
                        <th>操作</th>
                    </tr>
                    </thead>
                    <tbody>
                    <c:forEach var="book" items="${requestScope.books}">
                        <tr>
                            <td><c:out value="${book.title}"/></td>
                            <td><c:out value="${book.author}"/></td>
                            <td><c:out value="${book.totalCopies}"/></td>
                            <td><c:out value="${book.availableCopies}"/></td>
                            <td>
                                <c:choose>
                                    <c:when test="${book.active}">
                                        <span class="status status-active">在架</span>
                                    </c:when>
                                    <c:otherwise>
                                        <span class="status status-returned">已下架</span>
                                    </c:otherwise>
                                </c:choose>
                            </td>
                            <td>
                                <div class="table-actions">
                                    <a class="plain-link"
                                       href="<c:url value='/admin/books/edit'/>?bookId=${book.id}">编辑</a>
                                    <c:if test="${book.active}">
                                        <form class="inline-form" action="<c:url value='/admin/books/deactivate'/>"
                                              method="post">
                                            <input type="hidden" name="csrfToken"
                                                   value="<c:out value='${sessionScope.csrfToken}'/>">
                                            <input type="hidden" name="bookId" value="${book.id}">
                                            <button class="link-button danger" type="submit">下架</button>
                                        </form>
                                    </c:if>
                                </div>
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
