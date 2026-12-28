<%@ page contentType="text/html;charset=UTF-8" %>
<!DOCTYPE html>
<html>
<head><meta name="viewport" content="width=device-width, initial-scale=1.0"><title>Register - Coding Platform Tracker</title><link rel="stylesheet" href="${pageContext.request.contextPath}/css/style.css"></head>
<body>
<div class="auth">
  <div class="card auth-card">
    <h1>Create Account</h1>
    <p class="muted">Start tracking your coding journey.</p>
    <% if (request.getAttribute("error") != null) { %><div class="alert"><%= request.getAttribute("error") %></div><% } %>
    <form method="post" action="${pageContext.request.contextPath}/register">
      <label>Name</label><input name="name" required>
      <label>Email</label><input type="email" name="email" required>
      <label>Password</label><input type="password" name="password" minlength="6" required>
      <div style="margin-top:16px"><button type="submit">Register</button></div>
    </form>
    <p class="small" style="margin-top:18px">Already registered? <a href="${pageContext.request.contextPath}/login.jsp">Login</a></p>
  </div>
</div>
</body>
</html>
