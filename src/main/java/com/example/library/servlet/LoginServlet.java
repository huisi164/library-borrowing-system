package com.example.library.servlet;

import com.example.library.filter.CsrfFilter;
import java.io.IOException;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;

@WebServlet("/login")
public final class LoginServlet extends BaseServlet {
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res)
            throws ServletException, IOException {
        HttpSession session = req.getSession();
        if (session.getAttribute("csrfToken") == null) CsrfFilter.renew(session);
        moveFlash(req);
        render(req, res, "login");
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res)
            throws ServletException, IOException {
        req.setAttribute("errorMessage", "表单校验通过。骨架版本暂未开放账号登录。");
        render(req, res, "login");
    }
}
