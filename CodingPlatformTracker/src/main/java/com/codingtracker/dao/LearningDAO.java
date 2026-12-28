package com.codingtracker.dao;

import com.codingtracker.util.DBConnection;
import java.sql.*;
import java.util.*;

/** Learning evidence used by the revision queue, smart planner, and transparent local coach. */
public class LearningDAO {
    private static final Set<String> ATTEMPT_RESULTS=Set.of("Failed","Solved","HintUsed","ViewedSolution","Practiced");

    public void recordAttempt(int uid,int problemId,String result,int minutes,String approach,String mistake) throws SQLException {
        if(result == null || !ATTEMPT_RESULTS.contains(result)) throw new SQLException("Invalid attempt result.");
        int safeMinutes=Math.max(0,Math.min(720,minutes));
        try(Connection c=DBConnection.getConnection()){
            c.setAutoCommit(false);
            try{
                assertOwnedProblem(c,uid,problemId);
                insertAttempt(c,uid,problemId,result,safeMinutes,approach,mistake);
                if("Solved".equals(result))markSolved(c,uid,problemId);
                c.commit();
            }catch(Exception e){c.rollback();if(e instanceof SQLException)throw (SQLException)e;throw new SQLException(e);}
            finally{c.setAutoCommit(true);}
        }
    }

    public void saveFocusSession(int uid,Integer problemId,int minutes,String method,String outcome,String reflection) throws SQLException {
        Set<String> methods=Set.of("Pomodoro","Deep work","Quick practice");
        Set<String> outcomes=Set.of("None","Solved","Failed","HintUsed","ViewedSolution");
        String safeMethod=method != null && methods.contains(method)?method:"Pomodoro";
        String safeOutcome=outcome != null && outcomes.contains(outcome)?outcome:"None";
        int safeMinutes=Math.max(0,Math.min(720,minutes));
        try(Connection c=DBConnection.getConnection()){
            c.setAutoCommit(false);
            try{
                if(problemId!=null)assertOwnedProblem(c,uid,problemId);
                String sql="INSERT INTO coding_sessions(user_id,problem_id,duration_minutes,focus_method,outcome,reflection,started_at) VALUES(?,?,?,?,?,?,DATE_SUB(NOW(),INTERVAL ? MINUTE))";
                try(PreparedStatement s=c.prepareStatement(sql)){s.setInt(1,uid);if(problemId==null)s.setNull(2,Types.INTEGER);else s.setInt(2,problemId);s.setInt(3,safeMinutes);s.setString(4,safeMethod);s.setString(5,safeOutcome);s.setString(6,clean(reflection,12000));s.setInt(7,safeMinutes);s.executeUpdate();}
                if(problemId!=null && !"None".equals(safeOutcome)){
                    String attempt="Solved".equals(safeOutcome)?"Solved":safeOutcome;
                    insertAttempt(c,uid,problemId,attempt,safeMinutes,"Focus session: "+safeMethod,reflection);
                    if("Solved".equals(safeOutcome))markSolved(c,uid,problemId);
                }
                c.commit();
            }catch(Exception e){c.rollback();if(e instanceof SQLException)throw (SQLException)e;throw new SQLException(e);}
            finally{c.setAutoCommit(true);}
        }
    }

    private void assertOwnedProblem(Connection c,int uid,int pid)throws SQLException{
        try(PreparedStatement s=c.prepareStatement("SELECT 1 FROM problems WHERE id=? AND user_id=?")){s.setInt(1,pid);s.setInt(2,uid);try(ResultSet r=s.executeQuery()){if(!r.next())throw new SQLException("Problem not found for this user.");}}
    }
    private void insertAttempt(Connection c,int uid,int pid,String result,int minutes,String approach,String mistake)throws SQLException{
        String sql="INSERT INTO problem_attempts(user_id,problem_id,attempt_result,time_spent_minutes,approach_notes,mistake_notes) VALUES(?,?,?,?,?,?)";
        try(PreparedStatement s=c.prepareStatement(sql)){s.setInt(1,uid);s.setInt(2,pid);s.setString(3,result);s.setInt(4,minutes);s.setString(5,clean(approach,12000));s.setString(6,clean(mistake,12000));s.executeUpdate();}
    }
    private void markSolved(Connection c,int uid,int pid)throws SQLException{
        try(PreparedStatement s=c.prepareStatement("UPDATE problems SET status='Solved',solved_date=COALESCE(solved_date,CURDATE()) WHERE id=? AND user_id=?")){s.setInt(1,pid);s.setInt(2,uid);s.executeUpdate();}
    }

