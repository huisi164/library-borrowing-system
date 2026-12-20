package com.example.library.filter;

import java.io.IOException;
import javax.servlet.*;
import javax.servlet.http.HttpServletRequest;

public final class EncodingFilter implements Filter {
    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        request.setCharacterEncoding("UTF-8");
        // 静态文件直接发送原始字节，避免 Tomcat 按 Windows 默认编码重新解码 UTF-8。
        if (!(request instanceof HttpServletRequest http && http.getServletPath().startsWith("/assets/"))) {
            response.setCharacterEncoding("UTF-8");
        }
        chain.doFilter(request, response);
    }
}
