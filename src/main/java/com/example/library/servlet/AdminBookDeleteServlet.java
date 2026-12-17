package com.example.library.servlet;

import com.example.library.exception.BusinessException;
import com.example.library.exception.DataAccessException;
import com.example.library.exception.NotFoundException;
import com.example.library.service.BookService;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/** 删除图书：POST /admin/books/delete，只删除没有任何借阅历史的图书，存在历史时提示改用下架。 */
@WebServlet("/admin/books/delete")
public final class AdminBookDeleteServlet extends BaseServlet {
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
            service.delete(bookId);
            flash(req, "success", "图书已删除");
        } catch (NotFoundException e) {
            res.sendError(HttpServletResponse.SC_NOT_FOUND, e.getMessage());
            return;
        } catch (BusinessException e) {
            flash(req, "error", e.getMessage());
        } catch (DataAccessException e) {
            log("删除图书失败 bookId=" + bookId, e);
            throw new ServletException("删除图书失败", e);
        }
        String target = req.getContextPath() + "/admin/books";
        Long page = ServletSupport.parsePositiveLong(req.getParameter("page"));
        String keyword = req.getParameter("q");
        if (page != null && keyword != null && keyword.length() <= BookService.MAX_KEYWORD_LENGTH) {
            target += "?q=" + URLEncoder.encode(keyword, StandardCharsets.UTF_8) + "&page=" + page;
            Long categoryId = ServletSupport.parsePositiveLong(req.getParameter("categoryId"));
            if (categoryId != null) target += "&categoryId=" + categoryId;
        }
        res.sendRedirect(target);
    }
}
