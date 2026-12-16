<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>读者管理 · 图书借阅管理系统</title>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
    <link rel="stylesheet" href="<c:url value='/assets/css/readers.css'/>">
</head>
<body>
<jsp:include page="../common/header.jsp"/>
<main class="reader-list">
    <div class="reader-heading">
        <h1>读者管理</h1>
        <a class="reader-add" href="<c:url value='/admin/users/new'/>">＋ 新增读者</a>
    </div>
    <form method="get" action="<c:url value='/admin/users'/>" class="reader-search">
        <input name="q" aria-label="按用户名搜索" placeholder="输入用户名" value="<c:out value='${keyword}'/>">
        <button type="submit">搜索</button>
        <a href="<c:url value='/admin/users'/>">清空条件</a>
    </form>
    <p class="reader-count">共 ${total} 位读者 · 第 ${number} / ${pages} 页</p>
    <c:choose>
        <c:when test="${empty readers}"><p class="reader-empty">没有找到读者，请更换搜索词或新增读者。</p></c:when>
        <c:otherwise>
            <table>
                <thead><tr><th>编号</th><th>用户名</th><th>操作</th></tr></thead>
                <tbody>
                <c:forEach items="${readers}" var="reader">
                    <tr data-reader-id="${reader.id}">
                        <td>${reader.id}</td>
                        <td class="reader-name"><c:out value="${reader.username}"/></td>
                        <td>
                            <a href="<c:url value='/admin/users/edit'/>?userId=${reader.id}">编辑</a>
                            <form action="<c:url value='/admin/users/delete'/>" method="post"
                                  onsubmit="return confirm('确认删除读者 #' + this.elements.userId.value + '？此操作不可撤销。')">
                                <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>">
                                <input type="hidden" name="userId" value="${reader.id}">
                                <input type="hidden" name="q" value="<c:out value='${keyword}'/>">
                                <input type="hidden" name="page" value="${number}">
                                <button type="submit">删除</button>
                            </form>
                        </td>
                    </tr>
                </c:forEach>
                </tbody>
            </table>
            <nav aria-label="读者列表翻页">
                <c:if test="${number gt 1}">
                    <c:url var="prev" value="/admin/users"><c:param name="q" value="${keyword}"/><c:param name="page" value="${number-1}"/></c:url>
                    <a rel="prev" href="<c:out value='${prev}'/>">上一页</a>
                </c:if>
                <c:if test="${number lt pages}">
                    <c:url var="next" value="/admin/users"><c:param name="q" value="${keyword}"/><c:param name="page" value="${number+1}"/></c:url>
                    <a rel="next" href="<c:out value='${next}'/>">下一页</a>
                </c:if>
            </nav>
        </c:otherwise>
    </c:choose>
</main>
</body>
</html>
