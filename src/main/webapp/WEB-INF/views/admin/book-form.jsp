<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<c:url var="formAction" value="${bookForm.edit ? '/admin/books/update' : '/admin/books/create'}"/>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>${bookForm.edit ? '编辑图书' : '新增图书'} · 图书借阅管理系统</title>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
    <link rel="stylesheet" href="<c:url value='/assets/css/loans.css'/>">
    <link rel="stylesheet" href="<c:url value='/assets/css/books.css'/>">
</head>
<body>
<jsp:include page="../common/header.jsp"/>
<main class="panel wide">
    <div class="page-head">
        <h1>${bookForm.edit ? '编辑图书' : '新增图书'}</h1>
        <a class="button-link" href="<c:url value='/admin/books'/>">返回列表</a>
    </div>
    <c:if test="${not empty requestScope.errorMessage}">
        <p class="form-error" role="alert"><c:out value="${requestScope.errorMessage}"/></p>
    </c:if>
    <form class="form-grid" method="post" action="${formAction}">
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
        <c:choose>
            <c:when test="${bookForm.edit}">
                <p class="static-value">总册数：<c:out value="${bookForm.totalCopies}"/> 册（库存只能通过借还变化）</p>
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
            <button class="button-link" type="submit">保存</button>
            <a class="plain-link" href="<c:url value='/admin/books'/>">放弃修改</a>
        </div>
    </form>
</main>
</body>
</html>
