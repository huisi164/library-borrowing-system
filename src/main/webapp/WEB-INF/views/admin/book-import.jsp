<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ include file="book-return.jspf" %>
<!doctype html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
    <title>批量导入图书 · 图书借阅管理系统</title>
    <link rel="stylesheet" href="<c:url value='/assets/css/style.css'/>">
    <link rel="stylesheet" href="<c:url value='/assets/css/book-excel.css'/>">
</head>
<body class="library">
<jsp:include page="/WEB-INF/views/common/header.jsp">
    <jsp:param name="section" value="books"/>
</jsp:include>
<main class="catalog import-page">
    <a class="back" href="<c:out value='${returnUrl}'/>"><svg class="icon" aria-hidden="true"><use href="<c:url value='/assets/icons.svg'/>#back"/></svg>图书管理</a>
    <h1>批量导入图书</h1>
    <p class="voice"><span class="ribbon" aria-hidden="true"></span>先检查，再入库。书名和作者都相同的书会跳过，原有库存保持不变。</p>
    <c:if test="${not empty errorMessage}"><p class="form-error" role="alert"><c:out value="${errorMessage}"/></p></c:if>
    <c:choose>
        <c:when test="${empty batch}">
            <div class="import-steps">
                <section>
                    <h2><span>1</span>填写模板</h2>
                    <p>从第 2 行开始，每行填写一种图书。分类可留空，或从下拉菜单选择已有分类。</p>
                    <div class="step-links">
                        <a class="sheet-link" href="<c:url value='/admin/books/template'/>">下载空白模板</a>
                        <a class="plain-link" href="<c:url value='/admin/books/template'/>?example=1">下载示例</a>
                    </div>
                </section>
                <section>
                    <h2><span>2</span>上传并检查</h2>
                    <form method="post" enctype="multipart/form-data" action="<c:url value='/admin/books/import'/>">
                        <%@ include file="book-filters.jspf" %>
        <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>">
                        <input type="hidden" name="action" value="preview">
                        <p id="file-rule">仅限 .xlsx，最大 2 MB，单次最多 500 条。</p>
                        <input type="file" name="file" aria-label="图书 Excel 文件" required accept=".xlsx" aria-describedby="file-rule">
                        <button class="sheet-button" type="submit">检查文件</button>
                    </form>
                </section>
            </div>
            <h2>填写要求</h2>
            <dl class="sheet-fields">
                <div><dt>书名</dt><dd>必填，最多 200 个字符</dd></div>
                <div><dt>作者</dt><dd>必填，最多 100 个字符</dd></div>
                <div><dt>分类</dt><dd>选填，按分类名称匹配</dd></div>
                <div><dt>总册数</dt><dd>1 至 10000 的整数</dd></div>
            </dl>
            <p class="sheet-note">兼容旧四列模板。新版可填写 ISBN、出版社、出版日期（yyyy-MM-dd）和最低分（默认 1，0 仅馆内阅览）。公式请先粘贴为值。新书默认上架，可借册数等于总册数。封面可在导入后单独编辑。</p>
            <a class="plain-link" href="<c:url value='/admin/categories'/>">管理分类</a>
        </c:when>
        <c:otherwise>
            <section class="import-summary">
                <h2>检查结果</h2>
                <p>共 ${batch.lines().size()} 条 · 待新增 ${batch.additions()} 种（${batch.copies()} 册） · 跳过 ${batch.skipped()} 条 · 错误 ${batch.errors()} 条</p>
                <c:choose>
                    <c:when test="${batch.ready()}">
                        <form method="post" action="<c:url value='/admin/books/import'/>">
                            <%@ include file="book-filters.jspf" %>
        <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>">
                            <input type="hidden" name="previewToken" value="<c:out value='${previewToken}'/>">
                            <button class="sheet-button" name="action" value="confirm">确认导入 ${batch.additions()} 种</button>
                            <button class="plain-link" name="action" value="cancel">取消导入</button>
                            <span class="hint">尚未写入，预览有效期 10 分钟。</span>
                        </form>
                    </c:when>
                    <c:otherwise>
                        <p class="sheet-warning" role="alert">${batch.errors() gt 0 ? '本批未写入。请按行号修正后重新上传。' : '全部书目已存在，本批未写入。'}</p>
                        <c:url var="retryUrl" value="/admin/books/import">
                            <c:param name="q" value="${keyword}"/>
                            <c:param name="categoryId" value="${categoryId}"/>
                            <c:param name="page" value="${pageNumber}"/>
                            <c:param name="shelf" value="${shelf}"/>
                        </c:url>
                        <a class="plain-link" href="<c:out value='${retryUrl}'/>">重新上传</a>
                    </c:otherwise>
                </c:choose>
            </section>
            <div class="sheet-scroll" tabindex="0" role="region" aria-label="图书导入逐行结果">
                <table class="data-table sheet-table">
                    <thead><tr><th>行号</th><th>书名</th><th>作者</th><th>分类</th><th>总册数</th><th>处理结果</th></tr></thead>
                    <tbody>
                    <c:forEach var="line" items="${batch.lines()}">
                        <tr class="${line.error() ? 'error-row' : (line.add() ? 'add-row' : 'skip-row')}">
                            <td>${line.number()}</td>
                            <td><c:out value="${line.title()}"/>
                                <c:if test="${not line.error()}"><small class="book-details">
                                    <c:set var="publication" value="${line.data()}"/>
                                    <c:out value="${publication.isbn}"/> <c:out value="${publication.publisher}"/>
                                    <c:out value="${publication.publishedOn}"/> 最低分 ${publication.minScore}
                                </small></c:if>
                            </td>
                            <td><c:out value="${line.author()}"/></td>
                            <td><c:out value="${empty line.category() ? '未分类' : line.category()}"/></td>
                            <td><c:out value="${line.copies()}"/></td>
                            <td><c:out value="${line.message()}"/></td>
                        </tr>
                    </c:forEach>
                    </tbody>
                </table>
            </div>
        </c:otherwise>
    </c:choose>
</main>
</body>
</html>
