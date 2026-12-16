package com.example.library.servlet;

import com.example.library.dao.impl.JdbcReaderDao;
import com.example.library.exception.BusinessException;
import com.example.library.filter.CsrfFilter;
import com.example.library.service.ReaderService;
import java.io.IOException;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;

@WebServlet("/register")
public final class RegisterServlet extends BaseServlet {
    private final ReaderService readers = new ReaderService(new JdbcReaderDao());

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException, ServletException {
        HttpSession session = req.getSession();
        if (session.getAttribute("currentUser") != null) {
            res.sendRedirect(req.getContextPath() + "/login");
            return;
        }
        if (session.getAttribute("csrfToken") == null) CsrfFilter.renew(session);
        render(req, res, "register");
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException, ServletException {
        if (req.getSession().getAttribute("currentUser") != null) {
            res.sendError(403);
            return;
        }
        String name = req.getParameter("username");
        try {
            readers.register(name, req.getParameter("password"), req.getParameter("confirmPassword"));
            flash(req, "success", "注册成功，请使用新账号登录。");
            res.sendRedirect(req.getContextPath() + "/login");
        } catch (BusinessException e) {
            clearFlash(req);
            req.setAttribute("username", name);
            req.setAttribute("errorMessage", e.getMessage());
            res.setStatus(400);
            render(req, res, "register");
        }
    }
}
