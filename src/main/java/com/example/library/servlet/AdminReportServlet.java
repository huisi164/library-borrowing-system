package com.example.library.servlet;

import com.example.library.exception.BusinessException;
import com.example.library.exception.ValidationException;
import com.example.library.service.ReportService;
import java.io.IOException;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/** 管理员统计区间维护。写入后重定向以防刷新重复提交。 */
@WebServlet("/admin/reports")
public final class AdminReportServlet extends BaseServlet {
    private final ReportService service = new ReportService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        if (!AdminGuard.ensure(req, res)) return;
        ServletSupport.ensureCsrf(req);
        try {
            var page = service.list(req.getParameter("page"));
            req.setAttribute("overview", page.overview());
            req.setAttribute("rows", page.rows());
            req.setAttribute("pageNumber", page.number());
            req.setAttribute("totalPages", page.pages());
            moveFlash(req);
            render(req, res, "admin/reports");
        } catch (ValidationException e) {
            req.setAttribute("inputError", e.getMessage());
            res.sendError(400);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
        if (!AdminGuard.ensure(req, res)) return;
        try {
            service.change(req.getParameter("action"), req.getParameter("id"), req.getParameter("name"),
                    req.getParameter("start"), req.getParameter("end"));
            flash(req, "success", "统计区间已更新");
        } catch (BusinessException e) {
            flash(req, "error", e.getMessage());
        }
        Long page = ServletSupport.parsePositiveLong(req.getParameter("page"));
        res.sendRedirect(req.getContextPath() + "/admin/reports" + (page == null ? "" : "?page=" + page));
    }
}
