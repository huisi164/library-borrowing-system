<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<header class="site-header">
    <a class="brand" href="<c:url value='/'/>"><svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#mark"/></svg>图书借阅管理系统</a>
    <c:if test="${not empty sessionScope.currentUser}">
        <c:set var="isAdmin" value="${sessionScope.currentUser.role eq 'ADMIN'}"/>
        <nav class="sections" aria-label="主导航">
            <c:choose>
                <c:when test="${isAdmin}">
                    <a href="<c:url value='/admin/books'/>" class="${param.section eq 'books' ? 'current' : ''}" aria-current="${param.section eq 'books' ? 'page' : 'false'}" title="图书管理"><svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#books"/></svg><span>图书管理</span></a>
                    <a href="<c:url value='/admin/loans'/>" class="${param.section eq 'loans' ? 'current' : ''}" aria-current="${param.section eq 'loans' ? 'page' : 'false'}" title="借阅管理"><svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#loans"/></svg><span>借阅管理</span></a>
                    <a href="<c:url value='/admin/users'/>" class="${param.section eq 'users' ? 'current' : ''}" aria-current="${param.section eq 'users' ? 'page' : 'false'}" title="读者管理"><svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#users"/></svg><span>读者管理</span></a>
                </c:when>
                <c:otherwise>
                    <a href="<c:url value='/books'/>" class="${param.section eq 'books' ? 'current' : ''}" aria-current="${param.section eq 'books' ? 'page' : 'false'}" title="查找图书"><svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#books"/></svg><span>查找图书</span></a>
                    <a href="<c:url value='/loans'/>" class="${param.section eq 'loans' ? 'current' : ''}" aria-current="${param.section eq 'loans' ? 'page' : 'false'}" title="我的借阅"><svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#loans"/></svg><span>我的借阅</span></a>
                </c:otherwise>
            </c:choose>
            <a href="<c:url value='/messages'/>" class="${param.section eq 'messages' ? 'current' : ''}" aria-label="消息，${empty unread ? 0 : unread} 条未读">
                <svg class="icon" viewBox="0 0 24 24" aria-hidden="true"><rect x="2" y="5" width="20" height="14" rx="3"/><path d="m3 7 9 6 9-6"/></svg>
                <span>消息</span><c:if test="${unread gt 0}"><b class="msg-count">${unread}</b></c:if>
            </a>
        </nav>
        <div class="account">
            <span class="user-name"><c:out value="${sessionScope.currentUser.username}"/></span>
            <form action="<c:url value='/logout'/>" method="post">
                <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>">
                <button type="submit" class="icon-button" aria-label="退出登录" title="退出登录"><svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#out"/></svg></button>
            </form>
        </div>
    </c:if>
</header>
<c:if test="${not empty requestScope.flashMessage}">
    <p role="status" class="notice flash ${requestScope.flashType eq 'error' ? 'error' : 'success'}"><c:out value="${requestScope.flashMessage}"/></p>
</c:if>
