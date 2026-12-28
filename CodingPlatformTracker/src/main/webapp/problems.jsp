<%@ page contentType="text/html;charset=UTF-8" %>
<%@ page import="java.util.*,com.codingtracker.model.*,java.time.format.DateTimeFormatter" %>
<%!
private String h(Object value) {
  if (value == null) return "";
  return String.valueOf(value).replace("&", "&amp;").replace("<", "&lt;")
      .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
}
%>
<%
  User user = (User) session.getAttribute("user");
  if (user == null) { response.sendRedirect(request.getContextPath()+"/login.jsp"); return; }
  List<Problem> problems = (List<Problem>) request.getAttribute("problems");
%>
<!DOCTYPE html>
<html>
<head><meta name="viewport" content="width=device-width, initial-scale=1.0"><title>Problems - Coding Platform Tracker</title><link rel="stylesheet" href="${pageContext.request.contextPath}/css/style.css"></head>
<body>
<div class="nav"><div class="container nav-inner">
  <a class="brand" href="${pageContext.request.contextPath}/dashboard">Coding Tracker</a>
  <div class="nav-links"><a href="${pageContext.request.contextPath}/dashboard">Dashboard</a><a href="${pageContext.request.contextPath}/problems">Problems</a><a href="${pageContext.request.contextPath}/planner">Practice Planner</a><a href="${pageContext.request.contextPath}/revisions">Revision &amp; Bookmarks</a><a href="${pageContext.request.contextPath}/logout">Logout</a></div>
</div></div>
<div class="container page">
  <div class="hero"><h1>Problems</h1><p class="muted">Track problems, bookmark important patterns, and log attempts so your planner can prioritize real weak areas.</p></div>
  <% if("1".equals(request.getParameter("activitySaved"))) { %><div class="card" style="margin-bottom:16px;border-color:#bfe6ce;background:#f0fff5">Attempt activity saved. Your Smart Coach and planner priorities will use it.</div><% } %>

  <div class="card" style="margin-bottom:18px">
    <h2>Add Problem</h2>
    <form method="post" action="${pageContext.request.contextPath}/problems">
      <div class="form-grid">
        <div><label>Title</label><input name="title" required></div>
        <div><label>Platform</label><select name="platform" required><option>LeetCode</option><option>HackerRank</option><option>CodeChef</option><option>Codeforces</option></select></div>
        <div><label>Difficulty</label><select name="difficulty" required><option>Easy</option><option>Medium</option><option>Hard</option></select></div>
        <div><label>Topic</label><input name="topic" placeholder="Arrays, DP, Graphs..."></div>
        <div><label>Status</label><select name="status" required><option>Solved</option><option>Pending</option></select></div>
        <div><label>Solved Date</label><input type="date" name="solvedDate"></div>
        <div><label>Problem URL</label><input type="url" name="problemUrl" placeholder="https://..."></div>
        <div style="grid-column:1/-1"><label>Notes</label><textarea name="notes"></textarea></div>
      </div>
      <div style="margin-top:14px"><button type="submit">Add Problem</button></div>
    </form>
  </div>

  <div class="card">
    <h2>Search & Filter</h2>
    <form class="filters" method="get" action="${pageContext.request.contextPath}/problems">
      <div><label>Search</label><input name="search" value="<%= h(request.getParameter("search")) %>" placeholder="Title or topic"></div>
      <div><label>Platform</label><select name="platform"><option value="">All</option><option>LeetCode</option><option>HackerRank</option><option>CodeChef</option><option>Codeforces</option></select></div>
      <div><label>Difficulty</label><select name="difficulty"><option value="">All</option><option>Easy</option><option>Medium</option><option>Hard</option></select></div>
      <div><label>Status</label><select name="status"><option value="">All</option><option>Solved</option><option>Pending</option></select></div>
      <button type="submit">Apply</button>
    </form>

    <div class="table-wrap">
      <table>
        <thead><tr><th>Title</th><th>Platform</th><th>Difficulty</th><th>Topic</th><th>Status</th><th>Date</th><th>Bookmark</th><th>Actions</th></tr></thead>
        <tbody>
        <% if (problems == null || problems.isEmpty()) { %>
          <tr><td colspan="8" class="muted">No problems found.</td></tr>
        <% } else { for (Problem p : problems) { %>
          <tr>
            <td><strong><%= h(p.getTitle()) %></strong><% if(p.getNotes()!=null&&!p.getNotes().isBlank()) { %><div class="small muted"><%= h(p.getNotes()) %></div><% } %></td>
            <td><%= h(p.getPlatform()) %></td>
            <td><span class="badge"><%= h(p.getDifficulty()) %></span></td>
            <td><%= h(p.getTopic()) %></td>
            <td><span class="badge <%= "Solved".equals(p.getStatus()) ? "success" : "pending" %>"><%= h(p.getStatus()) %></span></td>
            <td><%= p.getSolvedDate() == null ? "-" : h(p.getSolvedDate()) %></td>
            <td>
              <form method="post" action="${pageContext.request.contextPath}/bookmark"><input type="hidden" name="id" value="<%=p.getId()%>"><button type="submit"><%= p.isBookmarked() ? "★" : "☆" %></button></form>
            </td>
            <td class="actions">
              <% if(p.getProblemUrl()!=null&&!p.getProblemUrl().isBlank()) { %><a class="btn btn-secondary" target="_blank" href="<%=h(p.getProblemUrl())%>">Open</a><% } %>
              <form method="post" action="${pageContext.request.contextPath}/problems" onsubmit="return confirm('Delete this problem?')"><input type="hidden" name="action" value="delete"><input type="hidden" name="id" value="<%=p.getId()%>"><button class="btn-danger" type="submit">Delete</button></form>
            </td>
          </tr>
          <tr><td colspan="8" style="padding-top:0;padding-bottom:14px"><details><summary style="cursor:pointer;color:#5148d8;font-weight:700;font-size:.85rem">Log an attempt / record a mistake</summary>
            <form method="post" action="${pageContext.request.contextPath}/problems" style="display:grid;grid-template-columns:repeat(auto-fit,minmax(180px,1fr));gap:10px;margin-top:12px;align-items:end">
              <input type="hidden" name="action" value="logAttempt"><input type="hidden" name="id" value="<%=p.getId()%>">
              <div><label>Outcome</label><select name="result" required><option value="Failed">Could not solve</option><option value="Solved">Solved independently</option><option value="HintUsed">Used a hint</option><option value="ViewedSolution">Viewed solution</option><option value="Practiced">Practised without final solve</option></select></div>
              <div><label>Time spent (minutes)</label><input type="number" name="minutes" min="0" max="720" value="0"></div>
              <div><label>Approach / pattern</label><input name="approach" maxlength="12000" placeholder="What did you try?"></div>
              <div><label>Mistake / blocker</label><input name="mistake" maxlength="12000" placeholder="Where did you get stuck?"></div>
              <div><button type="submit">Save attempt</button></div>
            </form></details></td></tr>
        <% }} %>
        </tbody>
      </table>
    </div>
  </div>
</div>
</body>
</html>
