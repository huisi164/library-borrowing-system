package com.example.library.servlet;

import com.example.library.entity.Role;
import com.example.library.exception.BusinessException;
import com.example.library.service.ReaderDesk;
import java.io.IOException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet("/loans/code")
public final class LoanCodeServlet extends BaseServlet {
    @Override protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
        var user = ServletSupport.requireRole(req,res,Role.READER);
        if (user == null) return;
        try {
            new ReaderDesk().issue(user.getId());
            flash(req,"success","借阅码已生成，请妥善保管");
        } catch (BusinessException e) {
            flash(req,"error",e.getMessage());
        }
        res.sendRedirect(req.getContextPath()+"/loans");
    }
}
