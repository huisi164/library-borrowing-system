<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
    <meta name="theme-color" content="#FAF9F5">
    <title>分类管理 · 图书借阅管理系统</title>
    <link rel="preload" href="<c:url value='/assets/fonts/library-serif.woff2'/>" as="font" type="font/woff2" crossorigin>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
    <link rel="stylesheet" href="<c:url value='/assets/css/course.css'/>">
    <script defer src="<c:url value='/assets/interface.js'/>"></script>
</head>
<body class="library">
<jsp:include page="/WEB-INF/views/common/header.jsp">
    <jsp:param name="section" value="books"/>
</jsp:include>
<main class="catalog management">
    <div class="page-head">
        <h1>分类管理</h1>
        <a class="sub-link" href="<c:url value='/admin/books'/>">返回图书管理</a>
    </div>
    <p class="voice">分类改名后，相关图书会同步显示新名称。只有没有图书的分类可以删除。</p>
    <form class="manage-form" method="post" action="<c:url value='/admin/categories'/>">
        <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>">
        <label>分类名称<input name="name" maxlength="40" required></label>
        <button class="manage-save" name="action" value="create">新增分类</button>
    </form>
    <div class="list-heading">已有分类</div>
    <c:if test="${empty rows}"><p class="empty">暂无分类，请先添加分类。</p></c:if>
    <c:forEach items="${rows}" var="item">
        <section class="manage-row">
            <div>
                <strong><c:out value="${item.name}"/></strong>
                <a class="plain-link" href="<c:url value='/admin/books'/>?categoryId=${item.id}">查看图书</a>
            </div>
            <details>
                <summary>编辑分类</summary>
                <form class="manage-form" method="post" action="<c:url value='/admin/categories'/>">
                    <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>">
                    <input type="hidden" name="page" value="${pageNumber}">
                    <input type="hidden" name="id" value="${item.id}">
                    <label>分类名称<input name="name" maxlength="40" value="<c:out value='${item.name}'/>" required></label>
                    <button class="manage-save" name="action" value="update">保存</button>
                    <button class="link-button danger" name="action" value="delete" formnovalidate
                            onclick="return confirm('确认删除这项分类？')">删除</button>
                </form>
            </details>
        </section>
    </c:forEach>
    <nav class="book-pagination" aria-label="分类分页">
        <c:if test="${pageNumber gt 1}"><a rel="prev" href="?page=${pageNumber - 1}">上一页</a></c:if>
        <span>第 ${pageNumber} / ${totalPages} 页</span>
        <c:if test="${pageNumber lt totalPages}"><a rel="next" href="?page=${pageNumber + 1}">下一页</a></c:if>
    </nav>
</main>
</body>
</html>
