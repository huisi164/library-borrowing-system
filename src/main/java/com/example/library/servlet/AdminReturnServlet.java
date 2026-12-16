package com.example.library.servlet;

import com.example.library.dao.impl.JdbcBookDao;
import com.example.library.dao.impl.JdbcBorrowRecordDao;
import com.example.library.dto.LoginUser;
import com.example.library.exception.BusinessException;
import com.example.library.exception.DataAccessException;
import com.example.library.exception.NotFoundException;
import com.example.library.service.BorrowRecordService;
import java.io.IOException;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet("/admin/loans/return")
public final class AdminReturnServlet extends BaseServlet {
    private final BorrowRecordService service =
            new BorrowRecordService(new JdbcBookDao(), new JdbcBorrowRecordDao());

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        LoginUser user = ServletSupport.currentUser(req);
        if (user == null) {
            res.sendRedirect(req.getContextPath() + "/login?expired=1");
            return;
        }
        Long recordId = ServletSupport.parsePositiveLong(req.getParameter("recordId"));
        if (recordId == null) {
            res.sendError(HttpServletResponse.SC_BAD_REQUEST, "recordId 必须是正整数");
            return;
        }
        try {
            service.returnBook(recordId);
            flash(req, "success", "归还成功");
            res.sendRedirect(req.getContextPath() + "/admin/loans");
        } catch (NotFoundException e) {
            res.sendError(HttpServletResponse.SC_NOT_FOUND, e.getMessage());
        } catch (BusinessException e) {
            flash(req, "error", e.getMessage());
            res.sendRedirect(req.getContextPath() + "/admin/loans");
        } catch (DataAccessException e) {
            log("归还失败 recordId=" + recordId, e);
            throw new ServletException("归还失败", e);
        }
    }
}
