package com.example.library.servlet;

import com.example.library.dao.impl.JdbcBookDao;
import com.example.library.dao.impl.JdbcBorrowRecordDao;
import com.example.library.dto.BorrowRecordPage;
import com.example.library.dto.LoginUser;
import com.example.library.entity.Role;
import com.example.library.exception.DataAccessException;
import com.example.library.exception.ValidationException;
import com.example.library.service.BorrowRecordService;
import com.example.library.service.CounterService;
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
        LoginUser user = ServletSupport.requireRole(req, res, Role.READER);
        if (user == null) {
            return;
        }
        ServletSupport.ensureCsrf(req);
        // 读者范围只取 Session 用户 ID，不读取任何客户端传入的 userId。
        BorrowRecordPage page;
        try {
            page = service.listForReader(user.getId(), req.getParameter("q"),
                    req.getParameter("status"), req.getParameter("page"));
        } catch (ValidationException e) {
            res.sendError(HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
            return;
        } catch (DataAccessException e) {
            log("加载读者借阅记录失败 userId=" + user.getId(), e);
            throw new ServletException("加载借阅记录失败", e);
        }
        CounterService counter = new CounterService();
        req.setAttribute("holds", counter.holds(user.getId()));
        req.setAttribute("currentLoans", counter.current(user.getId()));
        req.setAttribute("account",new com.example.library.service.ReaderDesk().overview(user.getId()));
        req.setAttribute("overdueCount", service.overdueForReader(user.getId()));
        req.setAttribute("borrowRecords", page.getRecords());
        req.setAttribute("totalCount", page.getTotal());
        req.setAttribute("pageNumber", page.getNumber());
        req.setAttribute("totalPages", page.getPages());
        req.setAttribute("keyword", page.getKeyword());
        req.setAttribute("statusFilter", page.getStatus());
        req.setAttribute("listPath", "/loans");
        moveFlash(req);
        render(req, res, "reader/loans");
    }
}
