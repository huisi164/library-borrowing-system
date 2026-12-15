package com.example.library.servlet;

import com.example.library.dao.impl.JdbcBookDao;
import com.example.library.dao.impl.JdbcBorrowRecordDao;
import com.example.library.dto.LoginUser;
import com.example.library.exception.DataAccessException;
import com.example.library.service.BorrowRecordService;
import java.io.IOException;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet("/loans")
public final class LoansServlet extends BaseServlet {
    private final BorrowRecordService service =
            new BorrowRecordService(new JdbcBookDao(), new JdbcBorrowRecordDao());

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        LoginUser user = ServletSupport.currentUser(req);
        if (user == null) {
            res.sendRedirect(req.getContextPath() + "/login?expired=1");
            return;
        }
        try {
            req.setAttribute("borrowRecords", service.listForReader(user.getId()));
        } catch (DataAccessException e) {
            log("加载读者借阅记录失败", e);
            throw new ServletException("加载借阅记录失败", e);
        }
        moveFlash(req);
        render(req, res, "reader/loans");
    }
}
