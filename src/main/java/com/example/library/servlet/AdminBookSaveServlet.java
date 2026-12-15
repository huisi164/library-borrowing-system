package com.example.library.servlet;

import com.example.library.dto.BookForm;
import com.example.library.exception.BusinessException;
import com.example.library.exception.DataAccessException;
import com.example.library.exception.NotFoundException;
import com.example.library.filter.CsrfFilter;
import com.example.library.service.BookService;
import java.io.IOException;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

/** 新增（POST /admin/books/create）与更新（POST /admin/books/update）共用的提交入口。 */
@WebServlet({"/admin/books/create", "/admin/books/update"})
public final class AdminBookSaveServlet extends BaseServlet {
    private final BookService service = new BookService();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        if (!AdminGuard.ensure(req, res)) {
            return;
        }
        boolean editing = "/admin/books/update".equals(req.getServletPath());
        BookForm form = new BookForm();
        form.setTitle(req.getParameter("title"));
        form.setAuthor(req.getParameter("author"));
        form.setTotalCopies(req.getParameter("totalCopies"));

        Long bookId = null;
        if (editing) {
            bookId = ServletSupport.parsePositiveLong(req.getParameter("bookId"));
            if (bookId == null) {
                res.sendError(HttpServletResponse.SC_BAD_REQUEST, "bookId 必须是正整数");
                return;
            }
            form.setBookId(String.valueOf(bookId));
        }

        try {
            if (editing) {
                service.update(bookId, form);
            } else {
                service.create(form);
            }
            flash(req, "success", editing ? "图书信息已更新" : "图书已新增，初始可借数等于总册数");
            res.sendRedirect(req.getContextPath() + "/admin/books");
        } catch (com.example.library.exception.ValidationException e) {
            HttpSession session = req.getSession();
            if (session.getAttribute("csrfToken") == null) {
                CsrfFilter.renew(session);
            }
            req.setAttribute("bookForm", form);
            req.setAttribute("errorMessage", e.getMessage());
            res.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            render(req, res, "admin/book-form");
        } catch (NotFoundException e) {
            res.sendError(HttpServletResponse.SC_NOT_FOUND, e.getMessage());
        } catch (BusinessException e) {
            flash(req, "error", e.getMessage());
            res.sendRedirect(req.getContextPath() + "/admin/books");
        } catch (DataAccessException e) {
            log("保存图书失败 editing=" + editing + " bookId=" + bookId, e);
            throw new ServletException("保存图书失败", e);
        }
    }
}
