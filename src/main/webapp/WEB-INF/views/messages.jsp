<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
    <title>消息 · 图书借阅管理系统</title>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
    <script defer src="<c:url value='/assets/interface.js'/>"></script>
</head>
<body class="library">
<jsp:include page="common/header.jsp"><jsp:param name="section" value="messages"/></jsp:include>
<main class="desk">
    <div class="page-head"><h1>${sent ? '已发送' : '收件箱'}</h1>
        <c:if test="${sessionScope.currentUser.role eq 'ADMIN'}">
            <a class="plain-link" href="<c:url value='/messages'/>?box=${sent ? 'inbox' : 'sent'}">${sent ? '收件箱' : '已发送'}</a>
            <a class="plain-link" href="<c:url value='/admin/users'/>">写消息</a>
        </c:if>
    </div>
    <p class="voice">共 ${total} 条消息 · ${sent ? '撤回会从收件人的列表中移除该消息。' : '只有你能看到自己的收件箱。'}</p>
    <c:if test="${empty rows}"><p class="empty">这里还没有消息。</p></c:if>
    <c:if test="${not empty rows}">
        <form method="post" action="<c:url value='/messages'/>">
            <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
            <div class="desk-actions">
                <c:choose>
                    <c:when test="${sent}">
                        <%@ include file="common/select-page.jspf" %>
                        <button name="action" value="recall" onclick="return confirm('确认撤回所选消息？')">撤回并删除</button>
                    </c:when>
                    <c:otherwise>
                        <button name="action" value="read">标为已读</button>
                        <button class="quiet" name="action" value="hide" onclick="return confirm('删除所选消息？')">删除所选</button>
                    </c:otherwise>
                </c:choose>
            </div>
            <c:forEach items="${rows}" var="msg">
                <label class="letter">
                    <input type="checkbox" name="ids" value="${msg.id}">
                    <span>
                        <small>${sent ? '发给' : '来自'} <c:out value="${sent ? msg.recipient_name : msg.sender_name}" default="系统"/> · ${msg.stamp}
                        <c:if test="${empty msg.read_at && !sent}"><b>未读</b></c:if></small>
                        <span class="letter-body"><c:out value="${msg.body}"/></span>
                    </span>
                </label>
            </c:forEach>
        </form>
        <nav class="book-pagination">
            <c:set var="box" value="${sent ? 'sent' : 'inbox'}"/>
            <c:if test="${number gt 1}"><a href="?box=${box}&amp;page=${number-1}">上一页</a></c:if>
            第 ${number} / ${pages} 页
            <c:if test="${number lt pages}"><a href="?box=${box}&amp;page=${number+1}">下一页</a></c:if>
        </nav>
    </c:if>
</main>
</body>
</html>