    public Map<String,Integer> summary(int uid)throws SQLException{
        Map<String,Integer> m=new LinkedHashMap<>();
        String sql="SELECT COUNT(*) attempts,COALESCE(SUM(attempt_result='Failed'),0) failures,COALESCE(SUM(attempt_result='HintUsed'),0) hints,COALESCE(SUM(attempt_result='ViewedSolution'),0) solutionViews,COALESCE(SUM(attempt_result='Solved'),0) successfulAttempts FROM problem_attempts WHERE user_id=?";
        try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement(sql)){s.setInt(1,uid);try(ResultSet r=s.executeQuery()){if(r.next())for(String k:new String[]{"attempts","failures","hints","solutionViews","successfulAttempts"})m.put(k,r.getInt(k));}}
        String focus="SELECT COALESCE(SUM(duration_minutes),0) minutes,COUNT(*) sessions FROM coding_sessions WHERE user_id=?";
        try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement(focus)){s.setInt(1,uid);try(ResultSet r=s.executeQuery()){if(r.next()){m.put("focusMinutes",r.getInt("minutes"));m.put("focusSessions",r.getInt("sessions"));}}}
        String rev="SELECT COUNT(*) total,COALESCE(SUM(success=1),0) wins FROM revision_sessions WHERE user_id=?";
        try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement(rev)){s.setInt(1,uid);try(ResultSet r=s.executeQuery()){if(r.next()){m.put("revisionSessions",r.getInt("total"));m.put("revisionWins",r.getInt("wins"));}}}
        return m;
    }

    public List<Map<String,Object>> topicMastery(int uid)throws SQLException{
        List<Map<String,Object>> out=new ArrayList<>();
        String sql="SELECT COALESCE(NULLIF(TRIM(p.topic),''),'Uncategorized') topic,COUNT(*) totalProblems,COALESCE(SUM(p.status='Solved'),0) solvedProblems, " +
                "COALESCE(SUM((SELECT COUNT(*) FROM problem_attempts a WHERE a.user_id=p.user_id AND a.problem_id=p.id AND a.attempt_result IN ('Failed','HintUsed','ViewedSolution'))),0) struggleSignals, " +
                "COALESCE(SUM(EXISTS(SELECT 1 FROM revisions r WHERE r.user_id=p.user_id AND r.problem_id=p.id AND r.status='Pending' AND (r.next_revision IS NULL OR r.next_revision<=CURDATE()))),0) dueRevisions " +
                "FROM problems p WHERE p.user_id=? GROUP BY COALESCE(NULLIF(TRIM(p.topic),''),'Uncategorized') ORDER BY (SUM(p.status='Solved')/COUNT(*)),totalProblems DESC,topic";
        try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement(sql)){s.setInt(1,uid);try(ResultSet r=s.executeQuery()){while(r.next()){Map<String,Object> m=new LinkedHashMap<>();m.put("topic",r.getString("topic"));int total=r.getInt("totalProblems"),solved=r.getInt("solvedProblems"),struggles=r.getInt("struggleSignals"),due=r.getInt("dueRevisions");m.put("total",total);m.put("solved",solved);m.put("struggles",struggles);m.put("due",due);m.put("mastery",total==0?0:(int)Math.round(solved*100.0/total));out.add(m);}}}
        return out;
    }

    public List<Map<String,String>> coachInsights(int uid)throws SQLException{
        List<Map<String,String>> out=new ArrayList<>();Map<String,Integer> stats=summary(uid);List<Map<String,Object>> topics=topicMastery(uid);
        if(stats.getOrDefault("attempts",0)==0){out.add(insight("Start with evidence","Log a failed attempt, hint, solution view, or successful solve. The planner can then prioritize problems based on your actual practice history."));}
        if(stats.getOrDefault("solutionViews",0)>0){out.add(insight("Use a recall-first rule",stats.get("solutionViews")+" solution view(s) are logged. Next time, try a short independent attempt and record the exact blocker before opening a solution."));}
        if(stats.getOrDefault("hints",0)>0){out.add(insight("Turn hints into notes","After using a hint, write the underlying pattern in the bookmark or revision notes. Revisit the same problem without hints."));}
        if(stats.getOrDefault("focusMinutes",0)>0){out.add(insight("Protect focus time","You've recorded "+stats.get("focusMinutes")+" minutes across "+stats.getOrDefault("focusSessions",0)+" focus session(s). Use short planned sessions and a one-line reflection to keep them useful."));}
        for(Map<String,Object> t:topics){if(((Number)t.get("struggles")).intValue()>0){out.add(insight("Strengthen "+t.get("topic"),"This topic has "+t.get("struggles")+" logged struggle signal(s). Add one easier related problem and schedule a recall session before moving to harder variations."));break;}}
        for(Map<String,Object> t:topics){if(((Number)t.get("due")).intValue()>0){out.add(insight("Clear due revisions","There are "+t.get("due")+" due problem(s) in "+t.get("topic")+". Review these before adding many new problems."));break;}}
        if(out.size()<3)out.add(insight("Keep the plan balanced","Mix one new problem with one due revision. Your saved bookmarks and topic focus help build a repeatable practice loop."));
        return out;
    }
    private Map<String,String> insight(String title,String body){Map<String,String> m=new LinkedHashMap<>();m.put("title",title);m.put("body",body);return m;}
    private String clean(String value,int max){String s=value==null?"":value.trim();return s.length()>max?s.substring(0,max):s;}
}
