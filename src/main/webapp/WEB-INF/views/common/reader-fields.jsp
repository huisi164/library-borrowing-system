<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<c:if test="${not empty requestScope.errorMessage}">
    <p role="alert" class="notice error"><c:out value="${requestScope.errorMessage}"/></p>
</c:if>
<input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>">
<label for="username">用户名</label>
<div class="field">
    <svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#user"/></svg>
    <input id="username" name="username" autocomplete="username" required
           value="<c:out value='${requestScope.username}'/>" placeholder="${param.mode eq 'login' ? '请输入用户名' : '1 至 50 个字符'}">
</div>
<c:choose>
    <c:when test="${param.mode eq 'login'}">
    <label for="password">密码</label>
    <div class="field">
        <svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#lock"/></svg>
        <input id="password" type="password" name="password" required autocomplete="current-password" placeholder="请输入密码">
        <button class="reveal icon-button" hidden type="button" aria-label="显示密码" data-reveal aria-controls="password" aria-pressed="false"><svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#show"/></svg></button>
    </div>
    </c:when>
    <c:when test="${not empty requestScope.userId}">
        <input type="hidden" name="userId" value="<c:out value='${requestScope.userId}'/>">
    </c:when>
    <c:otherwise>
    <label for="password">密码</label>
    <div class="field">
        <svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#lock"/></svg>
        <input id="password" type="password" name="password" required autocomplete="new-password" placeholder="8 至 64 个字符，不能全为空格">
        <button class="reveal icon-button" hidden type="button" aria-label="显示密码" data-reveal aria-controls="password" aria-pressed="false"><svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#show"/></svg></button>
    </div>
    <label for="confirmPassword">确认密码</label>
    <div class="field">
        <svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#lock"/></svg>
        <input id="confirmPassword" type="password" name="confirmPassword" required autocomplete="new-password" placeholder="请再次输入密码">
        <button class="reveal icon-button" hidden type="button" aria-label="显示确认密码" data-reveal aria-controls="confirmPassword" aria-pressed="false"><svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#show"/></svg></button>
    </div>
    </c:otherwise>
</c:choose>
