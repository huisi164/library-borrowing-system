<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>注册 · 图书借阅管理系统</title>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
    <link rel="stylesheet" href="<c:url value='/assets/css/readers.css'/>">
</head>
<body>
<jsp:include page="common/header.jsp"/>
<main class="panel reader-card">
    <h1>注册读者账号</h1>
    <p>注册后即可查找图书、借书和查看借阅记录。</p>
    <form action="<c:url value='/register'/>" method="post" class="login">
        <jsp:include page="common/reader-fields.jsp"/>
        <button type="submit">注册</button>
    </form>
    <div class="signup-link">已有账号？ <a href="<c:url value='/login'/>">返回登录</a></div>
</main>
</body>
</html>
