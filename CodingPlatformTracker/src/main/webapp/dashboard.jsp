<%@ page contentType="text/html;charset=UTF-8" %>
<%@ page import="java.util.*,com.codingtracker.model.*" %>

<%!
  String h(Object value) {
    if (value == null) return "";
    return String.valueOf(value).replace("&", "&amp;").replace("<", "&lt;")
        .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
  }
  // JSP declaration: helper methods belong here, not inside a scriptlet.
  String json(Map<String,Integer> m) {
    StringBuilder s = new StringBuilder("{");
    boolean first = true;
    for (Map.Entry<String,Integer> e : m.entrySet()) {
      if (!first) s.append(",");
      first = false;
      s.append("\"").append(e.getKey().replace("\"", "\\\"")).append("\": ").append(e.getValue());
    }
    return s.append("}").toString();
  }
%>

<%
  User user = (User) session.getAttribute("user");
  if (user == null) {
    response.sendRedirect(request.getContextPath() + "/login.jsp");
    return;
  }
  Map<String,Integer> difficulty = (Map<String,Integer>) request.getAttribute("difficultyStats");
  Map<String,Integer> platform = (Map<String,Integer>) request.getAttribute("platformStats");
  Map<String,Integer> topic = (Map<String,Integer>) request.getAttribute("topicStats");
  Map<String,Integer> monthly = (Map<String,Integer>) request.getAttribute("monthlyStats");
  List<Problem> bookmarked = (List<Problem>) request.getAttribute("bookmarkedProblems");
%>
<!DOCTYPE html>
<html>
<head><meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>Dashboard - Coding Platform Tracker</title>
<link rel="stylesheet" href="${pageContext.request.contextPath}/css/style.css">
<script src="https://cdn.jsdelivr.net/npm/chart.js"></script>
</head>
<body>
<div class="nav"><div class="container nav-inner">
  <a class="brand" href="${pageContext.request.contextPath}/dashboard">Coding Tracker</a>
  <div class="nav-links"><a href="${pageContext.request.contextPath}/dashboard">Dashboard</a><a href="${pageContext.request.contextPath}/problems">Problems</a><a href="${pageContext.request.contextPath}/planner">Practice Planner</a><a href="${pageContext.request.contextPath}/revisions">Revision & Bookmarks</a><a href="${pageContext.request.contextPath}/logout">Logout</a></div>
</div></div>
<div class="container page">
  <div class="hero"><h1>Welcome, <%= h(user.getName()) %> 👋</h1><p class="muted">Your coding journey, organized and in focus.</p><p><a class="btn" href="${pageContext.request.contextPath}/planner">Plan practice ↗</a> <a class="btn" href="${pageContext.request.contextPath}/revisions">Review saved problems ↗</a></p></div>

  <div class="grid stats">
    <div class="card stat"><h3>Problems Tracked</h3><div class="number"><%=request.getAttribute("total")%></div></div>
    <div class="card stat"><h3>Solved</h3><div class="number"><%=request.getAttribute("solved")%></div></div>
    <div class="card stat"><h3>Pending</h3><div class="number"><%=request.getAttribute("pending")%></div></div>
    <div class="card stat"><h3>Bookmarks</h3><div class="number"><%=request.getAttribute("bookmarks")%></div></div>
    <div class="card stat"><h3>Current Streak</h3><div class="number"><%=request.getAttribute("currentStreak")%></div></div>
    <div class="card stat"><h3>Longest Streak</h3><div class="number"><%=request.getAttribute("longestStreak")%></div></div>
  </div>

  <div class="grid two" style="margin-top:18px">
    <div class="card chart"><h2>Difficulty Distribution</h2><canvas id="difficultyChart"></canvas></div>
    <div class="card chart"><h2>Platform Distribution</h2><canvas id="platformChart"></canvas></div>
    <div class="card chart"><h2>Monthly Solved Progress</h2><canvas id="monthlyChart"></canvas></div>
    <div class="card"><h2>Top Topics</h2>
      <% if(topic==null||topic.isEmpty()){ %><p class="muted">No topic data yet.</p><% } else { %>
      <table><tr><th>Topic</th><th>Problems</th></tr>
      <% for(Map.Entry<String,Integer> e:topic.entrySet()){ %><tr><td><%=h(e.getKey())%></td><td><%=e.getValue()%></td></tr><% } %>
      </table><% } %>
    </div>
  </div>

  <div class="card" style="margin-top:18px">
    <h2>Bookmarked Problems</h2>
    <% if(bookmarked==null||bookmarked.isEmpty()){ %><p class="muted">No bookmarks yet.</p><% } else { %>
    <div class="table-wrap"><table><tr><th>Title</th><th>Platform</th><th>Difficulty</th><th>Open</th></tr>
    <% for(Problem p:bookmarked){ %><tr><td><%=h(p.getTitle())%></td><td><%=h(p.getPlatform())%></td><td><%=h(p.getDifficulty())%></td><td><% if(p.getProblemUrl()!=null&&!p.getProblemUrl().isBlank()){%><a target="_blank" rel="noopener noreferrer" href="<%=h(p.getProblemUrl())%>">Open</a><%}else{%>-<%}%></td></tr><% } %>
    </table></div><% } %>
  </div>

  <div class="card" style="margin-top:18px">
    <h2>Account</h2>
    <p class="muted">Delete your account and associated problems/bookmarks.</p>
    <form method="post" action="${pageContext.request.contextPath}/delete-account" onsubmit="return confirm('Delete your account permanently?')">
      <button class="btn-danger" type="submit">Delete Account</button>
    </form>
  </div>
</div>

<script>
const difficulty = <%=json(difficulty == null ? new LinkedHashMap<>() : difficulty)%>;
const platform = <%=json(platform == null ? new LinkedHashMap<>() : platform)%>;
const monthly = <%=json(monthly == null ? new LinkedHashMap<>() : monthly)%>;

new Chart(document.getElementById('difficultyChart'), {
  type:'pie',
  data:{labels:Object.keys(difficulty),datasets:[{data:Object.values(difficulty),backgroundColor:['#6558e8','#31a58e','#f59e0b','#f472b6'],borderWidth:0}]}
});
new Chart(document.getElementById('platformChart'), {
  type:'doughnut',
  data:{labels:Object.keys(platform),datasets:[{data:Object.values(platform),backgroundColor:['#6558e8','#31a58e','#f59e0b','#f472b6','#60a5fa','#fb7185'],borderWidth:0}]}
});
new Chart(document.getElementById('monthlyChart'), {
  type:'line',
  data:{labels:Object.keys(monthly),datasets:[{label:'Solved',data:Object.values(monthly),tension:.35,fill:true,backgroundColor:'rgba(101,88,232,.10)',borderColor:'#6558e8',pointBackgroundColor:'#31a58e'}]},
  options:{scales:{y:{beginAtZero:true,ticks:{precision:0}}}}
});
</script>
</body>
</html>
