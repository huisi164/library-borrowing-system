package com.example.library.servlet;

import com.example.library.dto.BookPage;
import com.example.library.exception.DataAccessException;
import com.example.library.exception.ValidationException;
import com.example.library.filter.CsrfFilter;
import com.example.library.service.BookService;
import java.io.IOException;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

/** 读者图书检索：只展示上架图书与可借册数。 */
@WebServlet("/books")
public final class BookListServlet extends BaseServlet {
    private final BookService service = new BookService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        String keyword = req.getParameter("q");
        BookPage page;
        try {
            page = service.searchForReader(keyword, req.getParameter("page"));
        } catch (ValidationException e) {
            clearFlash(req);
            req.setAttribute("inputError", e.getMessage());
            res.sendError(HttpServletResponse.SC_BAD_REQUEST);
            return;
        } catch (DataAccessException e) {
            log("检索图书失败 keyword=" + keyword, e);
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
        req.setAttribute("bookListPath", "/books");
        req.setAttribute("keyword", keyword == null ? "" : keyword.strip());
        moveFlash(req);
        render(req, res, "reader/books");
    }
}
