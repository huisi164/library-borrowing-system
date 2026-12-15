package com.example.library.servlet;

import com.example.library.dto.LoginUser;
import javax.servlet.http.HttpServletRequest;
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
