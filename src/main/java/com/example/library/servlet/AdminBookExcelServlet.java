package com.example.library.servlet;

import com.example.library.dto.BookImport;
import com.example.library.exception.BusinessException;
import com.example.library.exception.DataAccessException;
import com.example.library.exception.ValidationException;
import com.example.library.service.BookExcel;
import com.example.library.service.BookImportService;
import java.io.IOException;
import java.io.Serializable;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import javax.servlet.ServletException;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import javax.servlet.http.Part;

/** 管理员下载、预检和确认入口。每个会话只保留最近一次有效预览。 */
@WebServlet({"/admin/books/import", "/admin/books/export", "/admin/books/template"})
@MultipartConfig(maxFileSize = BookExcel.MAX_BYTES, maxRequestSize = BookExcel.MAX_BYTES + 65536)
public final class AdminBookExcelServlet extends BaseServlet {
    private static final String IMPORT = "/admin/books/import";
    private static final String PENDING = AdminBookExcelServlet.class.getName() + ".pending";
    private static final Duration LIFETIME = Duration.ofMinutes(10);
    private final BookExcel excel = new BookExcel();
    private final BookImportService service = new BookImportService();

    private record Preview(String token, long userId, Instant expires, BookImport batch) implements Serializable {}

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        if (!AdminGuard.ensure(req, res)) return;
        if (IMPORT.equals(req.getServletPath())) {
            ServletSupport.ensureCsrf(req);
            show(req, res);
            return;
        }
        boolean template = "/admin/books/template".equals(req.getServletPath());
        boolean example = "1".equals(req.getParameter("example"));
        String filename = template ? (example ? "图书导入示例" : "图书导入模板") : "图书清单";
        res.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        res.setHeader("X-Content-Type-Options", "nosniff");
        res.setHeader("Content-Disposition", "attachment; filename=\"books.xlsx\"; filename*=UTF-8''"
                + URLEncoder.encode(filename, StandardCharsets.UTF_8) + ".xlsx");
        try {
            if (template) {
                excel.template(res.getOutputStream(), example);
            } else {
                excel.export(req.getParameter("q"), req.getParameter("categoryId"),
                        req.getParameter("shelf"), res.getOutputStream());
            }
        } catch (ValidationException e) {
            res.reset();
            res.setHeader("Cache-Control", "no-store");
            req.setAttribute("inputError", e.getMessage());
            res.sendError(400);
        } catch (DataAccessException e) {
            if (!res.isCommitted()) res.reset();
            throw new ServletException("生成图书表格失败", e);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        if (!AdminGuard.ensure(req, res)) return;
        if (!IMPORT.equals(req.getServletPath())) {
            res.sendError(405);
            return;
        }
        HttpSession session = req.getSession();
        long userId = ServletSupport.currentUser(req).getId();
        try {
            String action = req.getParameter("action");
            if ("confirm".equals(action) || "cancel".equals(action)) {
                BookImport batch = consume(session, userId, req.getParameter("previewToken"));
                if ("cancel".equals(action)) {
                    res.sendRedirect(BookListReturn.url(req).replace("/admin/books", IMPORT));
                    return;
                }
                service.confirm(batch);
                flash(req, "success", "已导入 " + batch.additions() + " 种图书，共 " + batch.copies()
                        + " 册，跳过 " + batch.skipped() + " 条重复记录");
                res.sendRedirect(BookListReturn.url(req));
                return;
            }
            if (!"preview".equals(action)) throw new BusinessException("请选择文件并重新检查");
            session.removeAttribute(PENDING);
            BookImport batch = service.preview(upload(req));
            req.setAttribute("batch", batch);
            if (batch.ready()) {
                String token = UUID.randomUUID().toString();
                session.setAttribute(PENDING, new Preview(token, userId, Instant.now().plus(LIFETIME), batch));
                req.setAttribute("previewToken", token);
            }
        } catch (BusinessException e) {
            res.setStatus(400);
            req.setAttribute("errorMessage", e.getMessage());
        } catch (DataAccessException e) {
            log("图书导入失败", e);
            res.setStatus(500);
            req.setAttribute("errorMessage", "数据库操作未完成，请先核对图书列表后重新检查文件");
        }
        show(req, res);
    }

    private void show(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        render(req, res, "admin/book-import");
    }

    private static byte[] upload(HttpServletRequest req) throws IOException, ServletException {
        String type = req.getContentType();
        if (type == null || !type.toLowerCase(Locale.ROOT).startsWith("multipart/form-data")) {
            throw new BusinessException("请选择 .xlsx 文件后再检查");
        }
        Part file = req.getPart("file");
        if (file == null || file.getSubmittedFileName() == null
                || !file.getSubmittedFileName().toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            throw new BusinessException("请选择 .xlsx 文件，旧版 .xls 请先另存为 .xlsx");
        }
        try (var input = file.getInputStream()) {
            return input.readNBytes(BookExcel.MAX_BYTES + 1);
        }
    }

    // 确认只接受当前登录管理员的一次性编号，拒绝刷新重放及过期页面。
    private static BookImport consume(HttpSession session, long userId, String token) {
        synchronized (session) {
            Preview pending = (Preview) session.getAttribute(PENDING);
            if (pending == null || !pending.token().equals(token) || pending.userId() != userId) {
                throw new BusinessException("预览已失效或已经处理，请重新检查文件");
            }
            session.removeAttribute(PENDING);
            if (!Instant.now().isBefore(pending.expires())) {
                throw new BusinessException("预览已过期，请重新检查文件");
            }
            return pending.batch();
        }
    }
}
