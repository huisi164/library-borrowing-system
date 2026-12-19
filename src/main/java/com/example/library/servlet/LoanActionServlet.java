package com.example.library.servlet;

import com.example.library.entity.Role;
import com.example.library.exception.BusinessException;
import com.example.library.service.CounterService;
import java.io.IOException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet({"/loans/cancel", "/loans/renew"})
public final class LoanActionServlet extends BaseServlet {
    private final CounterService service = new CounterService();

    @Override protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
        var user = ServletSupport.requireRole(req, res, Role.READER);
        if (user == null) return;
        boolean cancel = "/loans/cancel".equals(req.getServletPath());
        Long id = ServletSupport.parsePositiveLong(req.getParameter(cancel ? "holdId" : "recordId"));
        String days = req.getParameter("days");
        String used = req.getParameter("used");
        if (id == null || (!cancel && (days == null || !days.matches("[1-7]") || used == null || !used.matches("[0-2]")))) {
            res.sendError(400, "记录编号或续借参数有误");
            return;
        }
        try {
            if (cancel) {
                service.cancel(user.getId(), id);
                flash(req, "success", "申请已取消，库存和名额已释放");
            } else {
                String text = service.renew(user.getId(), id, Integer.parseInt(days), Integer.parseInt(used));
                flash(req, "success", text);
            }
        } catch (BusinessException e) {
            flash(req, "error", e.getMessage());
        }
        res.sendRedirect(req.getContextPath() + "/loans");
    }
}
