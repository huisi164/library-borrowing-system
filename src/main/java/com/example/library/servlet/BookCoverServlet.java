package com.example.library.servlet;

import com.example.library.dto.LoginUser;
import com.example.library.service.BookService;
import java.io.IOException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/** 两端共用的图片入口，权限范围取自登录会话。 */
@WebServlet("/books/cover")
public final class BookCoverServlet extends BaseServlet {
    private final BookService service = new BookService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        LoginUser user = ServletSupport.currentUser(req);
        Long id = ServletSupport.parsePositiveLong(req.getParameter("bookId"));
        if (user == null || id == null) {
            res.sendError(404);
            return;
        }
        byte[] image = service.cover(id, user.getRole());
        if (image == null) {
            res.sendError(404);
            return;
        }
        res.setHeader("X-Content-Type-Options", "nosniff");
        res.setContentType("image/jpeg");
        res.setContentLength(image.length);
        res.getOutputStream().write(image);
    }
}
