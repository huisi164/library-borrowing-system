<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<c:set var="editing" value="${not empty requestScope.userId}"/>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
    <meta name="theme-color" content="#FAF9F5">
    <title>读者账号 · 图书借阅管理系统</title>
    <link rel="preload" href="<c:url value='/assets/fonts/library-serif.woff2'/>" as="font" type="font/woff2" crossorigin>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
    <script defer src="<c:url value='/assets/interface.js'/>"></script>
</head>
<body class="library">
<jsp:include page="/WEB-INF/views/common/header.jsp">
    <jsp:param name="section" value="users"/>
</jsp:include>
<main class="editor">
    <a class="back" href="<c:url value='/admin/users'/>"><svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#back"/></svg>读者管理</a>
    <h1>${editing ? '编辑读者' : '新增读者'}</h1>
    <p class="voice">${editing ? '保存后请用新用户名登录，原密码保持不变。' : '新增的账号仅具有读者权限。'}</p>
    <form class="entry" action="<c:url value="${editing ? '/admin/users/update' : '/admin/users/create'}"/>" method="post">
        <jsp:include page="../common/reader-fields.jsp"/>
        <button class="primary" type="submit">${editing ? '保存修改' : '新增读者'} <svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#arr"/></svg></button>
    </form>
</main>
</body>
</html>
