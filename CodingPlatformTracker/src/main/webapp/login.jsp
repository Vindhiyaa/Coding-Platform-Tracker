<%@ page contentType="text/html;charset=UTF-8" %>
<!DOCTYPE html>
<html>
<head><meta name="viewport" content="width=device-width, initial-scale=1.0"><title>Login - Coding Platform Tracker</title><link rel="stylesheet" href="${pageContext.request.contextPath}/css/style.css"></head>
<body>
<div class="auth">
  <div class="card auth-card">
    <h1>Coding Platform Tracker</h1>
    <p class="muted">Track, analyze and improve your coding practice.</p>
    <% if (request.getAttribute("error") != null) { %><div class="alert"><%= request.getAttribute("error") %></div><% } %>
    <% if ("1".equals(request.getParameter("registered"))) { %><div class="alert success-alert">Registration successful. Please log in.</div><% } %>
    <% if ("1".equals(request.getParameter("logout"))) { %><div class="alert success-alert">You have been logged out.</div><% } %>
    <% if ("1".equals(request.getParameter("deleted"))) { %><div class="alert success-alert">Account deleted successfully.</div><% } %>
    <form method="post" action="${pageContext.request.contextPath}/login">
      <label>Email</label><input type="email" name="email" required>
      <label>Password</label><input type="password" name="password" required>
      <div style="margin-top:16px"><button type="submit">Login</button></div>
    </form>
    <p class="small" style="margin-top:18px">New user? <a href="${pageContext.request.contextPath}/register.jsp">Create an account</a></p>
  </div>
</div>
</body>
</html>
