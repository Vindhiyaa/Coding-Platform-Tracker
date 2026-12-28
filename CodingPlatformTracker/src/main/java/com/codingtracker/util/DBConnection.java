package com.codingtracker.util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public final class DBConnection {
    private static final String URL =
            "jdbc:mysql://localhost:3306/coding_platform_tracker"
            + "?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true";
    private static final String USER = System.getenv().getOrDefault("CPT_DB_USER", "root");
    private static final String PASSWORD = System.getenv().getOrDefault("CPT_DB_PASSWORD", "1234");

    private DBConnection() {}

    static {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    public static Connection getConnection() throws SQLException {
        if ("CHANGE_ME".equals(PASSWORD)) {
            throw new SQLException("Configure CPT_DB_PASSWORD for the MySQL password you chose, or replace CHANGE_ME locally in DBConnection.java.");
        }
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }
}
