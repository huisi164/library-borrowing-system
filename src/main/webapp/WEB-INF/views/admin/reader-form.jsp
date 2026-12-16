<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>读者账号 · 图书借阅管理系统</title>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
    <link rel="stylesheet" href="<c:url value='/assets/css/readers.css'/>">
</head>
<body>
<jsp:include page="../common/header.jsp"/>
<main class="panel reader-card">
    <c:set var="editing" value="${not empty requestScope.userId}"/>
    <h1>${editing ? '编辑读者' : '新增读者'}</h1>
    <p>${editing ? '保存后请用新用户名登录，原密码保持不变。' : '新增的账号仅具有读者权限。'}</p>
    <form class="login" action="<c:url value="${editing ? '/admin/users/update' : '/admin/users/create'}"/>" method="post">
        <jsp:include page="../common/reader-fields.jsp"/>
        <button type="submit">${editing ? '保存修改' : '新增读者'}</button>
    </form>
    <div class="signup-link"><a href="<c:url value='/admin/users'/>">返回读者列表</a></div>
</main>
</body>
</html>
