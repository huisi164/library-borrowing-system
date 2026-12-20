<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
    <meta name="theme-color" content="#FAF9F5">
    <title>读者管理 · 图书借阅管理系统</title>
    <link rel="preload" href="<c:url value='/assets/fonts/library-serif.woff2'/>" as="font" type="font/woff2" crossorigin>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
    <script defer src="<c:url value='/assets/interface.js'/>"></script>
</head>
<body class="library">
<jsp:include page="/WEB-INF/views/common/header.jsp">
    <jsp:param name="section" value="users"/>
</jsp:include>
<main class="reader-list">
    <div class="page-head">
        <h1>读者管理</h1>
        <a href="<c:url value='/admin/users/new'/>" class="add" title="新增读者" aria-label="新增读者"><svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#plus"/></svg><span>新增读者</span></a>
    </div>
    <p class="voice"><span aria-hidden="true" class="ribbon"></span>借阅码需输入完整 10 位，区分大小写。勾选编号后可群发消息。展开读者姓名下方的信誉分可调整分数或管理借阅码。</p>
    <form class="search-form" method="post" autocomplete="off" action="<c:url value='/admin/users'/>">
        <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
        <svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#search"/></svg>
        <input type="search" name="q" maxlength="100" autocapitalize="none" spellcheck="false" aria-label="用户名或完整借阅码" value="<c:out value='${keyword}'/>" placeholder="用户名或完整借阅码">
        <c:if test="${byCode or not empty keyword}">
            <a class="icon-button" href="<c:url value='/admin/users'/>" title="清空条件" aria-label="清空条件"><svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#close"/></svg></a>
        </c:if>
        <button class="go muted" aria-label="搜索" title="搜索" type="submit"><svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#arr"/></svg></button>
    </form>
    <details class="desk-box">
        <summary>群发站内消息</summary>
        <form id="compose" method="post" action="<c:url value='/messages'/>" class="desk-form">
            <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
            <textarea name="body" maxlength="800" required rows="3" placeholder="勾选下方本页的收件人，输入要发送的消息" aria-label="消息内容"></textarea>
            <%@ include file="../common/select-page.jspf" %>
            <button name="action" value="send">发送给所选读者</button>
        </form>
    </details>
    <div class="list-heading"><span>${byCode ? '借阅码匹配结果' : (empty keyword ? '全部读者' : '搜索结果')}</span><span>共 ${total} 位读者 · 第 ${number} / ${pages} 页</span></div>
    <c:choose>
        <c:when test="${empty readers}"><p class="empty">没有找到读者，请更换搜索词或新增读者。</p></c:when>
        <c:otherwise>
            <table class="data-table user-table">
                <thead><tr><th>编号</th><th>用户名</th><th>操作</th></tr></thead>
                <tbody>
                <c:forEach items="${readers}" var="reader">
                    <tr data-reader-id="${reader.id}">
                        <td><input type="checkbox" form="compose" name="ids" value="${reader.id}" aria-label="选择读者 ${reader.id}"> ${reader.id}</td>
                        <td class="reader-name"><span class="account-name"><c:out value="${reader.username}"/></span>
                            <c:set var="p" value="${profiles[reader.id]}"/>
                            <details class="profile-edit">
                                <summary>信誉 ${p.credit} 分 · ${empty p.loan_code ? '未申请借阅码' : '查看借阅码'}</summary>
                                <form class="desk-form" action="<c:url value='/admin/account'/>" method="post">
                                    <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
                                    <input type="hidden" name="userId" value="${reader.id}">
                                    <select name="credit" aria-label="信誉分">
                                        <c:forEach var="i" begin="1" end="5"><option value="${i}" ${i eq p.credit ? 'selected' : ''}>${i} 分</option></c:forEach>
                                    </select>
                                    <button name="action" value="credit">保存</button>
                                </form>
                                <c:if test="${not empty p.loan_code}">
                                    <form class="desk-form" action="<c:url value='/admin/account'/>" method="post" onsubmit="return confirm('确认注销？读者需要重新申请，原有借阅保留。')">
                                        <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
                                        <input type="hidden" name="userId" value="${reader.id}">
                                        <input type="hidden" name="code" value="${p.loan_code}">
                                        <code class="desk-code"><c:out value="${p.loan_code}"/></code>
                                        <button class="quiet" name="action" value="revoke">删除借阅码</button>
                                    </form>
                                </c:if>
                            </details>
                        </td>
                        <td>
                            <a href="<c:url value='/admin/users/edit'/>?userId=${reader.id}">编辑</a>
                            <form action="<c:url value='/admin/users/delete'/>" method="post"
                                  onsubmit="return confirm('确认删除读者 #' + this.elements.userId.value + '？此操作不可撤销。')">
                                <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>">
                                <input type="hidden" name="userId" value="${reader.id}">
                                <input type="hidden" name="q" value="<c:out value='${keyword}'/>">
                                <input type="hidden" name="page" value="${number}">
                                <button type="submit">删除</button>
                            </form>
                        </td>
                    </tr>
                </c:forEach>
                </tbody>
            </table>
            <nav class="book-pagination" aria-label="读者列表翻页">
                <c:if test="${number gt 1}">
                    <c:url var="prev" value="/admin/users"><c:param name="q" value="${keyword}"/><c:param name="page" value="${number-1}"/></c:url>
                    <a rel="prev" href="<c:out value='${prev}'/>">上一页</a>
                </c:if>
                <c:if test="${number lt pages}">
                    <c:url var="next" value="/admin/users"><c:param name="q" value="${keyword}"/><c:param name="page" value="${number+1}"/></c:url>
                    <a rel="next" href="<c:out value='${next}'/>">下一页</a>
                </c:if>
            </nav>
        </c:otherwise>
    </c:choose>
</main>
</body>
</html>
