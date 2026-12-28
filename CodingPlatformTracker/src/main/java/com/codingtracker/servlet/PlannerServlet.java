package com.codingtracker.servlet;

import com.codingtracker.dao.LearningDAO;
import com.codingtracker.dao.PlannerDAO;
import com.codingtracker.model.User;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.*;

@WebServlet("/planner")
public class PlannerServlet extends HttpServlet {
    private final PlannerDAO dao = new PlannerDAO();
    private final LearningDAO learningDAO = new LearningDAO();

    private User currentUser(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        if (session == null || !(session.getAttribute("user") instanceof User)) {
            resp.sendRedirect(req.getContextPath() + "/login.jsp");
            return null;
        }
        return (User) session.getAttribute("user");
    }

    private String normalizePeriod(String value) { return "Weekly".equals(value) ? "Weekly" : "Daily"; }
    private LocalDate baseDate(String period) {
        LocalDate today = LocalDate.now();
        return "Weekly".equals(period) ? today.with(DayOfWeek.MONDAY) : today;
    }
    private String cleanTopics(String value) {
        String topics = value == null ? "" : value.trim();
        return topics.length() > 500 ? topics.substring(0, 500) : topics;
    }
    private void redirectNotice(HttpServletRequest req, HttpServletResponse resp, String period, String notice) throws IOException {
        resp.sendRedirect(req.getContextPath() + "/planner?period=" + period + "&notice=" + notice);
    }

    @Override protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        User user = currentUser(req, resp);
        if (user == null) return;

        String period = normalizePeriod(req.getParameter("period"));
        LocalDate date = baseDate(period);

        // Backward-compatible support for links from the bookmark library; the user sees titles, not IDs.
        String addProblem = req.getParameter("addProblem");
        if (addProblem != null && !addProblem.isBlank()) {
            try {
                boolean added = dao.addProblemToPlan(user.getId(), period, date, Integer.parseInt(addProblem));
                redirectNotice(req, resp, period, added ? "problemAdded" : "alreadyPlanned");
            } catch (NumberFormatException e) {
                redirectNotice(req, resp, period, "invalidProblem");
            } catch (Exception e) {
                getServletContext().log("Unable to add bookmarked problem to practice plan", e);
                redirectNotice(req, resp, period, "updateFailed");
            }
            return;
        }

        req.setAttribute("period", period);
        req.setAttribute("planDate", date);
        req.setAttribute("activeTopics", "");
        req.setAttribute("goal", defaultGoal(period));
        req.setAttribute("planItems", Collections.emptyList());
        req.setAttribute("alternatives", Collections.emptyList());
        req.setAttribute("availableProblems", Collections.emptyList());
        req.setAttribute("usedProblemIds", Collections.emptySet());
        req.setAttribute("learningStats", Collections.emptyMap());
        req.setAttribute("topicMastery", Collections.emptyList());
        req.setAttribute("coachInsights", Collections.emptyList());
        req.setAttribute("pageError", null);
        req.setAttribute("notice", safeNotice(req.getParameter("notice")));

