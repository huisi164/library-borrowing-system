package com.example.library.servlet;

import com.example.library.dao.impl.JdbcBookDao;
import com.example.library.dao.impl.JdbcBorrowRecordDao;
import com.example.library.dto.LoginUser;
import com.example.library.entity.Role;
import com.example.library.exception.BusinessException;
import com.example.library.exception.DataAccessException;
import com.example.library.exception.NotFoundException;
import com.example.library.service.BorrowRecordService;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/** 管理员归档删除已归还记录：POST /admin/loans/delete */
@WebServlet("/admin/loans/delete")
public final class AdminLoanDeleteServlet extends BaseServlet {
    private final BorrowRecordService service =
            new BorrowRecordService(new JdbcBookDao(), new JdbcBorrowRecordDao());

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        LoginUser user = ServletSupport.requireRole(req, res, Role.ADMIN);
        if (user == null) {
            return;
        }
        Long recordId = ServletSupport.parsePositiveLong(req.getParameter("recordId"));
        if (recordId == null) {
            res.sendError(HttpServletResponse.SC_BAD_REQUEST, "recordId 必须是正整数");
            return;
        }
        String target = listUrl(req, req.getParameter("q"), req.getParameter("status"), req.getParameter("page"));
        try {
            service.deleteReturned(recordId);
            flash(req, "success", "已归还记录已归档并删除，库存不变");
            res.sendRedirect(target);
        } catch (NotFoundException e) {
            res.sendError(HttpServletResponse.SC_NOT_FOUND, e.getMessage());
        } catch (BusinessException e) {
            flash(req, "error", e.getMessage());
            res.sendRedirect(target);
        } catch (DataAccessException e) {
            log("删除借阅记录失败 recordId=" + recordId, e);
            throw new ServletException("删除借阅记录失败", e);
        }
    }

    /** 仅回传合法的筛选参数和页码，删除后页码越界由列表服务自动回到末页。 */
    private static String listUrl(HttpServletRequest req, String rawQ, String rawStatus, String rawPage) {
        StringBuilder url = new StringBuilder(req.getContextPath()).append("/admin/loans");
        StringBuilder query = new StringBuilder();
        if (rawQ != null && !rawQ.trim().isEmpty()) {
            String q = rawQ.trim();
            if (q.length() <= BorrowRecordService.MAX_KEYWORD_LENGTH) {
                append(query, "q", q);
            }
        }
        if (rawStatus != null) {
            String status = rawStatus.trim();
            if ("all".equals(status) || "active".equals(status)
                    || "overdue".equals(status) || "returned".equals(status)) {
                append(query, "status", status);
            }
        }
        if (rawPage != null && rawPage.matches("[0-9]{1,18}")) {
            try {
                if (Long.parseLong(rawPage) > 0) {
                    append(query, "page", rawPage);
                }
            } catch (NumberFormatException ignored) {
                // 忽略无法解析的页码，回落到默认第 1 页
            }
        }
        if (query.length() > 0) {
            url.append('?').append(query);
        }
        return url.toString();
    }

    private static void append(StringBuilder query, String name, String value) {
        if (query.length() > 0) {
            query.append('&');
        }
        query.append(name).append('=').append(URLEncoder.encode(value, StandardCharsets.UTF_8));
    }
}
