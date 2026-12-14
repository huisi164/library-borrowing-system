package com.example.library.filter;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.servlet.*;
import javax.servlet.http.*;

public final class CsrfFilter extends HttpFilter {
    private static final SecureRandom RANDOM = new SecureRandom();

    public static void renew(HttpSession session) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        session.setAttribute("csrfToken", Base64.getUrlEncoder().withoutPadding().encodeToString(bytes));
    }

    @Override
    protected void doFilter(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        if ("POST".equals(req.getMethod())) {
            HttpSession session = req.getSession(false);
            if (session == null) {
                res.sendRedirect(req.getContextPath() + "/login?expired=1");
                return;
            }
            String expected = (String) session.getAttribute("csrfToken");
            if (expected == null || !expected.equals(req.getParameter("csrfToken"))) {
                res.sendError(403);
                return;
            }
        }
        chain.doFilter(req, res);
    }
}
