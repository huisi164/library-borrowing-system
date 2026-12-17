package com.example.library.servlet;

import com.example.library.dao.impl.JdbcBookDao;
import com.example.library.dao.impl.JdbcBorrowRecordDao;
import com.example.library.dto.LoginUser;
import com.example.library.entity.Role;
import com.example.library.exception.BusinessException;
import com.example.library.exception.DataAccessException;
import com.example.library.exception.NotFoundException;
import com.example.library.service.BorrowRecordService;
import java.io.IOException;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet("/loans/borrow")
public final class BorrowServlet extends BaseServlet {
    private final BorrowRecordService service =
            new BorrowRecordService(new JdbcBookDao(), new JdbcBorrowRecordDao());

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        LoginUser user = ServletSupport.requireRole(req, res, Role.READER);
        if (user == null) {
            return;
        }
        Long bookId = ServletSupport.parsePositiveLong(req.getParameter("bookId"));
        if (bookId == null) {
            res.sendError(HttpServletResponse.SC_BAD_REQUEST, "bookId 必须是正整数");
            return;
        }
        try {
            // 借阅人只取自 Session，忽略请求里的任何 userId。
            service.borrow(user.getId(), bookId);
            flash(req, "success", "借阅成功");
            res.sendRedirect(req.getContextPath() + "/loans");
        } catch (NotFoundException e) {
            res.sendError(HttpServletResponse.SC_NOT_FOUND, e.getMessage());
        } catch (BusinessException e) {
            flash(req, "error", e.getMessage());
            res.sendRedirect(req.getContextPath() + "/loans");
        } catch (DataAccessException e) {
            log("借阅失败 bookId=" + bookId, e);
            throw new ServletException("借阅失败", e);
        }
    }
}
