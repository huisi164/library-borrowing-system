package com.example.library.servlet;

import com.example.library.dto.LoginUser;
import com.example.library.entity.Role;
import com.example.library.filter.CsrfFilter;
import java.io.IOException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

final class ServletSupport {
    private ServletSupport() {}

    static LoginUser currentUser(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return null;
        }
        Object value = session.getAttribute("currentUser");
        return value instanceof LoginUser ? (LoginUser) value : null;
    }

    /**
     * 业务入口的角色守卫：未登录转登录页，角色不符直接 403。
     * A 的 AuthFilter 合并后仍保留本层校验，防止直接构造请求绕过过滤器。
     */
    static LoginUser requireRole(HttpServletRequest request, HttpServletResponse response, Role role)
            throws IOException {
        LoginUser user = currentUser(request);
        if (user == null) {
            response.sendRedirect(request.getContextPath() + "/login?expired=1");
            return null;
        }
        if (user.getRole() != role) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return null;
        }
        return user;
    }

    static void ensureCsrf(HttpServletRequest request) {
        HttpSession session = request.getSession();
        if (session.getAttribute("csrfToken") == null) {
            CsrfFilter.renew(session);
        }
    }

    static Long parsePositiveLong(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (!value.matches("[0-9]+")) {
            return null;
        }
        try {
            long parsed = Long.parseLong(value);
            return parsed > 0 ? parsed : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
