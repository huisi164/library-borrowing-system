package com.example.library.filter;

import com.example.library.dao.impl.JdbcReaderDao;
import com.example.library.dto.LoginUser;
import com.example.library.entity.Role;
import java.io.IOException;
import javax.servlet.*;
import javax.servlet.http.*;

public final class AuthFilter extends HttpFilter {
    private final JdbcReaderDao readers = new JdbcReaderDao();

    @Override
    protected void doFilter(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        String path = req.getServletPath();
        if (path.startsWith("/assets/")) {
            chain.doFilter(req, res);
            return;
        }
        res.setHeader("Cache-Control", "no-store");
        if (path.equals("/") || path.equals("/index.jsp") || path.equals("/login") || path.equals("/register")) {
            chain.doFilter(req, res);
            return;
        }
        HttpSession session = req.getSession(false);
        LoginUser user = session == null ? null : (LoginUser) session.getAttribute("currentUser");
        // 已登录的读者可能刚被管理员改名或删除。退出不依赖数据库可用性。
        if (user != null && user.getRole() == Role.READER && !path.equals("/logout")) {
            LoginUser fresh = readers.find(user.getId());
            if (fresh == null) {
                session.invalidate();
                user = null;
            } else if (!fresh.getUsername().equals(user.getUsername())) {
                session.setAttribute("currentUser", fresh);
                user = fresh;
            }
        }
        if (user == null) {
            String suffix = "POST".equals(req.getMethod()) ? "?expired=1" : "";
            res.sendRedirect(req.getContextPath() + "/login" + suffix);
            return;
        }
        boolean readerPath = path.equals("/books") || path.equals("/loans") || path.startsWith("/loans/");
        if ((readerPath && user.getRole() != Role.READER)
                || ((path.equals("/admin") || path.startsWith("/admin/")) && user.getRole() != Role.ADMIN)) {
            res.sendError(403);
            return;
        }
        if (user.getRole() == Role.READER && "GET".equals(req.getMethod())
                && (path.equals("/loans") || path.equals("/messages") || path.equals("/books"))) {
            com.example.library.service.CreditService.refresh(user.getId());
        }
        // B、C 注册同名 Servlet 后，容器会直接匹配它们，交接页自动退出。
        if ("GET".equals(req.getMethod()) && req.getHttpServletMapping().getMappingMatch() == MappingMatch.DEFAULT
                && (path.equals("/books") || path.equals("/admin/books")
                || path.equals("/loans") || path.equals("/admin/loans"))) {
            req.getRequestDispatcher("/WEB-INF/views/welcome.jsp").forward(req, res);
            return;
        }
        chain.doFilter(req, res);
    }
}
