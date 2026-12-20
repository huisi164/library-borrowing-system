<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
    <meta name="theme-color" content="#FAF9F5">
    <title>注册 · 图书借阅管理系统</title>
    <link rel="preload" href="<c:url value='/assets/fonts/library-serif.woff2'/>" as="font" type="font/woff2" crossorigin>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
    <script defer src="<c:url value='/assets/interface.js'/>"></script>
</head>
<body class="access signing">
<jsp:include page="/WEB-INF/views/common/header.jsp">
    <jsp:param name="section" value=""/>
</jsp:include>
<main class="access-layout">
    <div class="bookplate" aria-hidden="true">
        <img src="<c:url value='/assets/bookplate.svg'/>" width="480" height="340" alt="">
    </div>
    <section class="access-form" aria-labelledby="page-title">
        <h1 id="page-title">注册读者账号</h1>
        <p class="voice">注册后即可查找图书、借书和查看借阅记录。</p>
        <form action="<c:url value='/register'/>" method="post" class="entry">
            <jsp:include page="common/reader-fields.jsp">
                <jsp:param name="mode" value="register"/>
            </jsp:include>
            <button class="primary" type="submit">注册 <svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#arr"/></svg></button>
        </form>
        <div class="signup-link">已有账号？ <a href="<c:url value='/login'/>">返回登录</a></div>
    </section>
</main>
</body>
</html>
