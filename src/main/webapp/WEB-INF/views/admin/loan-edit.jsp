<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>编辑应还日期 · 图书借阅管理系统</title>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
    <link rel="stylesheet" href="<c:url value='/assets/css/loans.css'/>">
</head>
<body>
<jsp:include page="../common/header.jsp"/>
<main class="panel wide">
    <div class="page-head">
        <h1>编辑应还日期</h1>
        <a class="button-link" href="<c:url value='/admin/loans'/>">返回借阅管理</a>
    </div>
    <p class="hint">仅未归还（借阅中或已逾期）的记录可以修改应还日期；保存后借阅人、图书、借出时间、库存和归还状态均保持不变。</p>
    <c:if test="${not empty requestScope.errorMessage}">
        <p class="form-error" role="alert"><c:out value="${requestScope.errorMessage}"/></p>
    </c:if>
    <form class="form-grid" method="post" action="<c:url value='/admin/loans/update'/>">
        <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>">
        <input type="hidden" name="recordId" value="${record.id}">
        <p class="static-value">记录号：#<c:out value="${record.id}"/></p>
        <p class="static-value">读者：<c:out value="${record.username}"/></p>
        <p class="static-value">图书：<c:out value="${record.bookTitle}"/>（作者：<c:out value="${record.bookAuthor}"/>）</p>
        <p class="static-value">借出时间：<c:out value="${record.borrowedAtText}"/></p>
        <p class="static-value">当前状态：<c:out value="${record.statusText}"/></p>
        <label>应还日期
            <input type="date" name="dueDate" required
                   min="<c:out value='${record.borrowedDateText}'/>"
                   value="<c:out value='${requestScope.dueDateValue}'/>">
        </label>
        <p class="hint">格式为 yyyy-MM-dd，不能为空且不能早于借出日期（<c:out value="${record.borrowedDateText}"/>）。应还日当天仍属借阅中，次日才算逾期。</p>
        <div class="form-actions">
            <button class="button-link" type="submit">保存</button>
            <a class="plain-link" href="<c:url value='/admin/loans'/>">取消</a>
        </div>
    </form>
</main>
</body>
</html>
