package com.example.library.servlet;

import com.example.library.dao.impl.JdbcUserDao;
import com.example.library.dto.LoginUser;
import com.example.library.entity.Role;
import com.example.library.filter.CsrfFilter;
import com.example.library.service.AuthService;
import java.io.IOException;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;

@WebServlet("/login")
public final class LoginServlet extends BaseServlet {
    private final AuthService auth = new AuthService(new JdbcUserDao());

    private void home(HttpServletRequest req, HttpServletResponse res, LoginUser user) throws IOException {
        String path = user.getRole() == Role.ADMIN ? "/admin/books" : "/books";
        res.sendRedirect(req.getContextPath() + path);
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res)
            throws ServletException, IOException {
        HttpSession session = req.getSession();
        LoginUser current = (LoginUser) session.getAttribute("currentUser");
        if (current != null) {
            home(req, res, current);
            return;
        }
        if (session.getAttribute("csrfToken") == null) CsrfFilter.renew(session);
        moveFlash(req);
        render(req, res, "login");
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res)
            throws ServletException, IOException {
        HttpSession session = req.getSession(false);
        if (session == null) {
            res.sendRedirect(req.getContextPath() + "/login?expired=1");
            return;
        }
        LoginUser current = (LoginUser) session.getAttribute("currentUser");
        if (current != null) {
            home(req, res, current);
            return;
        }
        String username = req.getParameter("username");
        LoginUser user = auth.authenticate(username, req.getParameter("password"));
        if (user == null) {
            clearFlash(req);
            req.setAttribute("username", username);
            req.setAttribute("errorMessage", "用户名或密码错误");
            render(req, res, "login");
            return;
        }
        req.changeSessionId();
        CsrfFilter.renew(session);
        session.setAttribute("currentUser", user);
        home(req, res, user);
    }
}
