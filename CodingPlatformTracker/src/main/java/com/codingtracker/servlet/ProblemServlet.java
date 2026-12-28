package com.codingtracker.servlet;

import com.codingtracker.dao.ProblemDAO;
import com.codingtracker.dao.LearningDAO;
import com.codingtracker.model.Problem;
import com.codingtracker.model.User;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

@WebServlet("/problems")
public class ProblemServlet extends HttpServlet {
    private final ProblemDAO dao = new ProblemDAO();
    private final LearningDAO learningDAO = new LearningDAO();

    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        User user = currentUser(req);
        if (user == null) { resp.sendRedirect(req.getContextPath() + "/login.jsp"); return; }

        try {
            String search = req.getParameter("search");
            String platform = req.getParameter("platform");
            String difficulty = req.getParameter("difficulty");
            String status = req.getParameter("status");
            List<Problem> problems = dao.findProblems(user.getId(), search, platform, difficulty, status);
            req.setAttribute("problems", problems);
            req.getRequestDispatcher("/problems.jsp").forward(req, resp);
        } catch (Exception e) {
            throw new ServletException(e);
        }
    }

    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        User user = currentUser(req);
        if (user == null) { resp.sendRedirect(req.getContextPath() + "/login.jsp"); return; }

        try {
            String action = req.getParameter("action");
            if ("logAttempt".equals(action)) {
                int id=Integer.parseInt(req.getParameter("id"));
                int minutes=Math.max(0,Math.min(720,Integer.parseInt(Objects.toString(req.getParameter("minutes"),"0"))));
                learningDAO.recordAttempt(user.getId(),id,req.getParameter("result"),minutes,req.getParameter("approach"),req.getParameter("mistake"));
                resp.sendRedirect(req.getContextPath()+"/problems?activitySaved=1");return;
            } else if ("delete".equals(action)) {
                dao.deleteProblem(Integer.parseInt(req.getParameter("id")), user.getId());
            } else if (action == null || action.isBlank() || "add".equals(action)) {
                String title = clean(req.getParameter("title"));
                String platform = clean(req.getParameter("platform"));
                String difficulty = clean(req.getParameter("difficulty"));
                String status = clean(req.getParameter("status"));
                String topic = clean(req.getParameter("topic"));
                String url = clean(req.getParameter("problemUrl"));
                String notes = clean(req.getParameter("notes"));
                if (title.isBlank() || title.length() > 255)
                    throw new IllegalArgumentException("Title is required and must be at most 255 characters.");
                if (platform == null || !List.of("LeetCode", "HackerRank", "CodeChef", "Codeforces").contains(platform))
                    throw new IllegalArgumentException("Please choose a supported coding platform.");
                if (difficulty == null || !List.of("Easy", "Medium", "Hard").contains(difficulty))
                    throw new IllegalArgumentException("Please choose a valid difficulty.");
                if (status == null || !List.of("Solved", "Pending").contains(status))
                    throw new IllegalArgumentException("Please choose a valid status.");
                if (topic.length() > 100 || notes.length() > 10000 || url.length() > 1000)
                    throw new IllegalArgumentException("One or more fields exceed the allowed length.");
                if (!url.isBlank() && !(url.startsWith("https://") || url.startsWith("http://")))
                    throw new IllegalArgumentException("Problem URL must start with http:// or https://.");

                Problem p = new Problem();
                p.setUserId(user.getId());
                p.setTitle(title);
                p.setPlatform(platform);
                p.setDifficulty(difficulty);
                p.setTopic(topic);
                p.setStatus(status);
                p.setProblemUrl(url);
                p.setNotes(notes);

                String date = req.getParameter("solvedDate");
                if ("Solved".equals(status) && (date == null || date.isBlank())) {
                    p.setSolvedDate(LocalDate.now());
                } else if (date != null && !date.isBlank()) {
                    p.setSolvedDate(LocalDate.parse(date));
                } else {
                    p.setSolvedDate(null);
                }
                dao.addProblem(p);
            } else {
                resp.sendError(HttpServletResponse.SC_BAD_REQUEST, "Unknown problem action.");
                return;
            }
            resp.sendRedirect(req.getContextPath() + "/problems");
        } catch (IllegalArgumentException e) {
            resp.sendError(HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            throw new ServletException(e);
        }
    }

    private String clean(String value) {
        return value == null ? "" : value.trim();
    }

    private User currentUser(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        return session == null ? null : (User) session.getAttribute("user");
    }
}
