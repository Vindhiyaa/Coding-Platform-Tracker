package com.codingtracker.dao;

import com.codingtracker.util.DBConnection;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

public class RevisionDAO {
    public List<Map<String,Object>> list(int uid,String filter) throws SQLException {
        List<Map<String,Object>> out=new ArrayList<>();
        StringBuilder sql=new StringBuilder("SELECT p.id problem_id,p.title,p.platform,p.difficulty,p.topic,p.problem_url,r.id revision_id,r.solution_notes,r.next_revision,r.last_revised,r.revision_count,r.status, " +
                "(SELECT COUNT(*) FROM problem_attempts a WHERE a.user_id=r.user_id AND a.problem_id=r.problem_id) attempt_count, " +
                "(SELECT a.attempt_result FROM problem_attempts a WHERE a.user_id=r.user_id AND a.problem_id=r.problem_id ORDER BY a.attempted_at DESC,a.id DESC LIMIT 1) latest_attempt, " +
                "(SELECT a.mistake_notes FROM problem_attempts a WHERE a.user_id=r.user_id AND a.problem_id=r.problem_id ORDER BY a.attempted_at DESC,a.id DESC LIMIT 1) latest_mistake " +
                "FROM revisions r JOIN problems p ON p.id=r.problem_id AND p.user_id=r.user_id WHERE r.user_id=? ");
        if("Due".equals(filter)) sql.append("AND (r.next_revision IS NULL OR r.next_revision<=CURDATE()) ");
        else if("Upcoming".equals(filter)) sql.append("AND r.next_revision>CURDATE() ");
        else if("Reviewed".equals(filter)) sql.append("AND r.last_revised IS NOT NULL ");
        else if("Pending".equals(filter)) sql.append("AND r.last_revised IS NULL ");
        sql.append("ORDER BY CASE WHEN r.next_revision IS NULL OR r.next_revision<=CURDATE() THEN 0 ELSE 1 END,r.next_revision,p.title");
        try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement(sql.toString())) { s.setInt(1,uid); try(ResultSet r=s.executeQuery()) { while(r.next()) { Map<String,Object> m=new LinkedHashMap<>(); for(String k:new String[]{"problem_id","title","platform","difficulty","topic","problem_url","revision_id","solution_notes","next_revision","last_revised","revision_count","status","attempt_count","latest_attempt","latest_mistake"})m.put(k,r.getObject(k)); out.add(m); } } }
        return out;
    }
    public void save(int uid, int pid, String notes, LocalDate due) throws SQLException {
        try (Connection c = DBConnection.getConnection()) {
            c.setAutoCommit(false);
            try {
                // Validate that the selected problem belongs to the logged-in user.
                try (PreparedStatement check = c.prepareStatement("SELECT id FROM problems WHERE id=? AND user_id=? FOR UPDATE")) {
                    check.setInt(1, pid); check.setInt(2, uid);
                    try (ResultSet rs = check.executeQuery()) {
                        if (!rs.next()) throw new SQLException("The selected problem was not found in your own problem list.");
                    }
                }

                // Find-and-update rather than relying on a UNIQUE key being present in older databases.
                Integer revisionId = null;
                try (PreparedStatement find = c.prepareStatement("SELECT id FROM revisions WHERE user_id=? AND problem_id=? ORDER BY id LIMIT 1 FOR UPDATE")) {
                    find.setInt(1, uid); find.setInt(2, pid);
                    try (ResultSet rs = find.executeQuery()) { if (rs.next()) revisionId = rs.getInt(1); }
                }
                if (revisionId != null) {
                    String update = "UPDATE revisions SET solution_notes=?,next_revision=?,status='Pending' WHERE id=? AND user_id=?";
                    try (PreparedStatement s = c.prepareStatement(update)) {
                        s.setString(1, notes == null ? "" : notes.trim());
                        if (due == null) s.setNull(2, Types.DATE); else s.setDate(2, java.sql.Date.valueOf(due));
                        s.setInt(3, revisionId); s.setInt(4, uid); s.executeUpdate();
                    }
                } else {
                    String insert = "INSERT INTO revisions(user_id,problem_id,solution_notes,next_revision,status) VALUES(?,?,?,?, 'Pending')";
                    try (PreparedStatement s = c.prepareStatement(insert)) {
                        s.setInt(1, uid); s.setInt(2, pid); s.setString(3, notes == null ? "" : notes.trim());
                        if (due == null) s.setNull(4, Types.DATE); else s.setDate(4, java.sql.Date.valueOf(due));
                        s.executeUpdate();
                    }
                }
                c.commit();
            } catch (Exception e) {
                c.rollback();
                if (e instanceof SQLException) throw (SQLException) e;
                throw new SQLException("Unable to save the revision entry.", e);
            } finally { c.setAutoCommit(true); }
        }
    }

    /** Record a review, preserve its mode/recall signal, and choose the next spaced interval. */
    public void complete(int uid,int rid,String notes,String recall) throws SQLException {
        complete(uid, rid, "Recall", notes, recall, 0);
    }

    public void complete(int uid,int rid,String mode,String notes,String recall,int minutes) throws SQLException {
        String rating = recall != null && Set.of("Again","Hard","Good","Easy").contains(recall) ? recall : "Good";
        String reviewMode = mode != null && Set.of("Recall","Re-solve","Complexity review","Similar problem").contains(mode) ? mode : "Recall";
        int safeMinutes=Math.max(0,Math.min(720,minutes));
        try(Connection c=DBConnection.getConnection()) {
            c.setAutoCommit(false);
            try {
                int count=0, previousInterval=1, uidProblem=0;
                try(PreparedStatement s=c.prepareStatement("SELECT problem_id,revision_count,CASE WHEN next_revision IS NOT NULL AND last_revised IS NOT NULL THEN GREATEST(1,DATEDIFF(next_revision,last_revised)) ELSE 1 END interval_days FROM revisions WHERE id=? AND user_id=? FOR UPDATE")) {
                    s.setInt(1,rid);s.setInt(2,uid);
                    try(ResultSet r=s.executeQuery()) { if(!r.next()) throw new SQLException("Revision entry not found."); uidProblem=r.getInt("problem_id");count=r.getInt("revision_count");previousInterval=r.getInt("interval_days"); }
                }
                int days=nextInterval(rating,count,previousInterval);
                String update="UPDATE revisions SET status='Pending',last_revised=CURDATE(),revision_count=revision_count+1,next_revision=DATE_ADD(CURDATE(),INTERVAL ? DAY) WHERE id=? AND user_id=?";
                try(PreparedStatement s=c.prepareStatement(update)){s.setInt(1,days);s.setInt(2,rid);s.setInt(3,uid);if(s.executeUpdate()!=1)throw new SQLException("Revision entry not found.");}
                try(PreparedStatement s=c.prepareStatement("INSERT INTO revision_history(revision_id,notes) VALUES(?,?)")){s.setInt(1,rid);s.setString(2,notes==null?"":notes.trim());s.executeUpdate();}
                boolean success="Good".equals(rating)||"Easy".equals(rating);
                try(PreparedStatement s=c.prepareStatement("INSERT INTO revision_sessions(user_id,revision_id,review_mode,recall_rating,success,minutes_spent,notes) VALUES(?,?,?,?,?,?,?)")){
                    s.setInt(1,uid);s.setInt(2,rid);s.setString(3,reviewMode);s.setString(4,rating);s.setBoolean(5,success);s.setInt(6,safeMinutes);s.setString(7,notes==null?"":notes.trim());s.executeUpdate();
                }
                if("Re-solve".equals(reviewMode)) {
                    String outcome=success?"Solved":("Again".equals(rating)?"Failed":"HintUsed");
                    try(PreparedStatement s=c.prepareStatement("INSERT INTO problem_attempts(user_id,problem_id,attempt_result,time_spent_minutes,approach_notes,mistake_notes) VALUES(?,?,?,?,?,?)")){
                        s.setInt(1,uid);s.setInt(2,uidProblem);s.setString(3,outcome);s.setInt(4,safeMinutes);s.setString(5,"Revision re-solve attempt");s.setString(6,notes==null?"":notes.trim());s.executeUpdate();
                    }
                }
                c.commit();
            } catch(Exception e) { c.rollback(); if(e instanceof SQLException)throw (SQLException)e; throw new SQLException(e); }
            finally { c.setAutoCommit(true); }
        }
    }

    private int nextInterval(String rating,int previousCount,int previousInterval) {
        if("Again".equals(rating)) return 1;
        if("Hard".equals(rating)) return Math.max(1,Math.min(7,(previousInterval+1)/2));
        int[] schedule={1,3,7,14,30};
        int offset="Easy".equals(rating)?2:1;
        int index=Math.min(schedule.length-1,Math.max(0,previousCount+offset));
        return schedule[index];
    }

    public List<Map<String,Object>> availableProblems(int uid)throws SQLException {
        List<Map<String,Object>> out=new ArrayList<>();String sql="SELECT id,title,platform,difficulty,topic FROM problems WHERE user_id=? ORDER BY title";
        try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement(sql)){s.setInt(1,uid);try(ResultSet r=s.executeQuery()){while(r.next()){Map<String,Object> m=new LinkedHashMap<>();m.put("id",r.getInt("id"));m.put("title",r.getString("title"));m.put("platform",r.getString("platform"));m.put("difficulty",r.getString("difficulty"));m.put("topic",r.getString("topic"));out.add(m);}}}return out;
    }
    public List<Map<String,Object>> bookmarks(int uid)throws SQLException {
        List<Map<String,Object>> out=new ArrayList<>();String sql="SELECT p.id,p.title,p.platform,p.difficulty,p.topic,p.problem_url,b.created_at FROM bookmarks b JOIN problems p ON p.id=b.problem_id AND p.user_id=b.user_id WHERE b.user_id=? ORDER BY b.created_at DESC";
        try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement(sql)){s.setInt(1,uid);try(ResultSet r=s.executeQuery()){while(r.next()){Map<String,Object> m=new LinkedHashMap<>();m.put("id",r.getInt("id"));m.put("title",r.getString("title"));m.put("platform",r.getString("platform"));m.put("difficulty",r.getString("difficulty"));m.put("topic",r.getString("topic"));m.put("url",r.getString("problem_url"));out.add(m);}}}return out;
    }
    public List<Map<String,Object>> history(int uid)throws SQLException {
        List<Map<String,Object>> out=new ArrayList<>();String sql="SELECT p.title,h.revised_at,h.notes FROM revision_history h JOIN revisions r ON r.id=h.revision_id JOIN problems p ON p.id=r.problem_id AND p.user_id=r.user_id WHERE r.user_id=? ORDER BY h.revised_at DESC LIMIT 100";
        try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement(sql)){s.setInt(1,uid);try(ResultSet r=s.executeQuery()){while(r.next()){Map<String,Object> m=new LinkedHashMap<>();m.put("title",r.getString("title"));m.put("revisedAt",r.getTimestamp("revised_at"));m.put("notes",r.getString("notes"));out.add(m);}}}return out;
    }
    public Map<String,Integer> counts(int uid)throws SQLException {
        Map<String,Integer> m=new HashMap<>();String sql="SELECT SUM(next_revision IS NULL OR next_revision<=CURDATE()) due,SUM(next_revision>CURDATE()) upcoming,SUM(last_revised IS NOT NULL) reviewed FROM revisions WHERE user_id=?";
        try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement(sql)){s.setInt(1,uid);try(ResultSet r=s.executeQuery()){if(r.next()){m.put("due",r.getInt("due"));m.put("upcoming",r.getInt("upcoming"));m.put("reviewed",r.getInt("reviewed"));}}}return m;
    }
    public void remove(int uid,int rid)throws SQLException{try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement("DELETE FROM revisions WHERE id=? AND user_id=?")){s.setInt(1,rid);s.setInt(2,uid);s.executeUpdate();}}
}
