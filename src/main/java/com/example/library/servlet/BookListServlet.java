package com.example.library.servlet;

import com.example.library.dto.BookPage;
import com.example.library.service.ReaderBooks;
import com.example.library.dao.impl.JdbcBookDao;
import com.example.library.dao.impl.JdbcBorrowRecordDao;
import com.example.library.service.BorrowRecordService;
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

/** 读者图书检索：只展示上架图书与可借册数。 */
@WebServlet("/books")
public final class BookListServlet extends BaseServlet {
    private final CatalogService catalog = new CatalogService();
    private final BorrowRecordService loans = new BorrowRecordService(new JdbcBookDao(), new JdbcBorrowRecordDao());
    private final BookService service = new BookService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        String keyword = req.getParameter("q");
        BookPage page;
        try {
            page = service.searchForReader(keyword, req.getParameter("page"), req.getParameter("categoryId"));
            long uid = ServletSupport.currentUser(req).getId();
            req.setAttribute("readerBooks", ReaderBooks.load(uid, page.books()));
            req.setAttribute("categories", catalog.categories());
            req.setAttribute("categoryId", req.getParameter("categoryId"));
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
        req.setAttribute("overdueCount", loans.overdueForReader(ServletSupport.currentUser(req).getId()));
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
