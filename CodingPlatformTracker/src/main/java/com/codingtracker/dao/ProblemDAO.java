package com.codingtracker.dao;

import com.codingtracker.model.Problem;
import com.codingtracker.util.DBConnection;

import java.sql.*;
import java.time.LocalDate;
import java.util.*;

public class ProblemDAO {

    public boolean addProblem(Problem p) throws SQLException {
        String sql = """
            INSERT INTO problems
            (user_id,title,platform,difficulty,topic,status,problem_url,notes,solved_date)
            VALUES (?,?,?,?,?,?,?,?,?)
            """;
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, p.getUserId());
            ps.setString(2, p.getTitle());
            ps.setString(3, p.getPlatform());
            ps.setString(4, p.getDifficulty());
            ps.setString(5, p.getTopic());
            ps.setString(6, p.getStatus());
            ps.setString(7, p.getProblemUrl());
            ps.setString(8, p.getNotes());
            if (p.getSolvedDate() == null) ps.setNull(9, Types.DATE);
            else ps.setDate(9, java.sql.Date.valueOf(p.getSolvedDate()));
            return ps.executeUpdate() == 1;
        }
    }

    public List<Problem> findProblems(int userId, String search, String platform,
                                       String difficulty, String status) throws SQLException {
        StringBuilder sql = new StringBuilder("""
            SELECT p.*, EXISTS(
                SELECT 1 FROM bookmarks b
                WHERE b.user_id=p.user_id AND b.problem_id=p.id
            ) AS bookmarked
            FROM problems p WHERE p.user_id=?
            """);
        List<Object> params = new ArrayList<>();
        params.add(userId);

        if (search != null && !search.isBlank()) {
            sql.append(" AND (LOWER(p.title) LIKE ? OR LOWER(p.topic) LIKE ?)");
            String s = "%" + search.toLowerCase(Locale.ROOT) + "%";
            params.add(s);
            params.add(s);
        }
        if (platform != null && !platform.isBlank()) {
            sql.append(" AND p.platform=?");
            params.add(platform);
        }
        if (difficulty != null && !difficulty.isBlank()) {
            sql.append(" AND p.difficulty=?");
            params.add(difficulty);
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND p.status=?");
            params.add(status);
        }
        sql.append(" ORDER BY COALESCE(p.solved_date, '1900-01-01') DESC, p.id DESC");

        List<Problem> result = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) result.add(mapProblem(rs));
            }
        }
        return result;
    }

    public boolean deleteProblem(int problemId, int userId) throws SQLException {
        String sql = "DELETE FROM problems WHERE id=? AND user_id=?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, problemId);
            ps.setInt(2, userId);
            return ps.executeUpdate() == 1;
        }
    }

    public boolean toggleBookmark(int problemId, int userId) throws SQLException {
        try (Connection con = DBConnection.getConnection()) {
            // Never allow a user to bookmark another user's problem by submitting a forged ID.
            try (PreparedStatement owns = con.prepareStatement(
                    "SELECT id FROM problems WHERE id=? AND user_id=?")) {
                owns.setInt(1, problemId);
                owns.setInt(2, userId);
                try (ResultSet rs = owns.executeQuery()) {
                    if (!rs.next()) throw new SQLException("Problem not found for this user.");
                }
            }
            String check = "SELECT id FROM bookmarks WHERE user_id=? AND problem_id=?";
            try (PreparedStatement ps = con.prepareStatement(check)) {
                ps.setInt(1, userId);
                ps.setInt(2, problemId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        try (PreparedStatement del = con.prepareStatement(
                                "DELETE FROM bookmarks WHERE user_id=? AND problem_id=?")) {
                            del.setInt(1, userId);
                            del.setInt(2, problemId);
                            del.executeUpdate();
                        }
                        try (PreparedStatement delDetails = con.prepareStatement(
                                "DELETE FROM bookmark_details WHERE user_id=? AND problem_id=?")) {
                            delDetails.setInt(1, userId);
                            delDetails.setInt(2, problemId);
                            delDetails.executeUpdate();
                        }
                        return false;
                    }
                }
            }
            try (PreparedStatement ins = con.prepareStatement(
                    "INSERT INTO bookmarks(user_id,problem_id) VALUES(?,?)")) {
                ins.setInt(1, userId);
                ins.setInt(2, problemId);
                ins.executeUpdate();
            }
            return true;
        }
    }


    public void removeBookmark(int problemId, int userId) throws SQLException {
        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false);
            try {
                try (PreparedStatement ps = con.prepareStatement("DELETE FROM bookmarks WHERE user_id=? AND problem_id=?")) {
                    ps.setInt(1, userId); ps.setInt(2, problemId); ps.executeUpdate();
                }
                try (PreparedStatement ps = con.prepareStatement("DELETE FROM bookmark_details WHERE user_id=? AND problem_id=?")) {
                    ps.setInt(1, userId); ps.setInt(2, problemId); ps.executeUpdate();
                }
                con.commit();
            } catch (Exception ex) { con.rollback(); if (ex instanceof SQLException) throw (SQLException) ex; throw new SQLException(ex); }
            finally { con.setAutoCommit(true); }
        }
    }

    public int countTotal(int userId) throws SQLException {
        return scalarCount("SELECT COUNT(*) FROM problems WHERE user_id=?", userId);
    }

    public int countByStatus(int userId, String status) throws SQLException {
        String sql = "SELECT COUNT(*) FROM problems WHERE user_id=? AND status=?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setString(2, status);
            try (ResultSet rs = ps.executeQuery()) { rs.next(); return rs.getInt(1); }
        }
    }

    public int countBookmarks(int userId) throws SQLException {
        return scalarCount("SELECT COUNT(*) FROM bookmarks WHERE user_id=?", userId);
    }

    public Map<String,Integer> difficultyStats(int userId) throws SQLException {
        return groupStats("SELECT difficulty, COUNT(*) c FROM problems WHERE user_id=? GROUP BY difficulty", userId);
    }

    public Map<String,Integer> platformStats(int userId) throws SQLException {
        return groupStats("SELECT platform, COUNT(*) c FROM problems WHERE user_id=? GROUP BY platform", userId);
    }

    public Map<String,Integer> topicStats(int userId) throws SQLException {
        return groupStats("SELECT topic, COUNT(*) c FROM problems WHERE user_id=? GROUP BY topic ORDER BY c DESC", userId);
    }

    public Map<String,Integer> monthlySolvedStats(int userId) throws SQLException {
        Map<String,Integer> map = new LinkedHashMap<>();
        String sql = """
            SELECT DATE_FORMAT(solved_date,'%Y-%m') ym, COUNT(*) c
            FROM problems
            WHERE user_id=? AND status='Solved' AND solved_date IS NOT NULL
            GROUP BY ym ORDER BY ym
            """;
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) map.put(rs.getString("ym"), rs.getInt("c"));
            }
        }
        return map;
    }

    public List<Problem> bookmarkedProblems(int userId) throws SQLException {
        String sql = """
            SELECT p.*, TRUE AS bookmarked
            FROM problems p JOIN bookmarks b ON b.problem_id=p.id AND b.user_id=p.user_id
            WHERE p.user_id=? ORDER BY b.created_at DESC
            """;
        List<Problem> result = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) result.add(mapProblem(rs));
            }
        }
        return result;
    }

    public int currentStreak(int userId) throws SQLException {
        List<LocalDate> dates = distinctSolvedDates(userId);
        if (dates.isEmpty()) return 0;
        LocalDate today = LocalDate.now();
        LocalDate cursor;
        if (dates.contains(today)) cursor = today;
        else if (dates.contains(today.minusDays(1))) cursor = today.minusDays(1);
        else return 0;

        Set<LocalDate> set = new HashSet<>(dates);
        int streak = 0;
        while (set.contains(cursor)) {
            streak++;
            cursor = cursor.minusDays(1);
        }
        return streak;
    }

    public int longestStreak(int userId) throws SQLException {
        List<LocalDate> dates = distinctSolvedDates(userId);
        if (dates.isEmpty()) return 0;
        Set<LocalDate> set = new HashSet<>(dates);
        int longest = 0;
        for (LocalDate d : set) {
            if (!set.contains(d.minusDays(1))) {
                int count = 1;
                LocalDate next = d.plusDays(1);
                while (set.contains(next)) {
                    count++;
                    next = next.plusDays(1);
                }
                longest = Math.max(longest, count);
            }
        }
        return longest;
    }

    private List<LocalDate> distinctSolvedDates(int userId) throws SQLException {
        List<LocalDate> dates = new ArrayList<>();
        String sql = "SELECT DISTINCT solved_date FROM problems WHERE user_id=? AND status='Solved' AND solved_date IS NOT NULL ORDER BY solved_date";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) dates.add(rs.getDate(1).toLocalDate());
            }
        }
        return dates;
    }

    private int scalarCount(String sql, int userId) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) { rs.next(); return rs.getInt(1); }
        }
    }

    private Map<String,Integer> groupStats(String sql, int userId) throws SQLException {
        Map<String,Integer> map = new LinkedHashMap<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) map.put(rs.getString(1), rs.getInt(2));
            }
        }
        return map;
    }

    private Problem mapProblem(ResultSet rs) throws SQLException {
        Problem p = new Problem();
        p.setId(rs.getInt("id"));
        p.setUserId(rs.getInt("user_id"));
        p.setTitle(rs.getString("title"));
        p.setPlatform(rs.getString("platform"));
        p.setDifficulty(rs.getString("difficulty"));
        p.setTopic(rs.getString("topic"));
        p.setStatus(rs.getString("status"));
        p.setProblemUrl(rs.getString("problem_url"));
        p.setNotes(rs.getString("notes"));
        java.sql.Date d = rs.getDate("solved_date");
        if (d != null) p.setSolvedDate(d.toLocalDate());
        p.setBookmarked(rs.getBoolean("bookmarked"));
        return p;
    }
}
