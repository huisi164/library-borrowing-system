<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>登录成功 · 图书借阅管理系统</title>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
</head>
<body>
<jsp:include page="common/header.jsp"/>
<main class="panel">
    <h1>登录成功</h1>
    <p>当前身份为${sessionScope.currentUser.role eq 'ADMIN' ? '管理员' : '读者'}。</p>
    <p>此页面的业务功能尚未接入。可通过右上角退出登录并切换账号。</p>
</main>
</body>
</html>
