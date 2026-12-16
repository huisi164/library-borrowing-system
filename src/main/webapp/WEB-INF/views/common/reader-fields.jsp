<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<c:if test="${not empty requestScope.errorMessage}">
    <p role="alert" class="notice error"><c:out value="${requestScope.errorMessage}"/></p>
</c:if>
<input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>">
<label for="username">用户名</label>
<input id="username" name="username" value="<c:out value='${requestScope.username}'/>"
       autocomplete="username" placeholder="1 至 50 个字符" required>
<c:choose>
    <c:when test="${not empty requestScope.userId}">
        <input type="hidden" name="userId" value="<c:out value='${requestScope.userId}'/>">
    </c:when>
    <c:otherwise>
        <label for="password">密码</label>
        <input id="password" name="password" type="password" autocomplete="new-password" required
               placeholder="8 至 64 个字符，不能全为空格">
        <label for="confirmPassword">确认密码</label>
        <input id="confirmPassword" name="confirmPassword" type="password" autocomplete="new-password" required>
    </c:otherwise>
</c:choose>
