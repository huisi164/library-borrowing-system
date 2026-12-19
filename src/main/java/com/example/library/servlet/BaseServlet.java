package com.example.library.servlet;

import java.io.IOException;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

public abstract class BaseServlet extends HttpServlet {
    protected void render(HttpServletRequest request, HttpServletResponse response, String view)
            throws ServletException, IOException {
        var user = ServletSupport.currentUser(request);
        if (user != null) {
            request.setAttribute("unread",new com.example.library.service.MessageService().unread(user.getId()));
        }
        request.getRequestDispatcher("/WEB-INF/views/" + view + ".jsp").forward(request, response);
    }

    protected void flash(HttpServletRequest request, String type, String message) {
        HttpSession session = request.getSession();
        session.setAttribute("flashType", type);
        session.setAttribute("flashMessage", message);
    }

    protected void moveFlash(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) return;
        request.setAttribute("flashMessage", session.getAttribute("flashMessage"));
        request.setAttribute("flashType", session.getAttribute("flashType"));
        clearFlash(request);
    }

    protected void clearFlash(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.removeAttribute("flashType");
            session.removeAttribute("flashMessage");
        }
    }
}
