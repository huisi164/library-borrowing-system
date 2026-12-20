package com.example.library.servlet;

import com.example.library.dto.BookForm;
import com.example.library.exception.BusinessException;
import com.example.library.exception.DataAccessException;
import com.example.library.exception.NotFoundException;
import com.example.library.exception.ValidationException;
import com.example.library.filter.CsrfFilter;
import com.example.library.service.BookService;
import com.example.library.service.BookCover;
import com.example.library.entity.Book;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.http.Part;
import com.example.library.service.CatalogService;
import java.io.IOException;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

/** 新增（POST /admin/books/create）与更新（POST /admin/books/update）共用的提交入口。 */
@MultipartConfig(maxFileSize = BookCover.MAX_BYTES, maxRequestSize = BookCover.MAX_BYTES + 65536)
@WebServlet({"/admin/books/create", "/admin/books/update"})
public final class AdminBookSaveServlet extends BaseServlet {
    private final CatalogService catalog = new CatalogService();
    private final BookService service = new BookService();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        if (!AdminGuard.ensure(req, res)) {
            return;
        }
        boolean editing = "/admin/books/update".equals(req.getServletPath());
        BookForm form = new BookForm();
        form.setTitle(req.getParameter("title"));
        form.setCategoryId(req.getParameter("categoryId"));
        form.setAuthor(req.getParameter("author"));
        form.setTotalCopies(req.getParameter("totalCopies"));

        form.setIsbn(req.getParameter("isbn"));
        form.setPublisher(req.getParameter("publisher"));
        form.setPublishedOn(req.getParameter("publishedOn"));
        form.setMinScore(req.getParameter("minScore"));
        Long bookId = null;
        if (editing) {
            bookId = ServletSupport.parsePositiveLong(req.getParameter("bookId"));
            if (bookId == null) {
                clearFlash(req);
                req.setAttribute("inputError", "图书编号必须是正整数，请重新选择图书。");
                res.sendError(HttpServletResponse.SC_BAD_REQUEST);
                return;
            }
            form.setBookId(String.valueOf(bookId));
            form.setOnsiteCopies(req.getParameter("onsiteCopies"));
            form.setStockSnapshot(req.getParameter("stockSnapshot"));
        }

        try {
            String type = req.getContentType();
            if (type != null && type.regionMatches(true, 0, "multipart/form-data", 0, 19)) {
                Part cover = req.getPart("cover");
                if (cover != null && (cover.getSize() > 0
                        || (cover.getSubmittedFileName() != null && !cover.getSubmittedFileName().isEmpty()))) {
                    try (var input = cover.getInputStream()) {
                        form.setCoverUpload(input.readNBytes(BookCover.MAX_BYTES + 1));
                    }
                }
            }
            form.setRemoveCover(editing && "1".equals(req.getParameter("removeCover")));
            if (editing) {
                service.update(bookId, form);
            } else {
                service.create(form);
            }
            flash(req, "success", editing ? "图书信息已更新" : "图书已新增，初始可借数等于总册数");
            res.sendRedirect(BookListReturn.url(req));
        } catch (ValidationException e) {
            HttpSession session = req.getSession();
            if (session.getAttribute("csrfToken") == null) {
                CsrfFilter.renew(session);
            }
            clearFlash(req);
            res.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            if (editing) {
                // 冲突后展示最新库存，不能以旧数量配新快照再次提交。
                try {
                    Book original = service.requireBook(bookId);
                    req.setAttribute("hasCover", original.isCoverPresent());
                    var stock = service.stock(bookId);
                    req.setAttribute("stock", stock);
                    form.setTotalCopies(String.valueOf(stock.total()));
                    if (!stock.snapshot().equals(form.getStockSnapshot()) || form.getOnsiteCopies() == null) {
                        form.setOnsiteCopies(String.valueOf(stock.onsite()));
                    }
                } catch (NotFoundException gone) {
                    res.sendError(HttpServletResponse.SC_NOT_FOUND, gone.getMessage());
                    return;
                } catch (DataAccessException gone) {
                    log("回填图书失败 bookId=" + bookId, gone);
                    res.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
                    return;
                }
            }
            req.setAttribute("categories", catalog.categories());
            req.setAttribute("bookForm", form);
            req.setAttribute("errorMessage", e.getMessage()
                    + (form.getCoverUpload() == null ? "" : "。请重新选择封面后保存。"));
            render(req, res, "admin/book-form");
        } catch (NotFoundException e) {
            res.sendError(HttpServletResponse.SC_NOT_FOUND, e.getMessage());
        } catch (BusinessException e) {
            flash(req, "error", e.getMessage());
            res.sendRedirect(BookListReturn.url(req));
        } catch (DataAccessException e) {
            log("保存图书失败 editing=" + editing + " bookId=" + bookId, e);
            throw new ServletException("保存图书失败", e);
        }
    }
}
