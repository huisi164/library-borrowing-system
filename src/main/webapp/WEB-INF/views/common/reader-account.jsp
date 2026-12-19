<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<section class="desk-box" aria-label="个人借阅信息">
    <div class="desk-line">
        <div>
            <strong>信誉 ${account.credit} 分 · 已用 ${account.used} / ${account.cap} 个名额</strong>
            <small>连续按时归还 ${account.streak} / 5 本 · 每本可续 ${account.renewLimit} 次</small>
        </div>
        <c:choose>
            <c:when test="${empty account.loan_code}">
                <form class="desk-form" method="post" action="<c:url value='/loans/code'/>">
                    <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
                    <button>申请借阅码</button>
                </form>
            </c:when>
            <c:otherwise>
                <details>
                    <summary>出示借阅码</summary>
                    <code class="desk-code"><c:out value="${account.loan_code}"/></code>
                    <small>仅向柜台工作人员出示，遗失请联系管理员注销后重新申请。</small>
                </details>
            </c:otherwise>
        </c:choose>
    </div>
    <small>按时归还连续满 5 本加 1 分，逾期第 4 天每笔扣 1 分，分数范围为 1 至 5。</small>
</section>
