package com.example.library.servlet;

import com.example.library.dao.impl.JdbcReaderDao;
import com.example.library.dto.LoginUser;
import com.example.library.exception.BusinessException;
import com.example.library.exception.NotFoundException;
import com.example.library.service.ReaderService;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;

@WebServlet({"/admin/users", "/admin/users/new", "/admin/users/edit",
        "/admin/users/create", "/admin/users/update", "/admin/users/delete"})
public final class AdminReaderServlet extends BaseServlet {
    private final ReaderService readers = new ReaderService(new JdbcReaderDao());

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        try {
            switch (req.getServletPath()) {
                case "/admin/users" -> {
                    ReaderService.Page page = readers.search(req.getParameter("q"), req.getParameter("page"));
                    req.setAttribute("readers", page.items());
                    req.setAttribute("profiles",new com.example.library.service.ReaderDesk().profiles(page.items()));
                    req.setAttribute("keyword", page.keyword());
                    req.setAttribute("total", page.total());
                    req.setAttribute("number", page.number());
                    req.setAttribute("pages", page.pages());
                    moveFlash(req);
                    render(req, res, "admin/users");
                }
                case "/admin/users/new" -> render(req, res, "admin/reader-form");
                case "/admin/users/edit" -> {
                    LoginUser reader = readers.requireReader(ReaderService.positive(req.getParameter("userId"), "读者编号"));
                    req.setAttribute("userId", reader.getId());
                    req.setAttribute("username", reader.getUsername());
                    render(req, res, "admin/reader-form");
                }
                default -> res.sendError(405);
            }
        } catch (NotFoundException e) {
            res.sendError(404);
        } catch (BusinessException e) {
            badRequest(req, res, e);
        }
    }

    private void badRequest(HttpServletRequest req, HttpServletResponse res, BusinessException e) throws IOException {
        clearFlash(req);
        req.setAttribute("inputError", e.getMessage());
        res.sendError(400);
    }

    private String listUrl(HttpServletRequest req) {
        String q = req.getParameter("q");
        String page = req.getParameter("page");
        String url = req.getContextPath() + "/admin/users";
        if (q == null || page == null) return url;
        if (q.codePointCount(0, q.length()) > 100) throw new BusinessException("搜索词不能超过 100 个字符。");
        return url + "?q=" + URLEncoder.encode(q, StandardCharsets.UTF_8)
                + "&page=" + ReaderService.positive(page, "页码");
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        String path = req.getServletPath();
        boolean create = path.equals("/admin/users/create");
        boolean delete = path.equals("/admin/users/delete");
        if (!create && !delete && !path.equals("/admin/users/update")) {
            res.sendError(405);
            return;
        }
        Long id;
        String back;
        try {
            id = create ? null : ReaderService.positive(req.getParameter("userId"), "读者编号");
            back = listUrl(req);
        } catch (BusinessException e) {
            badRequest(req, res, e);
            return;
        }
        String name = req.getParameter("username");
        try {
            if (delete) {
                LoginUser current = (LoginUser) req.getSession().getAttribute("currentUser");
                readers.delete(id, current.getId());
                flash(req, "success", "读者已删除。");
            } else if (create) {
                readers.register(name, req.getParameter("password"), req.getParameter("confirmPassword"));
                flash(req, "success", "读者已新增。");
            } else {
                readers.rename(id, name);
                flash(req, "success", "读者信息已更新。");
            }
        } catch (NotFoundException e) {
            res.sendError(404);
            return;
        } catch (BusinessException e) {
            if (!delete) {
                clearFlash(req);
                req.setAttribute("errorMessage", e.getMessage());
                req.setAttribute("username", name);
                req.setAttribute("userId", id);
                res.setStatus(400);
                render(req, res, "admin/reader-form");
                return;
            }
            flash(req, "error", e.getMessage());
        }
        res.sendRedirect(back);
    }
}
