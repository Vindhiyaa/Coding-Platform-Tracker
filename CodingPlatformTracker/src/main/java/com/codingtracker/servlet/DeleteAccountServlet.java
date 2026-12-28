package com.codingtracker.servlet;

import com.codingtracker.dao.UserDAO;
import com.codingtracker.model.User;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
import java.io.IOException;

@WebServlet("/delete-account")
public class DeleteAccountServlet extends HttpServlet {
    private final UserDAO userDAO = new UserDAO();

    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        if (session == null || session.getAttribute("user") == null) {
            resp.sendRedirect(req.getContextPath() + "/login.jsp");
            return;
        }
        try {
            User user = (User) session.getAttribute("user");
            userDAO.deleteAccount(user.getId());
            session.invalidate();
            resp.sendRedirect(req.getContextPath() + "/login.jsp?deleted=1");
        } catch (Exception e) {
            resp.sendRedirect(req.getContextPath() + "/dashboard?error=delete");
        }
    }
}
