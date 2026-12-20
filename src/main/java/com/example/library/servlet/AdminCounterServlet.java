package com.example.library.servlet;

import com.example.library.entity.Role;
import com.example.library.exception.BusinessException;
import com.example.library.service.CounterService;
import java.io.IOException;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet("/admin/counter")
public final class AdminCounterServlet extends BaseServlet {
    private final CounterService service = new CounterService();

    @Override protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        if (ServletSupport.requireRole(req, res, Role.ADMIN) == null) return;
        ServletSupport.ensureCsrf(req);
        moveFlash(req);
        render(req, res, "admin/counter");
    }

    @Override protected void doPost(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        if (ServletSupport.requireRole(req, res, Role.ADMIN) == null) return;
        String code = req.getParameter("code");
        String action = req.getParameter("action");
        try {
            if ("lookup".equals(action)) {
                req.setAttribute("desk", service.lookup(code));
                req.setAttribute("verifiedCode", code);
                render(req, res, "admin/counter");
                return;
            }
            Long id = ServletSupport.parsePositiveLong(req.getParameter("holdId"));
            if (!"collect".equals(action) || id == null) {
                res.sendError(400, "请选择待取记录");
                return;
            }
            service.collect(code, id);
            flash(req, "success", "领取成功，借期从今天起算 14 天");
        } catch (BusinessException e) {
            flash(req, "error", e.getMessage());
        }
        res.sendRedirect(req.getContextPath() + "/admin/counter");
    }
}
