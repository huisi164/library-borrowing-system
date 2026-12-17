package com.example.library.servlet;

import com.example.library.dao.impl.JdbcBookDao;
import com.example.library.dao.impl.JdbcBorrowRecordDao;
import com.example.library.dto.BorrowRecordView;
import com.example.library.dto.LoginUser;
import com.example.library.entity.Role;
import com.example.library.exception.BusinessException;
import com.example.library.exception.DataAccessException;
import com.example.library.exception.NotFoundException;
import com.example.library.exception.ValidationException;
import com.example.library.service.BorrowRecordService;
import java.io.IOException;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/** 管理员保存应还日期：POST /admin/loans/update */
@WebServlet("/admin/loans/update")
public final class AdminLoanUpdateServlet extends BaseServlet {
    private final BorrowRecordService service =
            new BorrowRecordService(new JdbcBookDao(), new JdbcBorrowRecordDao());

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        LoginUser user = ServletSupport.requireRole(req, res, Role.ADMIN);
        if (user == null) {
            return;
        }
        Long recordId = ServletSupport.parsePositiveLong(req.getParameter("recordId"));
        if (recordId == null) {
            res.sendError(HttpServletResponse.SC_BAD_REQUEST, "recordId 必须是正整数");
            return;
        }
        String rawDueDate = req.getParameter("dueDate");
        try {
            service.updateDueDate(recordId, rawDueDate);
            flash(req, "success", "应还日期已更新");
            res.sendRedirect(req.getContextPath() + "/admin/loans");
        } catch (ValidationException e) {
            // 回填表单并展示具体字段提示，保留用户刚输入的安全字符串
            BorrowRecordView record;
            try {
                record = service.getForEdit(recordId);
            } catch (NotFoundException missing) {
                res.sendError(HttpServletResponse.SC_NOT_FOUND, missing.getMessage());
                return;
            } catch (BusinessException business) {
                flash(req, "error", business.getMessage());
                res.sendRedirect(req.getContextPath() + "/admin/loans");
                return;
            } catch (DataAccessException dataAccess) {
                log("重新读取借阅记录失败 recordId=" + recordId, dataAccess);
                throw new ServletException("读取借阅记录失败", dataAccess);
            }
            ServletSupport.ensureCsrf(req);
            clearFlash(req);
            req.setAttribute("record", record);
            req.setAttribute("dueDateValue", rawDueDate == null ? "" : rawDueDate.trim());
            req.setAttribute("errorMessage", e.getMessage());
            res.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            render(req, res, "admin/loan-edit");
        } catch (NotFoundException e) {
            res.sendError(HttpServletResponse.SC_NOT_FOUND, e.getMessage());
        } catch (BusinessException e) {
            flash(req, "error", e.getMessage());
            res.sendRedirect(req.getContextPath() + "/admin/loans");
        } catch (DataAccessException e) {
            log("修改应还日期失败 recordId=" + recordId, e);
            throw new ServletException("修改应还日期失败", e);
        }
    }
}
