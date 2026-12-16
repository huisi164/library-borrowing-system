<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<c:if test="${requestScope.totalCount > 0}">
    <nav class="pagination" aria-label="分页导航">
        <span class="page-summary">共 <c:out value="${requestScope.totalCount}"/> 条，第
            <c:out value="${requestScope.pageNumber}"/> / <c:out value="${requestScope.totalPages}"/> 页</span>
        <c:if test="${requestScope.pageNumber > 1}">
            <c:url var="prevUrl" value="${requestScope.listPath}">
                <c:param name="q" value="${requestScope.keyword}"/>
                <c:param name="status" value="${requestScope.statusFilter}"/>
                <c:param name="page" value="${requestScope.pageNumber - 1}"/>
            </c:url>
            <a class="page-link" href="${prevUrl}">上一页</a>
        </c:if>
        <c:forEach begin="1" end="${requestScope.totalPages}" var="p">
            <c:choose>
                <c:when test="${p == requestScope.pageNumber}">
                    <span class="page-current" aria-current="page"><c:out value="${p}"/></span>
                </c:when>
                <c:otherwise>
                    <c:url var="pageUrl" value="${requestScope.listPath}">
                        <c:param name="q" value="${requestScope.keyword}"/>
                        <c:param name="status" value="${requestScope.statusFilter}"/>
                        <c:param name="page" value="${p}"/>
                    </c:url>
                    <a class="page-link" href="${pageUrl}"><c:out value="${p}"/></a>
                </c:otherwise>
            </c:choose>
        </c:forEach>
        <c:if test="${requestScope.pageNumber < requestScope.totalPages}">
            <c:url var="nextUrl" value="${requestScope.listPath}">
                <c:param name="q" value="${requestScope.keyword}"/>
                <c:param name="status" value="${requestScope.statusFilter}"/>
                <c:param name="page" value="${requestScope.pageNumber + 1}"/>
            </c:url>
            <a class="page-link" href="${nextUrl}">下一页</a>
        </c:if>
    </nav>
</c:if>
