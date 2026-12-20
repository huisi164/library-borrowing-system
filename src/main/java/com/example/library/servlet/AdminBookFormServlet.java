package com.example.library.servlet;

import com.example.library.dto.BookForm;
import com.example.library.entity.Book;
import com.example.library.exception.DataAccessException;
import com.example.library.exception.NotFoundException;
import com.example.library.filter.CsrfFilter;
import com.example.library.service.BookService;
import com.example.library.service.CatalogService;
import java.io.IOException;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

/** 新增和编辑共用的表单页：GET /admin/books/new 与 GET /admin/books/edit?bookId=。 */
@WebServlet({"/admin/books/new", "/admin/books/edit"})
public final class AdminBookFormServlet extends BaseServlet {
    private final CatalogService catalog = new CatalogService();
    private final BookService service = new BookService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        if (!AdminGuard.ensure(req, res)) {
            return;
        }
        req.setAttribute("categories", catalog.categories());
        HttpSession session = req.getSession();
        if (session.getAttribute("csrfToken") == null) {
            CsrfFilter.renew(session);
        }
        if (!"/admin/books/edit".equals(req.getServletPath())) {
            req.setAttribute("bookForm", BookForm.empty());
            moveFlash(req);
            render(req, res, "admin/book-form");
            return;
        }
        Long bookId = ServletSupport.parsePositiveLong(req.getParameter("bookId"));
        if (bookId == null) {
            clearFlash(req);
            req.setAttribute("inputError", "图书编号必须是正整数，请重新选择图书。");
            res.sendError(HttpServletResponse.SC_BAD_REQUEST);
            return;
        }
        try {
            Book book = service.requireBook(bookId);
            req.setAttribute("hasCover", book.isCoverPresent());
            BookForm form = BookForm.of(book.getId(), book.getTitle(), book.getAuthor(), book.getTotalCopies());
            var stock = service.stock(bookId);
            req.setAttribute("stock", stock);
            form.setOnsiteCopies(String.valueOf(stock.onsite()));
            form.setIsbn(book.getIsbn());
            form.setPublisher(book.getPublisher());
            if (book.getPublishedOn() != null) form.setPublishedOn(book.getPublishedOn().toString());
            form.setMinScore(String.valueOf(book.getMinScore()));
            if (book.getCategoryId() != null) form.setCategoryId(book.getCategoryId().toString());
            req.setAttribute("bookForm", form);
        } catch (NotFoundException e) {
            res.sendError(HttpServletResponse.SC_NOT_FOUND, e.getMessage());
            return;
        } catch (DataAccessException e) {
            log("读取图书失败 bookId=" + bookId, e);
            throw new ServletException("读取图书失败", e);
        }
        moveFlash(req);
        render(req, res, "admin/book-form");
    }
}
