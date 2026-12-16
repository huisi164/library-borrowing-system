<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<header class="site-header">
    <a class="brand" href="<c:url value='/'/>">图书借阅管理系统</a>
    <c:if test="${not empty sessionScope.currentUser}">
        <nav aria-label="主导航">
            <c:choose>
                <c:when test="${sessionScope.currentUser.role eq 'ADMIN'}">
                    <a href="<c:url value='/admin/users'/>">读者管理</a>
                    <a href="<c:url value='/admin/books'/>">图书管理</a>
                    <a href="<c:url value='/admin/loans'/>">借阅管理</a>
                </c:when>
                <c:otherwise>
                    <a href="<c:url value='/books'/>">查找图书</a>
                    <a href="<c:url value='/loans'/>">我的借阅</a>
                </c:otherwise>
            </c:choose>
            <span><c:out value="${sessionScope.currentUser.username}"/></span>
            <form action="<c:url value='/logout'/>" method="post">
                <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>">
                <button type="submit">退出登录</button>
            </form>
        </nav>
    </c:if>
</header>
<c:if test="${not empty requestScope.flashMessage}">
    <p role="status" class="notice ${requestScope.flashType eq 'error' ? 'error' : 'success'}">
        <c:out value="${requestScope.flashMessage}"/>
    </p>
</c:if>
