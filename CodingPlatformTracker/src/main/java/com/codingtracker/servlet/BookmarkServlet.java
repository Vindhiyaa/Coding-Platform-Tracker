package com.codingtracker.servlet;

import com.codingtracker.dao.ProblemDAO;
import com.codingtracker.model.User;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
import java.io.IOException;

@WebServlet("/bookmark")
public class BookmarkServlet extends HttpServlet {
    private final ProblemDAO dao = new ProblemDAO();

    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        if (session == null || session.getAttribute("user") == null) {
            resp.sendRedirect(req.getContextPath() + "/login.jsp");
            return;
        }
        try {
            User user = (User) session.getAttribute("user");
            int problemId = Integer.parseInt(req.getParameter("id"));
            String action = req.getParameter("action");
            if ("remove".equals(action)) dao.removeBookmark(problemId, user.getId());
            else dao.toggleBookmark(problemId, user.getId());
            String returnTo = req.getParameter("returnTo");
            resp.sendRedirect(req.getContextPath() + ("revisions".equals(returnTo) ? "/revisions" : "/problems"));
        } catch (Exception e) {
            resp.sendRedirect(req.getContextPath() + "/problems?error=bookmark");
        }
    }
}
