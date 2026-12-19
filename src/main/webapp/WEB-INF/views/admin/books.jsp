<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
    <meta name="theme-color" content="#FAF9F5">
    <title>图书管理 · 图书借阅管理系统</title>
    <link rel="preload" href="<c:url value='/assets/fonts/library-serif.woff2'/>" as="font" type="font/woff2" crossorigin>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
    <link rel="stylesheet" href="<c:url value='/assets/css/course.css'/>">
    <link rel="stylesheet" href="<c:url value='/assets/css/book-cover.css'/>">
    <link rel="stylesheet" href="<c:url value='/assets/css/book-excel.css'/>">
    <script defer src="<c:url value='/assets/interface.js'/>"></script>
</head>
<body class="library">
<jsp:include page="/WEB-INF/views/common/header.jsp">
    <jsp:param name="section" value="books"/>
</jsp:include>
<main class="catalog admin">
    <c:url var="newUrl" value="/admin/books/new">
        <c:param name="q" value="${keyword}"/>
        <c:param name="shelf" value="${shelf}"/>
        <c:param name="categoryId" value="${categoryId}"/>
        <c:param name="shelf" value="${shelf}"/>
        <c:param name="page" value="${pageNumber}"/>
    </c:url>
    <c:url var="importUrl" value="/admin/books/import">
        <c:param name="q" value="${keyword}"/>
        <c:param name="shelf" value="${shelf}"/>
        <c:param name="categoryId" value="${categoryId}"/>
        <c:param name="shelf" value="${shelf}"/>
        <c:param name="page" value="${pageNumber}"/>
    </c:url>
    <div class="page-head">
        <h1>图书管理</h1>
        <div class="catalog-actions">
        <a class="plain-link" href="<c:url value='/admin/categories'/>">分类管理</a>
        <a href="<c:out value='${newUrl}'/>" class="add" title="新增图书" aria-label="新增图书"><svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#plus"/></svg><span>新增图书</span></a>
        </div>
    </div>
    <p class="voice"><span aria-hidden="true" class="ribbon"></span>下架后，读者仍可到柜台归还已借的书。</p>
    <form class="search-form" method="get" action="<c:url value='/admin/books'/>">
        <svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#search"/></svg>
        <input type="search" name="q" maxlength="100" aria-label="书名、作者、ISBN 或出版社" value="<c:out value='${keyword}'/>" placeholder="书名、作者、ISBN 或出版社">
        <select class="category-choice" name="categoryId" aria-label="图书分类">
            <option value="">全部分类</option>
            <c:forEach var="item" items="${categories}">
                <option value="${item.id}" ${categoryId eq item.id.toString() ? 'selected' : ''}><c:out value="${item.name}"/></option>
            </c:forEach>
        </select>
        <select class="category-choice" name="shelf" aria-label="上架状态">
            <option value="">全部状态</option>
            <option value="on" ${shelf eq 'on' ? 'selected' : ''}>在架</option>
            <option value="off" ${shelf eq 'off' ? 'selected' : ''}>已下架</option>
        </select>
        <c:if test="${not empty keyword or not empty categoryId or not empty shelf}">
            <a class="icon-button" href="<c:url value='/admin/books'/>" title="清空条件" aria-label="清空条件"><svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#close"/></svg></a>
        </c:if>
        <button class="go muted" aria-label="搜索" title="搜索" type="submit"><svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#arr"/></svg></button>
    </form>
    <c:url var="exportUrl" value="/admin/books/export">
        <c:param name="q" value="${keyword}"/>
        <c:param name="shelf" value="${shelf}"/>
        <c:param name="categoryId" value="${categoryId}"/>
    </c:url>
    <div class="list-heading excel-bar">
        <span>${empty keyword and empty categoryId and empty shelf ? '全部图书' : '搜索结果'} · 共 <b>${bookCount}</b> 种</span>
        <div class="excel-tools">
            <a href="<c:out value='${importUrl}'/>">
                <svg class="icon" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 16V3m-5 5 5-5 5 5M4 15v4a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-4"/></svg>批量导入
            </a>
            <a class="excel-export" href="<c:out value='${exportUrl}'/>" title="导出当前条件下所有页的图书">
                <svg class="icon" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3v13m-5-5 5 5 5-5M4 15v4a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-4"/></svg>${empty keyword and empty categoryId and empty shelf ? '导出 Excel' : '导出筛选结果'}
            </a>
        </div>
    </div>
    <c:choose>
        <c:when test="${empty requestScope.books}">
            <p class="empty">没有符合条件的图书。</p>
        </c:when>
        <c:otherwise>
            <div class="table-wrap">
                <table class="data-table books-table">
                    <thead>
                    <tr>
                        <th>书名</th>
                        <th>作者 / 分类</th>
                        <th>总册数</th>
                        <th>可借册数</th>
                        <th>状态</th>
                        <th>操作</th>
                    </tr>
                    </thead>
                    <tbody>
                    <c:forEach var="book" items="${requestScope.books}">
                        <tr>
                            <td><c:if test="${book.coverPresent}"><a class="cover-link" href="<c:url value='/books/cover'/>?bookId=${book.id}" target="_blank" rel="noopener" aria-label="查看《<c:out value='${book.title}'/>》封面（新窗口）"><img width="42" height="60" loading="lazy" src="<c:url value='/books/cover'/>?bookId=${book.id}" alt=""></a></c:if><c:out value="${book.title}"/><%@ include file="../common/book-details.jspf" %></td>
                            <td><c:out value="${book.author}"/><c:if test="${not empty book.categoryName}"><small class="category-tag"><c:out value="${book.categoryName}"/></small></c:if></td>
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
                                    <c:url var="editUrl" value="/admin/books/edit">
                                        <c:param name="bookId" value="${book.id}"/>
                                        <c:param name="q" value="${keyword}"/>
                                        <c:param name="categoryId" value="${categoryId}"/>
                                        <c:param name="shelf" value="${shelf}"/>
                                        <c:param name="page" value="${pageNumber}"/>
                                    </c:url>
                                    <a class="plain-link"
                                       href="<c:out value='${editUrl}'/>">编辑</a>
                                    <c:if test="${book.active}">
                                        <form class="inline-form" action="<c:url value='/admin/books/deactivate'/>"
                                              method="post">
                                            <input type="hidden" name="csrfToken"
                                                   value="<c:out value='${sessionScope.csrfToken}'/>">
                                            <input type="hidden" name="bookId" value="${book.id}">
                                        <%@ include file="book-filters.jspf" %>
                                            <button class="link-button danger" type="submit">下架</button>
                                        </form>
                                    </c:if>
                                    <form class="inline-form" method="post"
                                          action="<c:url value='/admin/books/delete'/>"
                                          onsubmit="return confirm('确认删除图书编号 ' + this.elements.bookId.value + '？删除后无法恢复。')">
                                        <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>">
                                        <input type="hidden" name="bookId" value="${book.id}">
                                        <%@ include file="book-filters.jspf" %>
                                        <button class="link-button danger" type="submit">删除</button>
                                    </form>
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
