<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
    <meta name="theme-color" content="#FAF9F5">
    <title>图书检索 · 图书借阅管理系统</title>
    <link rel="preload" href="<c:url value='/assets/fonts/library-serif.woff2'/>" as="font" type="font/woff2" crossorigin>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
    <link rel="stylesheet" href="<c:url value='/assets/css/course.css'/>">
    <link rel="stylesheet" href="<c:url value='/assets/css/book-cover.css'/>">
    <script defer src="<c:url value='/assets/interface.js'/>"></script>
</head>
<body class="library">
<jsp:include page="/WEB-INF/views/common/header.jsp">
    <jsp:param name="section" value="books"/>
</jsp:include>
<main class="catalog reader">
    <div class="page-head">
        <h1>图书检索</h1>
        <a class="sub-link" href="<c:url value='/loans'/>">我的借阅 <svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#arr"/></svg></a>
    </div>
    <p class="voice"><span aria-hidden="true" class="ribbon"></span>信誉 ${readerBooks.credit()} 分 · 已占用 ${readerBooks.used()} / ${readerBooks.cap()} 个名额
        <c:if test="${not readerBooks.hasCode()}"> · <a class="plain-link" href="<c:url value='/loans'/>">去申请借阅码</a></c:if></p>
    <c:if test="${overdueCount gt 0}">
        <aside class="due-alert" role="status">
            <span>逾期提醒 · ${overdueCount} 本书已逾期，请尽快到柜台归还。</span>
            <a class="plain-link" href="<c:url value='/loans'/>?status=overdue">查看逾期图书</a>
        </aside>
    </c:if>
    <form class="search-form" method="get" action="<c:url value='/books'/>">
        <svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#search"/></svg>
        <input type="search" name="q" maxlength="100" aria-label="书名、作者、ISBN 或出版社" value="<c:out value='${keyword}'/>" placeholder="书名、作者、ISBN 或出版社">
        <select class="category-choice" name="categoryId" aria-label="图书分类">
            <option value="">全部分类</option>
            <c:forEach var="item" items="${categories}">
                <option value="${item.id}" ${categoryId eq item.id.toString() ? 'selected' : ''}><c:out value="${item.name}"/></option>
            </c:forEach>
        </select>
        <c:if test="${not empty keyword or not empty categoryId}">
            <a class="icon-button" href="<c:url value='/books'/>" title="清空条件" aria-label="清空条件"><svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#close"/></svg></a>
        </c:if>
        <button class="go" aria-label="搜索" title="搜索" type="submit"><svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#arr"/></svg></button>
    </form>
    <div class="list-heading"><span>${empty keyword and empty categoryId ? '在架图书' : '搜索结果'}</span><span>共 <b>${bookCount}</b> 种</span></div>
    <c:choose>
        <c:when test="${empty requestScope.books}">
            <p class="empty">没有符合条件的在架图书。</p>
        </c:when>
        <c:otherwise>
            <div class="table-wrap">
                <table class="data-table books-table">
                    <thead>
                    <tr>
                        <th>书名</th>
                        <th>作者 / 分类</th>
                        <th>可借册数</th>
                        <th>总册数</th>
                        <th>操作</th>
                    </tr>
                    </thead>
                    <tbody>
                    <c:forEach var="book" items="${requestScope.books}">
                        <tr>
                            <td><c:if test="${book.coverPresent}"><a class="cover-link" href="<c:url value='/books/cover'/>?bookId=${book.id}" target="_blank" rel="noopener" aria-label="查看《<c:out value='${book.title}'/>》封面（新窗口）"><img width="42" height="60" loading="lazy" src="<c:url value='/books/cover'/>?bookId=${book.id}" alt=""></a></c:if><c:out value="${book.title}"/><%@ include file="../common/book-details.jspf" %></td>
                            <td><c:out value="${book.author}"/><c:if test="${not empty book.categoryName}"><small class="category-tag"><c:out value="${book.categoryName}"/></small></c:if></td>
                            <td><c:out value="${book.availableCopies}"/></td>
                            <td><c:out value="${book.totalCopies}"/></td>
                            <td>
                                <c:choose>
                                    <c:when test="${empty readerBooks.reasons()[book.id]}">
                                        <form class="inline-form" action="<c:url value='/loans/borrow'/>" method="post">
                                            <input type="hidden" name="csrfToken"
                                                   value="<c:out value='${sessionScope.csrfToken}'/>">
                                            <input type="hidden" name="bookId" value="${book.id}">
                                            <button class="link-button" type="submit">申请借阅</button>
                                        </form>
                                    </c:when>
                                    <c:otherwise>
                                        <span class="status status-returned"><c:out value="${readerBooks.reasons()[book.id]}"/></span>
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
