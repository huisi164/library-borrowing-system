<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ page session="false" %>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>请求未完成 · 图书借阅管理系统</title>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
</head>
<body>
<main class="editor error-view">
    <c:set var="code" value="${requestScope['javax.servlet.error.status_code']}"/>
    <div class="error-code"><c:out value="${code}"/></div><h1>请求未完成</h1>
    <p class="voice"><c:choose>
        <c:when test="${code == 400}"><c:out value="${requestScope.inputError}" default="${empty requestScope['javax.servlet.error.message'] ? '请检查提交的内容。' : requestScope['javax.servlet.error.message']}"/></c:when>
        <c:when test="${code == 403}">没有访问权限或表单已失效，请返回首页后重试。</c:when>
        <c:when test="${code == 404}">找不到这个页面或记录。</c:when>
        <c:when test="${code == 405}">当前请求方式不受支持。</c:when>
        <c:otherwise>服务暂时不可用，请稍后重试。</c:otherwise>
    </c:choose></p>
    <a class="sub-link" href="<c:url value='/'/>">返回首页</a>
</main>
</body>
</html>
