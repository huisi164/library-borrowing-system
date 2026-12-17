package com.example.library.servlet;

import com.example.library.dao.impl.JdbcBookDao;
import com.example.library.dao.impl.JdbcBorrowRecordDao;
import com.example.library.exception.BusinessException;
import com.example.library.service.BorrowRecordService;
import java.io.IOException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/** 只允许管理员维护逾期记录上的站内催还留言。 */
@WebServlet("/admin/loans/reminder")
public final class AdminReminderServlet extends BaseServlet {
    private final BorrowRecordService service = new BorrowRecordService(new JdbcBookDao(), new JdbcBorrowRecordDao());

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
        if (!AdminGuard.ensure(req, res)) return;
        Long id = ServletSupport.parsePositiveLong(req.getParameter("recordId"));
        if (id == null) {
            res.sendError(400, "借阅编号必须是正整数");
            return;
        }
        try {
            service.changeReminder(id, req.getParameter("action"), req.getParameter("message"));
            flash(req, "success", "催还留言已更新");
        } catch (BusinessException e) {
            flash(req, "error", e.getMessage());
        }
        res.sendRedirect(req.getContextPath() + "/admin/loans?status=overdue");
    }
}
