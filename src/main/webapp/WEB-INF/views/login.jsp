<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>登录 · 图书借阅管理系统</title>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
    <link rel="stylesheet" href="<c:url value='/assets/css/readers.css'/>">
</head>
<body>
<jsp:include page="common/header.jsp"/>
<main class="panel">
    <h1>登录</h1>
    <p>请使用读者或管理员账号。</p>
    <c:if test="${param.expired eq '1'}">
        <p role="alert" class="notice error">会话已过期，请重新登录</p>
    </c:if>
    <c:if test="${not empty requestScope.errorMessage}">
        <p role="alert" class="notice error"><c:out value="${requestScope.errorMessage}"/></p>
    </c:if>
    <form action="<c:url value='/login'/>" method="post" class="login">
        <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>">
        <label for="username">用户名</label>
        <input id="username" name="username" autocomplete="username" required
               value="<c:out value='${requestScope.username}'/>">
        <label for="password">密码</label>
        <input id="password" type="password" name="password" autocomplete="current-password" required>
        <button type="submit">登录</button>
    </form>
    <div class="signup-link">还没有账号？ <a href="<c:url value='/register'/>">注册读者账号</a></div>
</main>
</body>
</html>
