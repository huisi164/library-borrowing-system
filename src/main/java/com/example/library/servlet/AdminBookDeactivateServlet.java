package com.example.library.servlet;

import com.example.library.exception.BusinessException;
import com.example.library.exception.DataAccessException;
import com.example.library.exception.NotFoundException;
import com.example.library.service.BookService;
import java.io.IOException;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/** 上下架图书，已有借阅记录仍可归还。 */
@WebServlet({"/admin/books/deactivate", "/admin/books/activate"})
public final class AdminBookDeactivateServlet extends BaseServlet {
    private final BookService service = new BookService();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        if (!AdminGuard.ensure(req, res)) {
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
            if ("/admin/books/activate".equals(req.getServletPath())) {
                service.activate(bookId);
                flash(req, "success", "图书已重新上架");
            } else {
                service.deactivate(bookId);
                flash(req, "success", "图书已下架，读者列表不再展示，已有借阅仍可归还");
            }
        } catch (NotFoundException e) {
            res.sendError(HttpServletResponse.SC_NOT_FOUND, e.getMessage());
            return;
        } catch (BusinessException e) {
            flash(req, "error", e.getMessage());
        } catch (DataAccessException e) {
            log("更新上架状态失败 bookId=" + bookId, e);
            throw new ServletException("更新上架状态失败", e);
        }
        res.sendRedirect(BookListReturn.url(req));
    }
}
