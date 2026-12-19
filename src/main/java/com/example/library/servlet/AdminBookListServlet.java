package com.example.library.servlet;

import com.example.library.dto.BookPage;
import com.example.library.exception.DataAccessException;
import com.example.library.exception.ValidationException;
import com.example.library.filter.CsrfFilter;
import com.example.library.service.BookService;
import com.example.library.service.CatalogService;
import java.io.IOException;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

/** 管理员图书列表：上架与下架图书都列出，支持可选的 q 过滤。 */
@WebServlet("/admin/books")
public final class AdminBookListServlet extends BaseServlet {
    private final CatalogService catalog = new CatalogService();
    private final BookService service = new BookService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        if (!AdminGuard.ensure(req, res)) {
            return;
        }
        String keyword = req.getParameter("q");
        BookPage page;
        try {
            page = service.searchForAdmin(keyword, req.getParameter("page"), req.getParameter("categoryId"),
                    req.getParameter("shelf"));
            req.setAttribute("shelf", req.getParameter("shelf"));
            req.setAttribute("categories", catalog.categories());
            req.setAttribute("categoryId", req.getParameter("categoryId"));
        } catch (ValidationException e) {
            clearFlash(req);
            req.setAttribute("inputError", e.getMessage());
            res.sendError(HttpServletResponse.SC_BAD_REQUEST);
            return;
        } catch (DataAccessException e) {
            log("管理员检索图书失败 keyword=" + keyword, e);
            throw new ServletException("检索图书失败", e);
        }
        HttpSession session = req.getSession();
        if (session.getAttribute("csrfToken") == null) {
            CsrfFilter.renew(session);
        }
        req.setAttribute("books", page.books());
        req.setAttribute("bookCount", page.total());
        req.setAttribute("pageNumber", page.number());
        req.setAttribute("totalPages", page.pages());
        req.setAttribute("bookListPath", "/admin/books");
        req.setAttribute("keyword", keyword == null ? "" : keyword.strip());
        moveFlash(req);
        render(req, res, "admin/books");
    }
}
