package com.example.library.servlet;

import com.example.library.dto.LoginUser;
import com.example.library.entity.Role;
import java.io.IOException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * 管理端入口的统一守卫。A 的 AuthFilter 合并后仍然保留这层校验，避免路由先于过滤器放行。
 */
final class AdminGuard {
    private AdminGuard() {}

    static boolean ensure(HttpServletRequest request, HttpServletResponse response) throws IOException {
        LoginUser user = ServletSupport.currentUser(request);
        if (user == null) {
            response.sendRedirect(request.getContextPath() + "/login?expired=1");
            return false;
        }
        if (user.getRole() != Role.ADMIN) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return false;
        }
        return true;
    }
}
