<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<c:url var="formAction" value="${bookForm.edit ? '/admin/books/update' : '/admin/books/create'}"/>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
    <meta name="theme-color" content="#FAF9F5">
    <title>图书信息 · 图书借阅管理系统</title>
    <link rel="preload" href="<c:url value='/assets/fonts/library-serif.woff2'/>" as="font" type="font/woff2" crossorigin>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
    <link rel="stylesheet" href="<c:url value='/assets/css/course.css'/>">
    <script defer src="<c:url value='/assets/interface.js'/>"></script>
</head>
<body class="library">
<jsp:include page="/WEB-INF/views/common/header.jsp">
    <jsp:param name="section" value="books"/>
</jsp:include>
<main class="editor">
    <a class="back" href="<c:url value='/admin/books'/>"><svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#back"/></svg>图书管理</a>
    <h1>${bookForm.edit ? '编辑图书' : '新增图书'}</h1>
    <p class="voice">${bookForm.edit ? '修改书名、作者或分类，库存会随借还自动更新。' : '录入馆藏信息，新增图书将直接上架。'}</p>
    <c:if test="${not empty requestScope.errorMessage}">
        <p class="form-error" role="alert"><c:out value="${requestScope.errorMessage}"/></p>
    </c:if>
    <form class="entry book-entry" method="post" action="${formAction}">
        <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>">
        <c:if test="${bookForm.edit}">
            <input type="hidden" name="bookId" value="<c:out value='${bookForm.bookId}'/>">
        </c:if>
        <label>书名
            <input type="text" name="title" maxlength="200" required
                   value="<c:out value='${bookForm.title}'/>">
        </label>
        <label>作者
            <input type="text" name="author" maxlength="100" required
                   value="<c:out value='${bookForm.author}'/>">
        </label>
        <label>图书分类
            <select class="category-choice" name="categoryId">
                <option value="">未分类</option>
                <c:forEach var="item" items="${categories}">
                    <option value="${item.id}" ${bookForm.categoryId eq item.id.toString() ? 'selected' : ''}><c:out value="${item.name}"/></option>
                </c:forEach>
            </select>
        </label>
        <c:choose>
            <c:when test="${bookForm.edit}">
                <p class="static-value">总册数为 <c:out value="${bookForm.totalCopies}"/> 册</p>
            </c:when>
            <c:otherwise>
                <label>总册数
                    <input type="number" name="totalCopies" min="1" max="10000" step="1" required
                           value="<c:out value='${bookForm.totalCopies}'/>">
                </label>
                <p class="hint">新增后初始可借册数等于总册数。</p>
            </c:otherwise>
        </c:choose>
        <div class="form-actions">
            <button class="primary" type="submit">保存</button>
            <a class="plain-link" href="<c:url value='/admin/books'/>">取消</a>
        </div>
    </form>
</main>
</body>
</html>
