package com.example.library.servlet;

import com.example.library.entity.Role;
import com.example.library.exception.BusinessException;
import com.example.library.service.MessageService;
import java.io.IOException;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;

@WebServlet("/messages")
public final class MessagesServlet extends BaseServlet {
    private final MessageService service = new MessageService();

    @Override protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException, ServletException {
        var actor = ServletSupport.currentUser(req);
        boolean sent = actor.getRole() == Role.ADMIN && "sent".equals(req.getParameter("box"));
        Long page = ServletSupport.parsePositiveLong(req.getParameter("page"));
        service.list(actor.getId(),sent,page == null ? 1 : page).forEach(req::setAttribute);
        moveFlash(req);
        render(req,res,"messages");
    }

    @Override protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
        var actor = ServletSupport.currentUser(req);
        String action = String.valueOf(req.getParameter("action"));
        if (("send".equals(action) || "recall".equals(action)) && !AdminGuard.ensure(req,res)) return;
        String target = "/messages";
        try {
            service.apply(actor.getId(),actor.getRole()==Role.ADMIN,action,req.getParameterValues("ids"),req.getParameter("body"));
            if ("send".equals(action) || "recall".equals(action)) target += "?box=sent";
            flash(req,"success",switch (action) {
                case "send" -> "消息已发送";
                case "recall" -> "已撤回所选消息";
                case "hide" -> "已删除所选消息";
                default -> "所选消息已读";
            });
        } catch (BusinessException e) {
            if ("send".equals(action)) target = "/admin/users";
            if ("recall".equals(action)) target = "/messages?box=sent";
            flash(req,"error",e.getMessage());
        }
        res.sendRedirect(req.getContextPath()+target);
    }
}
