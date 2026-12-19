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
            // 读取 csrfToken 会触发容器解析 multipart。先处理图书表单的超限与格式错误。
            String path = req.getServletPath();
            String type = req.getContentType();
            boolean excel = "/admin/books/import".equals(path);
            if ((excel || "/admin/books/create".equals(path) || "/admin/books/update".equals(path))
                    && type != null && type.regionMatches(true, 0, "multipart/form-data", 0, 19)) {
                try {
                    req.getParts();
                } catch (IllegalStateException e) {
                    req.setAttribute("inputError", excel ? "Excel 文件不能超过 2 MB，请拆分后重试。"
                            : "上传内容过大，请选择不超过 2 MB 的封面。");
                    res.sendError(400);
                    return;
                } catch (ServletException | IOException e) {
                    req.setAttribute("inputError", "文件上传失败，请重新选择文件后再试。");
                    res.sendError(400);
                    return;
                }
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
