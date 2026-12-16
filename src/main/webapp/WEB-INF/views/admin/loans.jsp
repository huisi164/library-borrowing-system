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
    <p class="hint">未归还记录可编辑应还日期或办理归还；已归还记录可归档删除。归还与删除都在事务内完成，库存只在归还时恢复一册。</p>
    <form class="search-form" method="get" action="<c:url value='/admin/loans'/>">
        <input type="search" name="q" maxlength="100" value="<c:out value='${requestScope.keyword}'/>"
               placeholder="按读者名或书名筛选">
        <select name="status" aria-label="按状态筛选">
            <option value="all" ${requestScope.statusFilter eq 'all' ? 'selected' : ''}>全部状态</option>
            <option value="active" ${requestScope.statusFilter eq 'active' ? 'selected' : ''}>借阅中</option>
            <option value="overdue" ${requestScope.statusFilter eq 'overdue' ? 'selected' : ''}>已逾期</option>
            <option value="returned" ${requestScope.statusFilter eq 'returned' ? 'selected' : ''}>已归还</option>
        </select>
        <button class="button-link" type="submit">筛选</button>
        <c:if test="${not empty requestScope.keyword or requestScope.statusFilter ne 'all'}">
            <a class="plain-link" href="<c:url value='/admin/loans'/>">清空条件</a>
        </c:if>
    </form>
    <c:choose>
        <c:when test="${empty requestScope.borrowRecords}">
            <p class="empty">
                <c:choose>
                    <c:when test="${not empty requestScope.keyword or requestScope.statusFilter ne 'all'}">
                        没有符合条件的借阅记录，可调整关键词或状态后重试。
                    </c:when>
                    <c:otherwise>暂无借阅记录。</c:otherwise>
                </c:choose>
            </p>
        </c:when>
        <c:otherwise>
            <div class="table-wrap">
                <table class="data-table">
                    <thead>
                    <tr>
                        <th>记录号</th>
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
                            <td>#<c:out value="${record.id}"/></td>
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
                                <div class="table-actions">
                                    <c:choose>
                                        <c:when test="${record.returnable}">
                                            <a class="plain-link"
                                               href="<c:url value='/admin/loans/edit'/>?recordId=${record.id}">编辑应还日</a>
                                            <form class="inline-form" action="<c:url value='/admin/loans/return'/>" method="post">
                                                <input type="hidden" name="csrfToken"
                                                       value="<c:out value='${sessionScope.csrfToken}'/>">
                                                <input type="hidden" name="recordId" value="${record.id}">
                                                <button class="link-button" type="submit">归还</button>
                                            </form>
                                        </c:when>
                                        <c:otherwise>
                                            <form class="inline-form" action="<c:url value='/admin/loans/delete'/>" method="post"
                                                  onsubmit="return confirm('确认删除已归还的借阅记录 #<c:out value='${record.id}'/> 吗？原记录会先归档留存，删除后不再显示在业务列表中，库存不变。');">
                                                <input type="hidden" name="csrfToken"
                                                       value="<c:out value='${sessionScope.csrfToken}'/>">
                                                <input type="hidden" name="recordId" value="${record.id}">
                                                <input type="hidden" name="q" value="<c:out value='${requestScope.keyword}'/>">
                                                <input type="hidden" name="status" value="<c:out value='${requestScope.statusFilter}'/>">
                                                <input type="hidden" name="page" value="<c:out value='${requestScope.pageNumber}'/>">
                                                <button class="link-button danger" type="submit">删除</button>
                                            </form>
                                        </c:otherwise>
                                    </c:choose>
                                </div>
                            </td>
                        </tr>
                    </c:forEach>
                    </tbody>
                </table>
            </div>
            <jsp:include page="../common/loan-pagination.jsp"/>
        </c:otherwise>
    </c:choose>
</main>
</body>
</html>
