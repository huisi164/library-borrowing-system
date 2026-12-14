package com.example.library.filter;

import java.io.IOException;
import javax.servlet.*;
import javax.servlet.http.*;

public final class AuthFilter extends HttpFilter {
    @Override
    protected void doFilter(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        String path = req.getServletPath();
        if (path.equals("/") || path.equals("/index.jsp") || path.equals("/login")
                || path.startsWith("/assets/")) {
            chain.doFilter(req, res);
            return;
        }
        String suffix = "POST".equals(req.getMethod()) ? "?expired=1" : "";
        res.sendRedirect(req.getContextPath() + "/login" + suffix);
    }
}