        try {
            // Load the selector first so a plan-generation query failure does not hide the user's saved problems.
            req.setAttribute("availableProblems", dao.availableProblems(user.getId()));
            Map<String, Object> goal = dao.goal(user.getId(), period, date);
            String topicsParam = req.getParameter("topics");
            String topics = topicsParam == null ? Objects.toString(goal.get("topics"), "") : cleanTopics(topicsParam);
            int target = ((Number) goal.getOrDefault("target", 3)).intValue();
            req.setAttribute("goal", goal);
            req.setAttribute("activeTopics", topics);
            dao.ensurePlan(user.getId(), period, date, target, topics, goal);

            List<Map<String, Object>> plan = dao.plan(user.getId(), period, date);
            Set<Integer> used = new HashSet<>();
            for (Map<String, Object> item : plan) used.add(((Number) item.get("problemId")).intValue());

            req.setAttribute("goal", goal);
            req.setAttribute("activeTopics", topics);
            req.setAttribute("planItems", plan);
            req.setAttribute("usedProblemIds", used);
            req.setAttribute("alternatives", dao.alternatives(user.getId(), topics, 6, used, goal));
            req.setAttribute("learningStats", learningDAO.summary(user.getId()));
            req.setAttribute("topicMastery", learningDAO.topicMastery(user.getId()));
            req.setAttribute("coachInsights", learningDAO.coachInsights(user.getId()));
        } catch (Exception e) {
            getServletContext().log("Unable to load the Coding Platform Tracker practice planner", e);
            req.setAttribute("pageError", "The planner could not load its data. Check that database_update.sql was executed on coding_platform_tracker, then restart Tomcat. The detailed cause is in the Tomcat logs.");
        }
        req.getRequestDispatcher("/planner.jsp").forward(req, resp);
    }

    private Map<String, Object> defaultGoal(String period) {
        Map<String, Object> defaults = new LinkedHashMap<>();
        defaults.put("target", 3); defaults.put("minutes", 60); defaults.put("topics", "");
        defaults.put("period", period); defaults.put("difficultyFocus", "Mixed");
        defaults.put("includeRevisions", true); defaults.put("includeBookmarks", true);
        return defaults;
    }

    private String safeNotice(String value) {
        Set<String> allowed = Set.of("problemAdded", "alreadyPlanned", "invalidProblem", "preferencesSaved",
                "taskCompleted", "taskReplaced", "noReplacement", "rescheduled", "sessionSaved", "updateFailed", "invalidInput");
        return value != null && allowed.contains(value) ? value : "";
    }

    @Override protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        User user = currentUser(req, resp);
        if (user == null) return;
        String period = normalizePeriod(req.getParameter("period"));
        LocalDate date = baseDate(period);
        String topics = cleanTopics(req.getParameter("topics"));
        String action = req.getParameter("action");

        try {
            if ("saveGoal".equals(action)) {
                int target = Math.max(1, Math.min(100, Integer.parseInt(req.getParameter("target"))));
                int minutes = Math.max(5, Math.min(720, Integer.parseInt(req.getParameter("minutes"))));
                String difficulty = Objects.toString(req.getParameter("difficultyFocus"), "Mixed");
                boolean includeRevisions = req.getParameter("includeRevisions") != null;
                boolean includeBookmarks = req.getParameter("includeBookmarks") != null;
                dao.saveGoal(user.getId(), period, target, minutes, topics, date);
                dao.savePreferences(user.getId(), period, date, difficulty, includeRevisions, includeBookmarks);
                Map<String, Object> prefs = dao.goal(user.getId(), period, date);
                dao.ensurePlan(user.getId(), period, date, target, topics, prefs);
                redirectNotice(req, resp, period, "preferencesSaved");
                return;
            }
            if ("addProblem".equals(action)) {
                String rawId = req.getParameter("problemId");
                if (rawId == null || rawId.isBlank()) { redirectNotice(req, resp, period, "invalidProblem"); return; }
                boolean added = dao.addProblemToPlan(user.getId(), period, date, Integer.parseInt(rawId));
                redirectNotice(req, resp, period, added ? "problemAdded" : "alreadyPlanned");
                return;
            }
            if ("replace".equals(action)) {
                int itemId = Integer.parseInt(req.getParameter("itemId"));
                Map<String, Object> goal = dao.goal(user.getId(), period, date);
                boolean changed = dao.replaceItem(user.getId(), period, date, itemId, topics,
                        ((Number) goal.get("target")).intValue(), goal);
                redirectNotice(req, resp, period, changed ? "taskReplaced" : "noReplacement");
                return;
            }
            if ("complete".equals(action)) {
                dao.completeItem(user.getId(), period, date, Integer.parseInt(req.getParameter("itemId")));
                redirectNotice(req, resp, period, "taskCompleted");
                return;
            }
            if ("reschedule".equals(action)) {
                dao.rescheduleUnfinished(user.getId(), period, date);
                redirectNotice(req, resp, period, "rescheduled");
                return;
            }
            if ("saveSession".equals(action)) {
                String rawId = req.getParameter("problemId");
                Integer problemId = rawId == null || rawId.isBlank() ? null : Integer.parseInt(rawId);
                int sessionMinutes = Math.max(0, Math.min(720, Integer.parseInt(Objects.toString(req.getParameter("sessionMinutes"), "0"))));
                learningDAO.saveFocusSession(user.getId(), problemId, sessionMinutes, req.getParameter("focusMethod"), req.getParameter("outcome"), req.getParameter("reflection"));
                redirectNotice(req, resp, period, "sessionSaved");
                return;
            }
            resp.sendError(HttpServletResponse.SC_BAD_REQUEST, "Unknown planner action.");
        } catch (NumberFormatException e) {
            redirectNotice(req, resp, period, "invalidInput");
        } catch (Exception e) {
            getServletContext().log("Unable to update Coding Platform Tracker practice planner", e);
            redirectNotice(req, resp, period, "updateFailed");
        }
    }
}
