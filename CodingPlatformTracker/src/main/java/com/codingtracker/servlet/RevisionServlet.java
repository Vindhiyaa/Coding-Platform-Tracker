package com.codingtracker.servlet;

import com.codingtracker.dao.BookmarkDAO;
import com.codingtracker.dao.LearningDAO;
import com.codingtracker.dao.RevisionDAO;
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
import java.time.LocalDate;
import java.util.*;

@WebServlet("/revisions")
public class RevisionServlet extends HttpServlet {
    private final RevisionDAO dao = new RevisionDAO();
    private final BookmarkDAO bookmarkDAO = new BookmarkDAO();
    private final LearningDAO learningDAO = new LearningDAO();

    private User currentUser(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        if (session == null || !(session.getAttribute("user") instanceof User)) {
            resp.sendRedirect(req.getContextPath() + "/login.jsp");
            return null;
        }
        return (User) session.getAttribute("user");
    }

    private String allowedNotice(String value) {
        Set<String> allowed = Set.of("revisionSaved", "reviewSaved", "revisionDeleted", "bookmarkSaved",
                "invalidInput", "saveFailed", "loadFailed");
        return value != null && allowed.contains(value) ? value : "";
    }

    private void redirectNotice(HttpServletRequest req, HttpServletResponse resp, String notice, String anchor) throws IOException {
        resp.sendRedirect(req.getContextPath() + "/revisions?notice=" + URLEncoder.encode(notice, StandardCharsets.UTF_8) + (anchor == null ? "" : "#" + anchor));
    }

    @Override protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        User user = currentUser(req, resp);
        if (user == null) return;

        // Defaults let the page show a helpful message instead of a bare Tomcat HTTP 500.
        req.setAttribute("filter", Objects.toString(req.getParameter("filter"), "All"));
        req.setAttribute("revisions", Collections.emptyList());
        req.setAttribute("availableProblems", Collections.emptyList());
        req.setAttribute("bookmarks", Collections.emptyList());
        req.setAttribute("bookmarkCollections", Collections.emptyList());
        req.setAttribute("revisionCounts", Map.of("due", 0, "upcoming", 0, "reviewed", 0));
        req.setAttribute("revisionHistory", Collections.emptyList());
        req.setAttribute("topicMastery", Collections.emptyList());
        req.setAttribute("coachInsights", Collections.emptyList());
        req.setAttribute("selectedProblemId", req.getParameter("problemId"));
        req.setAttribute("similarTo", Objects.toString(req.getParameter("similarTo"), ""));
        req.setAttribute("notice", allowedNotice(req.getParameter("notice")));
        req.setAttribute("pageError", "");

        String bmSearch = req.getParameter("bmSearch"), bmPlatform = req.getParameter("bmPlatform"),
                bmDifficulty = req.getParameter("bmDifficulty"), bmStatus = req.getParameter("bmStatus"),
                bmCollection = req.getParameter("bmCollection"), bmDate = Objects.toString(req.getParameter("bmDate"), "");
        boolean dueOnly = "1".equals(req.getParameter("bmDue"));
        req.setAttribute("bookmarkSearch", Objects.toString(bmSearch, ""));
        req.setAttribute("bookmarkPlatform", Objects.toString(bmPlatform, ""));
        req.setAttribute("bookmarkDifficulty", Objects.toString(bmDifficulty, ""));
        req.setAttribute("bookmarkStatus", Objects.toString(bmStatus, ""));
        req.setAttribute("bookmarkCollection", Objects.toString(bmCollection, ""));
        req.setAttribute("bookmarkDueOnly", dueOnly);
        req.setAttribute("bookmarkDate", bmDate);

        try {
            // Populate the title-based problem selector before querying enhanced revision history tables.
            req.setAttribute("availableProblems", dao.availableProblems(user.getId()));
            req.setAttribute("revisions", dao.list(user.getId(), req.getParameter("filter")));
            req.setAttribute("bookmarks", bookmarkDAO.list(user.getId(), bmSearch, bmPlatform, bmDifficulty, bmStatus, bmCollection, dueOnly, bmDate));
            req.setAttribute("bookmarkCollections", bookmarkDAO.collections(user.getId()));
            req.setAttribute("revisionCounts", dao.counts(user.getId()));
            req.setAttribute("revisionHistory", dao.history(user.getId()));
            req.setAttribute("topicMastery", learningDAO.topicMastery(user.getId()));
            req.setAttribute("coachInsights", learningDAO.coachInsights(user.getId()));
            String similar = req.getParameter("similarTo");
            if (similar != null && !similar.isBlank()) req.setAttribute("similarProblems", bookmarkDAO.similarProblems(user.getId(), Integer.parseInt(similar)));
        } catch (NumberFormatException e) {
            req.setAttribute("pageError", "The requested problem selection is invalid. Choose a problem by title from the list.");
        } catch (Exception e) {
            getServletContext().log("Unable to load the Coding Platform Tracker revision/bookmark page", e);
            req.setAttribute("pageError", "Revision or bookmark data could not be loaded. Run database_update.sql against coding_platform_tracker and check the Tomcat logs for the exact database error.");
        }
        req.getRequestDispatcher("/revisions.jsp").forward(req, resp);
    }

    @Override protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        User user = currentUser(req, resp);
        if (user == null) return;
        String action = req.getParameter("action");
        try {
            if ("save".equals(action)) {
                String rawProblemId = req.getParameter("problemId");
                if (rawProblemId == null || rawProblemId.isBlank()) {
                    redirectNotice(req, resp, "invalidInput", "add-revision"); return;
                }
                String rawDue = req.getParameter("due");
                LocalDate due = rawDue == null || rawDue.isBlank() ? LocalDate.now() : LocalDate.parse(rawDue);
                dao.save(user.getId(), Integer.parseInt(rawProblemId), req.getParameter("notes"), due);
                redirectNotice(req, resp, "revisionSaved", "revision-queue"); return;
            }
            if ("complete".equals(action)) {
                int minutes = Math.max(0, Math.min(720, Integer.parseInt(Objects.toString(req.getParameter("minutes"), "0"))));
                dao.complete(user.getId(), Integer.parseInt(req.getParameter("revisionId")), req.getParameter("reviewMode"), req.getParameter("sessionNotes"), req.getParameter("recall"), minutes);
                redirectNotice(req, resp, "reviewSaved", "revision-queue"); return;
            }
            if ("delete".equals(action)) {
                dao.remove(user.getId(), Integer.parseInt(req.getParameter("revisionId")));
                redirectNotice(req, resp, "revisionDeleted", "revision-queue"); return;
            }
            if ("saveBookmarkDetails".equals(action)) {
                bookmarkDAO.saveDetails(user.getId(), Integer.parseInt(req.getParameter("problemId")), req.getParameter("collectionName"), req.getParameter("priority"), req.getParameter("keyInsight"), req.getParameter("algorithmPattern"), req.getParameter("timeComplexity"), req.getParameter("spaceComplexity"), req.getParameter("mistakeNotes"), req.getParameter("hintNotes"), req.getParameter("learningNotes"));
                redirectNotice(req, resp, "bookmarkSaved", "bookmarks"); return;
            }
            resp.sendError(HttpServletResponse.SC_BAD_REQUEST, "Unknown revision action.");
        } catch (NumberFormatException | java.time.format.DateTimeParseException e) {
            redirectNotice(req, resp, "invalidInput", "add-revision");
        } catch (Exception e) {
            getServletContext().log("Unable to save revision or bookmark data", e);
            redirectNotice(req, resp, "saveFailed", "add-revision");
        }
    }
}
