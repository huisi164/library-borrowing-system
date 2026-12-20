<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<c:url var="formAction" value="${bookForm.edit ? '/admin/books/update' : '/admin/books/create'}"/>
<%@ include file="book-return.jspf" %>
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
    <link rel="stylesheet" href="<c:url value='/assets/css/book-cover.css'/>">
    <script defer src="<c:url value='/assets/interface.js'/>"></script>
    <script defer src="<c:url value='/assets/book-cover.js'/>"></script>
</head>
<body class="library">
<jsp:include page="/WEB-INF/views/common/header.jsp">
    <jsp:param name="section" value="books"/>
</jsp:include>
<main class="editor">
    <a class="back" href="<c:out value='${returnUrl}'/>"><svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#back"/></svg>图书管理</a>
    <h1>${bookForm.edit ? '编辑图书' : '新增图书'}</h1>
    <p class="voice">${bookForm.edit ? '可修改书目信息、封面和在馆册数。' : '录入馆藏信息，新增图书将直接上架。'}</p>
    <c:if test="${not empty requestScope.errorMessage}">
        <p class="form-error" role="alert"><c:out value="${requestScope.errorMessage}"/></p>
    </c:if>
    <form class="entry book-entry" method="post" enctype="multipart/form-data" action="${formAction}">
        <%@ include file="book-filters.jspf" %>
        <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>">
        <c:if test="${bookForm.edit}">
            <input type="hidden" name="bookId" value="<c:out value='${bookForm.bookId}'/>">
        </c:if>
        <section class="cover-editor" aria-label="图书封面">
            <div class="cover-frame">
                <svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#mark"/></svg>
                <c:choose>
                    <c:when test="${hasCover}">
                        <img id="cover-preview" src="<c:url value='/books/cover'/>?bookId=${bookForm.bookId}" alt="当前封面">
                    </c:when>
                    <c:otherwise><img id="cover-preview" hidden alt="封面预览"></c:otherwise>
                </c:choose>
            </div>
            <div class="cover-controls">
                <strong>图书封面</strong> <span class="hint">选填</span>
                <p class="hint" id="cover-hint">JPG 或 PNG，最大 2 MB。建议使用竖版图片。</p>
                <div class="cover-actions">
                    <input type="file" id="cover" name="cover" accept="image/jpeg,image/png" aria-describedby="cover-hint cover-state">
                    <label for="cover">${hasCover ? '更换封面' : '选择图片'}</label>
                    <button type="button" class="plain-link" id="cover-cancel" hidden>取消选择</button>
                    <c:if test="${hasCover}">
                        <input type="checkbox" id="remove-cover" name="removeCover" value="1">
                        <label for="remove-cover">移除封面</label>
                    </c:if>
                </div>
                <p class="hint" id="cover-state" role="status"></p>
            </div>
        </section>
        <label>书名
            <input type="text" name="title" maxlength="200" required
                   value="<c:out value='${bookForm.title}'/>">
        </label>
        <label>作者
            <input type="text" name="author" maxlength="100" required
                   value="<c:out value='${bookForm.author}'/>">
        </label>
        <label>ISBN（选填）
            <input type="text" name="isbn" maxlength="32" placeholder="ISBN-10 或 ISBN-13"
                   value="<c:out value='${bookForm.isbn}'/>">
        </label>
        <label>出版社（选填）
            <input type="text" name="publisher" maxlength="120" value="<c:out value='${bookForm.publisher}'/>">
        </label>
        <label>出版日期（选填）
            <input type="date" name="publishedOn" min="1000-01-01" max="9999-12-31"
                   value="<c:out value='${bookForm.publishedOn}'/>">
        </label>
        <label>外借最低信誉分
            <select class="category-choice" name="minScore">
                <c:forEach var="score" begin="0" end="5">
                    <option value="${score}" ${(empty bookForm.minScore ? '1' : bookForm.minScore) eq score.toString() ? 'selected' : ''}>
                        ${score eq 0 ? '0 · 仅馆内阅览' : score}
                    </option>
                </c:forEach>
            </select>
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
                <input type="hidden" name="stockSnapshot" value="${stock.snapshot()}">
                <label>在馆册数（含待领取）
                    <input type="number" name="onsiteCopies" required step="1"
                           min="${stock.minimum()}" max="${stock.maximum()}" aria-describedby="stock-hint stock-summary"
                           data-borrowed="${stock.borrowed()}" data-held="${stock.held()}"
                           value="<c:out value='${bookForm.onsiteCopies}'/>">
                </label>
                <p class="hint" id="stock-hint">已借出 ${stock.borrowed()} 册，待领取 ${stock.held()} 册。请输入 ${stock.minimum()} 至 ${stock.maximum()} 册。</p>
                <p class="static-value" id="stock-summary" aria-live="polite">总册数为 ${stock.total()} 册，可借 ${stock.available()} 册。</p>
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
            <a class="plain-link" href="<c:out value='${returnUrl}'/>">取消</a>
        </div>
    </form>
</main>
</body>
</html>
