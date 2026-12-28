package com.codingtracker.servlet;

import com.codingtracker.dao.ProblemDAO;
import com.codingtracker.model.User;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;

import java.io.IOException;

@WebServlet("/dashboard")
public class DashboardServlet extends HttpServlet {
    private final ProblemDAO dao = new ProblemDAO();

    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        HttpSession session = req.getSession(false);
        if (session == null || session.getAttribute("user") == null) {
            resp.sendRedirect(req.getContextPath() + "/login.jsp");
            return;
        }

        try {
            User user = (User) session.getAttribute("user");
            int id = user.getId();

            req.setAttribute("total", dao.countTotal(id));
            req.setAttribute("solved", dao.countByStatus(id, "Solved"));
            req.setAttribute("pending", dao.countByStatus(id, "Pending"));
            req.setAttribute("bookmarks", dao.countBookmarks(id));
            req.setAttribute("currentStreak", dao.currentStreak(id));
            req.setAttribute("longestStreak", dao.longestStreak(id));
            req.setAttribute("difficultyStats", dao.difficultyStats(id));
            req.setAttribute("platformStats", dao.platformStats(id));
            req.setAttribute("topicStats", dao.topicStats(id));
            req.setAttribute("monthlyStats", dao.monthlySolvedStats(id));
            req.setAttribute("bookmarkedProblems", dao.bookmarkedProblems(id));

            req.getRequestDispatcher("/dashboard.jsp").forward(req, resp);
        } catch (Exception e) {
            throw new ServletException(e);
        }
    }
}
