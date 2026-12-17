<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
    <meta name="theme-color" content="#FAF9F5">
    <title>借阅统计 · 图书借阅管理系统</title>
    <link rel="preload" href="<c:url value='/assets/fonts/library-serif.woff2'/>" as="font" type="font/woff2" crossorigin>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
    <link rel="stylesheet" href="<c:url value='/assets/css/course.css'/>">
    <script defer src="<c:url value='/assets/interface.js'/>"></script>
</head>
<body class="library">
<jsp:include page="/WEB-INF/views/common/header.jsp">
    <jsp:param name="section" value="loans"/>
</jsp:include>
<main class="catalog management">
    <div class="page-head">
        <h1>借阅统计</h1>
        <a class="sub-link" href="<c:url value='/admin/loans'/>">返回借阅管理</a>
    </div>
    <p class="voice">按借出日期统计，含起止日与已归档的借阅。已还、在借和逾期按当前状态计算。</p>
    <dl class="report-counts">
        <div><dt>累计借阅</dt><dd>${overview.total}</dd></div>
        <div><dt>借阅读者</dt><dd>${overview.readers}</dd></div>
        <div><dt>已归还</dt><dd>${overview.returned}</dd></div>
        <div><dt>在借</dt><dd>${overview.active}</dd></div>
        <div><dt>其中逾期</dt><dd>${overview.overdue}</dd></div>
    </dl>
    <form class="manage-form" method="post" action="<c:url value='/admin/reports'/>">
        <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>">
        <label>报表名称<input name="name" maxlength="40" required></label>
        <label>起始日<input type="date" name="start" required></label>
        <label>结束日<input type="date" name="end" required></label>
        <button class="manage-save" name="action" value="create">新增报表</button>
    </form>
    <div class="list-heading">已有报表</div>
    <c:if test="${empty rows}"><p class="empty">暂无报表，选择日期即可新增统计区间。</p></c:if>
    <c:forEach items="${rows}" var="item">
        <section class="manage-row">
            <div>
                <strong><c:out value="${item.name}"/></strong>
                <p>${item.start} 至 ${item.end}</p>
                <p>借阅 ${item.total} 次 · ${item.readers} 人 · 已还 ${item.returned} 本 · 在借 ${item.active} 本（其中逾期 ${item.overdue} 本）</p>
            </div>
            <details>
                <summary>编辑报表</summary>
                <form class="manage-form" method="post" action="<c:url value='/admin/reports'/>">
                    <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>">
                    <input type="hidden" name="page" value="${pageNumber}">
                    <input type="hidden" name="id" value="${item.id}">
                    <label>报表名称<input name="name" maxlength="40" value="<c:out value='${item.name}'/>" required></label>
                    <label>起始日<input type="date" name="start" value="${item.start}" required></label>
                    <label>结束日<input type="date" name="end" value="${item.end}" required></label>
                    <button class="manage-save" name="action" value="update">保存</button>
                    <button class="link-button danger" name="action" value="delete" formnovalidate
                            onclick="return confirm('确认删除这项报表？')">删除</button>
                </form>
            </details>
        </section>
    </c:forEach>
    <nav class="book-pagination" aria-label="报表分页">
        <c:if test="${pageNumber gt 1}"><a rel="prev" href="?page=${pageNumber - 1}">上一页</a></c:if>
        <span>第 ${pageNumber} / ${totalPages} 页</span>
        <c:if test="${pageNumber lt totalPages}"><a rel="next" href="?page=${pageNumber + 1}">下一页</a></c:if>
    </nav>
</main>
</body>
</html>
