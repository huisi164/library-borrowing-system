package com.example.library.servlet;

import com.example.library.dao.impl.JdbcBookDao;
import com.example.library.dao.impl.JdbcBorrowRecordDao;
import com.example.library.dto.BorrowRecordView;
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

/** 管理员编辑应还日期表单：GET /admin/loans/edit?recordId=... */
@WebServlet("/admin/loans/edit")
public final class AdminLoanEditServlet extends BaseServlet {
    private final BorrowRecordService service =
            new BorrowRecordService(new JdbcBookDao(), new JdbcBorrowRecordDao());

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        LoginUser user = ServletSupport.requireRole(req, res, Role.ADMIN);
        if (user == null) {
            return;
        }
        Long recordId = ServletSupport.parsePositiveLong(req.getParameter("recordId"));
        if (recordId == null) {
            res.sendError(HttpServletResponse.SC_BAD_REQUEST, "recordId 必须是正整数");
            return;
        }
        ServletSupport.ensureCsrf(req);
        BorrowRecordView record;
        try {
            record = service.getForEdit(recordId);
        } catch (NotFoundException e) {
            res.sendError(HttpServletResponse.SC_NOT_FOUND, e.getMessage());
            return;
        } catch (BusinessException e) {
            flash(req, "error", e.getMessage());
            res.sendRedirect(req.getContextPath() + "/admin/loans");
            return;
        } catch (DataAccessException e) {
            log("打开编辑应还日期页失败 recordId=" + recordId, e);
            throw new ServletException("读取借阅记录失败", e);
        }
        req.setAttribute("record", record);
        req.setAttribute("dueDateValue", record.getDueDateText());
        moveFlash(req);
        render(req, res, "admin/loan-edit");
    }
}
