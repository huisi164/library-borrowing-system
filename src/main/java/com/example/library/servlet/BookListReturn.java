package com.example.library.servlet;

import com.example.library.service.BookService;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import javax.servlet.http.HttpServletRequest;

/** 只拼接允许的筛选字段，返回地址固定为本应用图书列表。 */
final class BookListReturn {
    private BookListReturn() {}

    static String url(HttpServletRequest req) {
        return url(req, "/admin/books");
    }

    static String url(HttpServletRequest req, String path) {
        String target = req.getContextPath() + path;
        Long page = ServletSupport.parsePositiveLong(req.getParameter("page"));
        String keyword = req.getParameter("q");
        if (page != null && keyword != null && keyword.length() <= BookService.MAX_KEYWORD_LENGTH) {
            target += "?q=" + URLEncoder.encode(keyword, StandardCharsets.UTF_8) + "&page=" + page;
            String shelf = req.getParameter("shelf");
            if ("on".equals(shelf) || "off".equals(shelf)) target += "&shelf=" + shelf;
            String filter = req.getParameter("filterCategoryId");
            Long categoryId = ServletSupport.parsePositiveLong(filter == null ? req.getParameter("categoryId") : filter);
            if (categoryId != null) target += "&categoryId=" + categoryId;
        }
        return target;
    }
}
