package com.example.library.servlet;

import com.example.library.dao.impl.JdbcBookDao;
import com.example.library.dao.impl.JdbcBorrowRecordDao;
import com.example.library.dto.BorrowRecordPage;
import com.example.library.dto.LoginUser;
import com.example.library.entity.Role;
import com.example.library.exception.DataAccessException;
import com.example.library.exception.ValidationException;
import com.example.library.service.BorrowRecordService;
import java.io.IOException;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet("/admin/loans")
public final class AdminLoansServlet extends BaseServlet {
    private final BorrowRecordService service =
            new BorrowRecordService(new JdbcBookDao(), new JdbcBorrowRecordDao());

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        LoginUser user = ServletSupport.requireRole(req, res, Role.ADMIN);
        if (user == null) {
            return;
        }
        ServletSupport.ensureCsrf(req);
        BorrowRecordPage page;
        try {
            page = service.listForAdmin(req.getParameter("q"),
                    req.getParameter("status"), req.getParameter("page"));
        } catch (ValidationException e) {
            res.sendError(HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
            return;
        } catch (DataAccessException e) {
            log("加载借阅管理列表失败", e);
            throw new ServletException("加载借阅记录失败", e);
        }
        req.setAttribute("overdueCount", service.overdueForAdmin());
        req.setAttribute("borrowRecords", page.getRecords());
        req.setAttribute("totalCount", page.getTotal());
        req.setAttribute("pageNumber", page.getNumber());
        req.setAttribute("totalPages", page.getPages());
        req.setAttribute("keyword", page.getKeyword());
        req.setAttribute("statusFilter", page.getStatus());
        req.setAttribute("listPath", "/admin/loans");
        moveFlash(req);
        render(req, res, "admin/loans");
    }
}
