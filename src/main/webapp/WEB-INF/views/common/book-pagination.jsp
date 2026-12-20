<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<nav class="book-pagination" aria-label="图书分页">
    <c:if test="${pageNumber gt 1}">
        <c:url var="previous" value="${bookListPath}">
            <c:param name="q" value="${keyword}"/>
            <c:if test="${not empty categoryId}"><c:param name="categoryId" value="${categoryId}"/></c:if>
            <c:if test="${not empty shelf}"><c:param name="shelf" value="${shelf}"/></c:if>
            <c:param name="page" value="${pageNumber - 1}"/>
        </c:url>
        <a class="plain-link" rel="prev" href="<c:out value='${previous}'/>">上一页</a>
    </c:if>
    <span>共 ${bookCount} 本 · 第 ${pageNumber} / ${totalPages} 页</span>
    <c:if test="${pageNumber lt totalPages}">
        <c:url var="next" value="${bookListPath}">
            <c:param name="q" value="${keyword}"/>
            <c:if test="${not empty categoryId}"><c:param name="categoryId" value="${categoryId}"/></c:if>
            <c:if test="${not empty shelf}"><c:param name="shelf" value="${shelf}"/></c:if>
            <c:param name="page" value="${pageNumber + 1}"/>
        </c:url>
        <a class="plain-link" rel="next" href="<c:out value='${next}'/>">下一页</a>
    </c:if>
</nav>
