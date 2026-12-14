<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<header class="site-header">
    <a class="brand" href="<c:url value='/'/>">图书借阅管理系统</a>
</header>
<c:if test="${not empty requestScope.flashMessage}">
    <p role="status" class="notice ${requestScope.flashType eq 'error' ? 'error' : 'success'}">
        <c:out value="${requestScope.flashMessage}"/>
    </p>
</c:if>
