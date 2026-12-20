package com.example.library.servlet;

import com.example.library.exception.BusinessException;
import com.example.library.service.ReaderDesk;
import java.io.IOException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;

@WebServlet("/admin/account")
public final class AdminAccountServlet extends BaseServlet {
    private final ReaderDesk service = new ReaderDesk();

    @Override protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
        if (!AdminGuard.ensure(req,res)) return;
        Long uid = ServletSupport.parsePositiveLong(req.getParameter("userId"));
        if (uid == null) { res.sendError(400); return; }
        try {
            switch (String.valueOf(req.getParameter("action"))) {
                case "credit" -> {
                    String credit = req.getParameter("credit");
                    if (credit == null || !credit.matches("[1-5]")) throw new BusinessException("请选择 1 至 5 分");
                    service.adjust(uid,Integer.parseInt(credit));
                    flash(req,"success","信誉分已保存");
                }
                case "revoke" -> {
                    service.revoke(uid,req.getParameter("code"));
                    flash(req,"success","旧码已注销，读者可以重新申请");
                }
                default -> throw new BusinessException("未知操作");
            }
        } catch (BusinessException e) { flash(req,"error",e.getMessage()); }
        res.sendRedirect(req.getContextPath()+"/admin/users");
    }
}
