package com.codingtracker.dao;

import com.codingtracker.util.DBConnection;
import java.sql.*;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.*;

/** Persistent daily/weekly planning, recommendation ranking, rescheduling and completion. */
public class PlannerDAO {
    public void saveGoal(int uid,String period,int target,int minutes,String topics,LocalDate date)throws SQLException{
        String sql="INSERT INTO practice_goals(user_id,period_type,target_problems,available_minutes,weak_topics,goal_date) VALUES(?,?,?,?,?,?) ON DUPLICATE KEY UPDATE target_problems=VALUES(target_problems),available_minutes=VALUES(available_minutes),weak_topics=VALUES(weak_topics)";
        try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement(sql)){s.setInt(1,uid);s.setString(2,period);s.setInt(3,target);s.setInt(4,minutes);s.setString(5,clean(topics,500));s.setDate(6,java.sql.Date.valueOf(date));s.executeUpdate();}
    }

    public void savePreferences(int uid,String period,LocalDate date,String difficulty,boolean includeRevisions,boolean includeBookmarks)throws SQLException{
        String d=difficulty != null && Set.of("Any","Mixed","Easy","Medium","Hard").contains(difficulty)?difficulty:"Mixed";
        String sql="INSERT INTO planner_preferences(user_id,period_type,goal_date,difficulty_focus,include_revisions,include_bookmarks) VALUES(?,?,?,?,?,?) ON DUPLICATE KEY UPDATE difficulty_focus=VALUES(difficulty_focus),include_revisions=VALUES(include_revisions),include_bookmarks=VALUES(include_bookmarks)";
        try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement(sql)){s.setInt(1,uid);s.setString(2,period);s.setDate(3,java.sql.Date.valueOf(date));s.setString(4,d);s.setBoolean(5,includeRevisions);s.setBoolean(6,includeBookmarks);s.executeUpdate();}
    }

    public Map<String,Object> preferences(int uid,String period,LocalDate date)throws SQLException{
        Map<String,Object> m=new LinkedHashMap<>();m.put("difficultyFocus","Mixed");m.put("includeRevisions",true);m.put("includeBookmarks",true);
        String sql="SELECT difficulty_focus,include_revisions,include_bookmarks FROM planner_preferences WHERE user_id=? AND period_type=? AND goal_date=?";
        try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement(sql)){s.setInt(1,uid);s.setString(2,period);s.setDate(3,java.sql.Date.valueOf(date));try(ResultSet r=s.executeQuery()){if(r.next()){m.put("difficultyFocus",r.getString(1));m.put("includeRevisions",r.getBoolean(2));m.put("includeBookmarks",r.getBoolean(3));}}}
        return m;
    }

    public Map<String,Object> goal(int uid,String period,LocalDate date)throws SQLException{
        String sql="SELECT target_problems,available_minutes,weak_topics FROM practice_goals WHERE user_id=? AND period_type=? AND goal_date=?";
        Map<String,Object> m=new LinkedHashMap<>();m.put("target",3);m.put("minutes",60);m.put("topics","");m.put("period",period);
        try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement(sql)){s.setInt(1,uid);s.setString(2,period);s.setDate(3,java.sql.Date.valueOf(date));try(ResultSet r=s.executeQuery()){if(r.next()){m.put("target",r.getInt(1));m.put("minutes",r.getInt(2));m.put("topics",Objects.toString(r.getString(3),""));}}}
        m.putAll(preferences(uid,period,date));return m;
    }

    public void ensurePlan(int uid,String period,LocalDate date,int target,String topics)throws SQLException{
        ensurePlan(uid,period,date,target,topics,preferences(uid,period,date));
    }

    /** Preserves existing plan choices; only fills missing slots. Previous uncompleted daily tasks are carried forward. */
    public void ensurePlan(int uid,String period,LocalDate date,int target,String topics,Map<String,Object> prefs)throws SQLException{
        if("Daily".equals(period))carryForward(uid,date,target);
        List<Map<String,Object>> current=plan(uid,period,date);Set<Integer> used=new HashSet<>();
        for(Map<String,Object> row:current)used.add((Integer)row.get("problemId"));
        List<Map<String,Object>> candidates=recommendations(uid,topics,100,0,prefs);
        if(current.size()>=target){ensureMissingMetadata(uid,period,date);return;}
        int position=current.stream().mapToInt(x->(Integer)x.get("position")).max().orElse(0)+1;
        String insert="INSERT IGNORE INTO practice_plan_items(user_id,period_type,plan_date,problem_id,position_no,item_status) VALUES(?,?,?,?,?,'Planned')";
        try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement(insert)){
            for(Map<String,Object> candidate:candidates){int pid=(Integer)candidate.get("id");if(used.contains(pid))continue;if("Daily".equals(period)&&scheduledFutureDaily(uid,pid,date))continue;s.setInt(1,uid);s.setString(2,period);s.setDate(3,java.sql.Date.valueOf(date));s.setInt(4,pid);s.setInt(5,position);int added=s.executeUpdate();
                if(added==1){int itemId=findItemId(uid,period,date,pid);saveMeta(itemId,Objects.toString(candidate.get("taskType"),"Practice"),Objects.toString(candidate.get("rationale"),"Selected from your pending problems"),((Number)candidate.get("estimatedMinutes")).intValue(),taskDate(period,date,position),((Number)candidate.get("priorityScore")).intValue());position++;used.add(pid);}
                if(used.size()>=target)break;
            }
        }
        ensureMissingMetadata(uid,period,date);
    }

    private void carryForward(int uid,LocalDate today,int target)throws SQLException{
        List<Map<String,Object>> existing=plan(uid,"Daily",today);Set<Integer> used=new HashSet<>();for(Map<String,Object> m:existing)used.add((Integer)m.get("problemId"));
        int pos=existing.stream().mapToInt(m->(Integer)m.get("position")).max().orElse(0)+1;
        String q="SELECT i.problem_id FROM practice_plan_items i JOIN problems p ON p.id=i.problem_id AND p.user_id=i.user_id WHERE i.user_id=? AND i.period_type='Daily' AND i.plan_date<? AND i.plan_date>=DATE_SUB(?,INTERVAL 7 DAY) AND i.item_status='Planned' AND p.status='Pending' GROUP BY i.problem_id ORDER BY MIN(i.plan_date), MIN(i.position_no), i.problem_id";
        List<Integer> ids=new ArrayList<>();try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement(q)){s.setInt(1,uid);s.setDate(2,java.sql.Date.valueOf(today));s.setDate(3,java.sql.Date.valueOf(today));try(ResultSet r=s.executeQuery()){while(r.next())ids.add(r.getInt(1));}}
        String ins="INSERT IGNORE INTO practice_plan_items(user_id,period_type,plan_date,problem_id,position_no,item_status) VALUES(?,'Daily',?,?,?,'Planned')";
        for(int pid:ids){if(used.contains(pid)||used.size()>=target)continue;try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement(ins)){s.setInt(1,uid);s.setDate(2,java.sql.Date.valueOf(today));s.setInt(3,pid);s.setInt(4,pos);if(s.executeUpdate()==1){int iid=findItemId(uid,"Daily",today,pid);saveMeta(iid,"Practice","Carried forward from an unfinished daily plan",20,today,20);pos++;used.add(pid);}}}
    }

    private LocalDate taskDate(String period,LocalDate base,int position){return "Weekly".equals(period)?base.plusDays(Math.max(0,(position-1)%7)):base;}
    private int findItemId(int uid,String period,LocalDate date,int pid)throws SQLException{try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement("SELECT id FROM practice_plan_items WHERE user_id=? AND period_type=? AND plan_date=? AND problem_id=?")){s.setInt(1,uid);s.setString(2,period);s.setDate(3,java.sql.Date.valueOf(date));s.setInt(4,pid);try(ResultSet r=s.executeQuery()){if(!r.next())throw new SQLException("Unable to find saved plan item.");return r.getInt(1);}}}
    private void saveMeta(int itemId,String type,String reason,int minutes,LocalDate taskDate,int score)throws SQLException{
        String t=type != null && Set.of("Practice","Revision","Bookmark","WeakArea").contains(type)?type:"Practice";
        String sql="INSERT INTO practice_plan_item_meta(item_id,task_type,rationale,estimated_minutes,task_date,priority_score) VALUES(?,?,?,?,?,?) ON DUPLICATE KEY UPDATE task_type=VALUES(task_type),rationale=VALUES(rationale),estimated_minutes=VALUES(estimated_minutes),priority_score=VALUES(priority_score)";
        try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement(sql)){s.setInt(1,itemId);s.setString(2,t);s.setString(3,clean(reason,255));s.setInt(4,Math.max(5,Math.min(180,minutes)));s.setDate(5,java.sql.Date.valueOf(taskDate));s.setInt(6,score);s.executeUpdate();}
    }
    private void ensureMissingMetadata(int uid,String period,LocalDate date)throws SQLException{
        List<Map<String,Object>> rows=plan(uid,period,date);List<Map<String,Object>> rec=recommendations(uid,"",100,0,preferences(uid,period,date));Map<Integer,Map<String,Object>> byId=new HashMap<>();for(Map<String,Object> r:rec)byId.put((Integer)r.get("id"),r);
        for(Map<String,Object> item:rows){if(Boolean.TRUE.equals(item.get("metaExists")) )continue;Map<String,Object> r=byId.get((Integer)item.get("problemId"));String type=r==null?"Practice":Objects.toString(r.get("taskType"),"Practice");String reason=r==null?"Saved plan item":Objects.toString(r.get("rationale"),"Saved plan item");int mins=r==null?estimate(Objects.toString(item.get("difficulty"),"Easy")):((Number)r.get("estimatedMinutes")).intValue();int score=r==null?0:((Number)r.get("priorityScore")).intValue();saveMeta((Integer)item.get("itemId"),type,reason,mins,taskDate(period,date,(Integer)item.get("position")),score);}
    }

    public List<Map<String,Object>> plan(int uid,String period,LocalDate date)throws SQLException{
        List<Map<String,Object>> out=new ArrayList<>();
        String sql="SELECT i.id itemId,i.problem_id problemId,i.position_no position,i.item_status itemStatus,p.title,p.platform,p.difficulty,p.topic,p.problem_url url, " +
                "COALESCE(m.task_type,'Practice') taskType,COALESCE(m.rationale,'Saved problem') rationale,COALESCE(m.estimated_minutes,20) estimatedMinutes,COALESCE(m.task_date,i.plan_date) taskDate,COALESCE(m.priority_score,0) priorityScore,(m.item_id IS NOT NULL) metaExists, " +
                "EXISTS(SELECT 1 FROM bookmarks b WHERE b.user_id=i.user_id AND b.problem_id=i.problem_id) bookmarked " +
                "FROM practice_plan_items i JOIN problems p ON p.id=i.problem_id AND p.user_id=i.user_id LEFT JOIN practice_plan_item_meta m ON m.item_id=i.id WHERE i.user_id=? AND i.period_type=? AND i.plan_date=? ORDER BY COALESCE(m.task_date,i.plan_date),i.position_no,i.id";
        try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement(sql)){s.setInt(1,uid);s.setString(2,period);s.setDate(3,java.sql.Date.valueOf(date));try(ResultSet r=s.executeQuery()){while(r.next()){Map<String,Object> m=new LinkedHashMap<>();for(String k:new String[]{"itemId","problemId","position","itemStatus","title","platform","difficulty","topic","url","taskType","rationale","estimatedMinutes","taskDate","priorityScore","metaExists","bookmarked"})m.put(k,r.getObject(k));out.add(m);}}}
        return out;
    }

    public boolean replaceItem(int uid,String period,LocalDate date,int itemId,String topics,int target)throws SQLException{return replaceItem(uid,period,date,itemId,topics,target,preferences(uid,period,date));}
    public boolean replaceItem(int uid,String period,LocalDate date,int itemId,String topics,int target,Map<String,Object> prefs)throws SQLException{
        List<Map<String,Object>> current=plan(uid,period,date);Map<String,Object> old=null;for(Map<String,Object> p:current)if(((Integer)p.get("itemId"))==itemId&&"Planned".equals(p.get("itemStatus"))){old=p;break;}if(old==null)return false;
        Set<Integer> used=new HashSet<>();for(Map<String,Object> p:current)used.add((Integer)p.get("problemId"));
        Map<String,Object> replacement=null;for(Map<String,Object> p:recommendations(uid,topics,100,0,prefs))if(!used.contains((Integer)p.get("id"))){replacement=p;break;}if(replacement==null)return false;
        try(Connection c=DBConnection.getConnection()){c.setAutoCommit(false);try(PreparedStatement s=c.prepareStatement("UPDATE practice_plan_items SET problem_id=? WHERE id=? AND user_id=? AND period_type=? AND plan_date=? AND item_status='Planned'")){s.setInt(1,(Integer)replacement.get("id"));s.setInt(2,itemId);s.setInt(3,uid);s.setString(4,period);s.setDate(5,java.sql.Date.valueOf(date));if(s.executeUpdate()!=1){c.rollback();return false;}}
            try(PreparedStatement s=c.prepareStatement("DELETE FROM practice_plan_item_meta WHERE item_id=?")){s.setInt(1,itemId);s.executeUpdate();}c.commit();saveMeta(itemId,Objects.toString(replacement.get("taskType"),"Practice"),Objects.toString(replacement.get("rationale"),"Recommended alternative"),((Number)replacement.get("estimatedMinutes")).intValue(),taskDate(period,date,(Integer)old.get("position")),((Number)replacement.get("priorityScore")).intValue());return true;
        }
    }


    /** Problems shown in the planner's title-based selector. IDs are submitted internally only. */
    public List<Map<String,Object>> availableProblems(int uid) throws SQLException {
        List<Map<String,Object>> out = new ArrayList<>();
        String sql = "SELECT id,title,platform,difficulty,topic,status FROM problems WHERE user_id=? ORDER BY CASE WHEN status='Pending' THEN 0 ELSE 1 END, title";
        try (Connection c = DBConnection.getConnection(); PreparedStatement s = c.prepareStatement(sql)) {
            s.setInt(1, uid);
            try (ResultSet r = s.executeQuery()) {
                while (r.next()) {
                    Map<String,Object> m = new LinkedHashMap<>();
                    m.put("id", r.getInt("id")); m.put("title", r.getString("title"));
                    m.put("platform", r.getString("platform")); m.put("difficulty", r.getString("difficulty"));
                    m.put("topic", r.getString("topic")); m.put("status", r.getString("status"));
                    out.add(m);
                }
            }
        }
        return out;
    }

    /** Adds a selected problem (e.g. from Bookmarks) to the active plan after verifying ownership. */
    public boolean addProblemToPlan(int uid,String period,LocalDate date,int problemId)throws SQLException{
        String type="Practice",reason="Added manually to the practice plan",difficulty="Medium",status="Pending";boolean bookmarked=false,due=false;int struggle=0;
        try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement("SELECT p.difficulty,p.status,EXISTS(SELECT 1 FROM bookmarks b WHERE b.user_id=p.user_id AND b.problem_id=p.id) bookmarked,EXISTS(SELECT 1 FROM revisions r WHERE r.user_id=p.user_id AND r.problem_id=p.id AND r.status='Pending' AND (r.next_revision IS NULL OR r.next_revision<=CURDATE())) dueRevision,(SELECT COUNT(*) FROM problem_attempts a WHERE a.user_id=p.user_id AND a.problem_id=p.id AND a.attempt_result IN ('Failed','HintUsed','ViewedSolution')) struggles FROM problems p WHERE p.id=? AND p.user_id=?")){
            s.setInt(1,problemId);s.setInt(2,uid);try(ResultSet r=s.executeQuery()){if(!r.next())throw new SQLException("Problem not found for this user.");difficulty=r.getString("difficulty");status=r.getString("status");bookmarked=r.getBoolean("bookmarked");due=r.getBoolean("dueRevision");struggle=r.getInt("struggles");}}
        if(due){type="Revision";reason="Added from bookmarks; a revision is due";}else if(struggle>0){type="WeakArea";reason="Added from bookmarks; prior attempts show this may need another pass";}else if(bookmarked){type="Bookmark";reason="Added from the bookmark library";}
        int position=1;try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement("SELECT COALESCE(MAX(position_no),0)+1 FROM practice_plan_items WHERE user_id=? AND period_type=? AND plan_date=?")){s.setInt(1,uid);s.setString(2,period);s.setDate(3,java.sql.Date.valueOf(date));try(ResultSet r=s.executeQuery()){if(r.next())position=r.getInt(1);}}
        String sql="INSERT IGNORE INTO practice_plan_items(user_id,period_type,plan_date,problem_id,position_no,item_status) VALUES(?,?,?,?,?,'Planned')";
        try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement(sql)){s.setInt(1,uid);s.setString(2,period);s.setDate(3,java.sql.Date.valueOf(date));s.setInt(4,problemId);s.setInt(5,position);if(s.executeUpdate()!=1)return false;}
        int itemId=findItemId(uid,period,date,problemId);saveMeta(itemId,type,reason,estimate(difficulty),taskDate(period,date,position),due?100:(struggle*10)+(bookmarked?5:0));return true;
    }

    public void completeItem(int uid, String period, LocalDate date, int itemId) throws SQLException {
        try (Connection c = DBConnection.getConnection()) {
            c.setAutoCommit(false);
            try {
                int problemId; String problemStatus; String taskType;
                String find = "SELECT i.problem_id,p.status,COALESCE(m.task_type,'Practice') task_type " +
                        "FROM practice_plan_items i JOIN problems p ON p.id=i.problem_id AND p.user_id=i.user_id " +
                        "LEFT JOIN practice_plan_item_meta m ON m.item_id=i.id " +
                        "WHERE i.id=? AND i.user_id=? AND i.period_type=? AND i.plan_date=? AND i.item_status='Planned' FOR UPDATE";
                try (PreparedStatement s = c.prepareStatement(find)) {
                    s.setInt(1, itemId); s.setInt(2, uid); s.setString(3, period); s.setDate(4, java.sql.Date.valueOf(date));
                    try (ResultSet r = s.executeQuery()) {
                        if (!r.next()) throw new SQLException("Plan item not found or already completed.");
                        problemId = r.getInt("problem_id"); problemStatus = r.getString("status"); taskType = r.getString("task_type");
                    }
                }
                try (PreparedStatement s = c.prepareStatement("UPDATE practice_plan_items SET item_status='Completed' WHERE id=? AND user_id=? AND item_status='Planned'")) {
                    s.setInt(1, itemId); s.setInt(2, uid);
                    if (s.executeUpdate() != 1) throw new SQLException("Plan item was already completed.");
                }

                if ("Revision".equals(taskType)) {
                    try (PreparedStatement s = c.prepareStatement("SELECT id FROM revisions WHERE user_id=? AND problem_id=? AND status='Pending' ORDER BY id DESC LIMIT 1 FOR UPDATE")) {
                        s.setInt(1, uid); s.setInt(2, problemId);
                        try (ResultSet r = s.executeQuery()) {
                            if (r.next()) {
                                int revisionId = r.getInt(1);
                                try (PreparedStatement u = c.prepareStatement("UPDATE revisions SET last_revised=CURDATE(),revision_count=revision_count+1,next_revision=DATE_ADD(CURDATE(),INTERVAL 7 DAY),status='Pending' WHERE id=? AND user_id=?")) {
                                    u.setInt(1, revisionId); u.setInt(2, uid); u.executeUpdate();
                                }
                                try (PreparedStatement h = c.prepareStatement("INSERT INTO revision_history(revision_id,notes) VALUES(?,?)")) {
                                    h.setInt(1, revisionId); h.setString(2, "Completed from Practice Planner"); h.executeUpdate();
                                }
                                try (PreparedStatement rs = c.prepareStatement("INSERT INTO revision_sessions(user_id,revision_id,review_mode,recall_rating,success,minutes_spent,notes) VALUES(?,?,'Recall','Good',TRUE,0,?)")) {
                                    rs.setInt(1, uid); rs.setInt(2, revisionId); rs.setString(3, "Completed from Practice Planner"); rs.executeUpdate();
                                }
                            }
                        }
                    }
                } else if ("Pending".equals(problemStatus)) {
                    try (PreparedStatement s = c.prepareStatement("UPDATE problems SET status='Solved',solved_date=COALESCE(solved_date,CURDATE()) WHERE id=? AND user_id=?")) {
                        s.setInt(1, problemId); s.setInt(2, uid); s.executeUpdate();
                    }
                    try (PreparedStatement s = c.prepareStatement("INSERT INTO problem_attempts(user_id,problem_id,attempt_result,time_spent_minutes,approach_notes) VALUES(?,?,'Solved',0,'Marked solved from Practice Planner')")) {
                        s.setInt(1, uid); s.setInt(2, problemId); s.executeUpdate();
                    }
                }
                c.commit();
            } catch (Exception e) {
                c.rollback();
                if (e instanceof SQLException) throw (SQLException) e;
                throw new SQLException("Unable to complete the practice task.", e);
            } finally { c.setAutoCommit(true); }
        }
    }

    public void rescheduleUnfinished(int uid,String period,LocalDate date)throws SQLException{
        List<Map<String,Object>> items=new ArrayList<>();
        String q="SELECT i.id,i.problem_id,COALESCE(m.task_date,i.plan_date) task_date FROM practice_plan_items i LEFT JOIN practice_plan_item_meta m ON m.item_id=i.id WHERE i.user_id=? AND i.period_type=? AND i.plan_date=? AND i.item_status='Planned' ORDER BY i.position_no";
        try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement(q)){s.setInt(1,uid);s.setString(2,period);s.setDate(3,java.sql.Date.valueOf(date));try(ResultSet r=s.executeQuery()){while(r.next()){Map<String,Object> m=new HashMap<>();m.put("itemId",r.getInt("id"));m.put("problemId",r.getInt("problem_id"));m.put("taskDate",r.getDate("task_date").toLocalDate());items.add(m);}}}
        if(items.isEmpty())return;
        if("Daily".equals(period)){
            LocalDate cursor=LocalDate.now().plusDays(1);
            for(Map<String,Object> item:items){int itemId=(Integer)item.get("itemId"),pid=(Integer)item.get("problemId");
                while(dailyAlreadyHas(uid,cursor,pid))cursor=cursor.plusDays(1);
                LocalDate oldDate=(LocalDate)item.get("taskDate");int nextPosition=1;
                try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement("UPDATE practice_plan_items SET plan_date=?,position_no=? WHERE id=? AND user_id=? AND item_status='Planned'")){s.setDate(1,java.sql.Date.valueOf(cursor));s.setInt(2,nextPosition);s.setInt(3,itemId);s.setInt(4,uid);if(s.executeUpdate()==1){try(PreparedStatement m=c.prepareStatement("UPDATE practice_plan_item_meta SET rescheduled_from=COALESCE(rescheduled_from,?),task_date=? WHERE item_id=?")){m.setDate(1,java.sql.Date.valueOf(oldDate));m.setDate(2,java.sql.Date.valueOf(cursor));m.setInt(3,itemId);m.executeUpdate();}}}
                cursor=cursor.plusDays(1);
            }
        }else{
            LocalDate cursor=LocalDate.now().plusDays(1);
            try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement("UPDATE practice_plan_item_meta SET rescheduled_from=COALESCE(rescheduled_from,task_date),task_date=? WHERE item_id=?")){for(Map<String,Object> item:items){int id=(Integer)item.get("itemId");s.setDate(1,java.sql.Date.valueOf(cursor));s.setInt(2,id);s.executeUpdate();cursor=cursor.plusDays(1);}}
        }
    }
    private boolean scheduledFutureDaily(int uid,int pid,LocalDate date)throws SQLException{try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement("SELECT 1 FROM practice_plan_items WHERE user_id=? AND problem_id=? AND period_type='Daily' AND plan_date>? AND item_status='Planned' LIMIT 1")){s.setInt(1,uid);s.setInt(2,pid);s.setDate(3,java.sql.Date.valueOf(date));try(ResultSet r=s.executeQuery()){return r.next();}}}
    private boolean dailyAlreadyHas(int uid,LocalDate date,int pid)throws SQLException{try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement("SELECT 1 FROM practice_plan_items WHERE user_id=? AND period_type='Daily' AND plan_date=? AND problem_id=?")){s.setInt(1,uid);s.setDate(2,java.sql.Date.valueOf(date));s.setInt(3,pid);try(ResultSet r=s.executeQuery()){return r.next();}}}

    public List<Map<String,Object>> alternatives(int uid,String topics,int limit,Set<Integer> excluded)throws SQLException{return alternatives(uid,topics,limit,excluded,Map.of("difficultyFocus","Mixed","includeRevisions",true,"includeBookmarks",true));}
    public List<Map<String,Object>> alternatives(int uid,String topics,int limit,Set<Integer> excluded,Map<String,Object> prefs)throws SQLException{List<Map<String,Object>> all=recommendations(uid,topics,100,0,prefs),out=new ArrayList<>();for(Map<String,Object> p:all)if(!excluded.contains((Integer)p.get("id"))){out.add(p);if(out.size()>=limit)break;}return out;}

    public List<Map<String,Object>> recommendations(int uid,String topics,int limit,int excludedId)throws SQLException{return recommendations(uid,topics,limit,excludedId,Map.of("difficultyFocus","Mixed","includeRevisions",true,"includeBookmarks",true));}
    public List<Map<String,Object>> recommendations(int uid,String topics,int limit,int excludedId,Map<String,Object> prefs)throws SQLException{
        List<Map<String,Object>> out=new ArrayList<>();List<String> wanted=new ArrayList<>();if(topics!=null)for(String t:topics.split(","))if(!t.trim().isEmpty())wanted.add(t.trim().toLowerCase(Locale.ROOT));
        boolean includeRevisions=Boolean.TRUE.equals(prefs.get("includeRevisions")),includeBookmarks=Boolean.TRUE.equals(prefs.get("includeBookmarks"));String focus=Objects.toString(prefs.get("difficultyFocus"),"Mixed");
        String sql="SELECT p.id,p.title,p.platform,p.difficulty,p.topic,p.problem_url,p.status,EXISTS(SELECT 1 FROM bookmarks b WHERE b.user_id=p.user_id AND b.problem_id=p.id) bookmarked,"+
                "EXISTS(SELECT 1 FROM revisions rv WHERE rv.user_id=p.user_id AND rv.problem_id=p.id AND rv.status='Pending' AND (rv.next_revision IS NULL OR rv.next_revision<=CURDATE())) dueRevision,"+
                "(SELECT COUNT(*) FROM problem_attempts a WHERE a.user_id=p.user_id AND a.problem_id=p.id AND a.attempt_result IN ('Failed','HintUsed','ViewedSolution')) struggles " +
                "FROM problems p WHERE p.user_id=? AND p.id<>? AND (p.status='Pending'"+(includeRevisions?" OR EXISTS(SELECT 1 FROM revisions rv2 WHERE rv2.user_id=p.user_id AND rv2.problem_id=p.id AND rv2.status='Pending' AND (rv2.next_revision IS NULL OR rv2.next_revision<=CURDATE()))":"")+")";
        try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement(sql)){s.setInt(1,uid);s.setInt(2,excludedId);try(ResultSet r=s.executeQuery()){while(r.next()){
            int id=r.getInt("id");String topic=Objects.toString(r.getString("topic"),""),difficulty=r.getString("difficulty");boolean bookmarked=r.getBoolean("bookmarked"),due=r.getBoolean("dueRevision")&&includeRevisions;int struggles=r.getInt("struggles");
            int topicRank=wanted.isEmpty()?1:(wanted.stream().anyMatch(t->topic.toLowerCase(Locale.ROOT).contains(t))?0:2);
            int diffRank=difficultyRank(difficulty,focus);int taskRank=due?0:(struggles>0?1:(includeBookmarks&&bookmarked?2:3));
            String type=due?"Revision":(struggles>0?"WeakArea":(includeBookmarks&&bookmarked?"Bookmark":"Practice"));
            String reason=due?"A revision is due; review before adding more new work":(struggles>0?"Prior attempts show this may need another pass":(includeBookmarks&&bookmarked?"Saved in your bookmark library":"Pending problem matched to your plan"));
            int estimated=estimate(difficulty);int score=(due?100:0)+(struggles*10)+(bookmarked&&includeBookmarks?5:0)+(topicRank==0?10:0);
            Map<String,Object> m=new LinkedHashMap<>();m.put("id",id);m.put("title",r.getString("title"));m.put("platform",r.getString("platform"));m.put("difficulty",difficulty);m.put("topic",topic);m.put("url",r.getString("problem_url"));m.put("bookmarked",bookmarked);m.put("dueRevision",due);m.put("struggles",struggles);m.put("topicRank",topicRank);m.put("difficultyRank",diffRank);m.put("taskRank",taskRank);m.put("taskType",type);m.put("rationale",reason);m.put("estimatedMinutes",estimated);m.put("priorityScore",score);out.add(m);
        }}}
        out.sort(Comparator.comparingInt((Map<String,Object> m)->(Integer)m.get("taskRank")).thenComparingInt(m->(Integer)m.get("topicRank")).thenComparingInt(m->(Integer)m.get("difficultyRank")).thenComparingInt(m->-((Integer)m.get("priorityScore"))).thenComparingInt(m->-((Integer)m.get("id"))));
        int cap=Math.max(1,Math.min(limit,100));return out.size()>cap?new ArrayList<>(out.subList(0,cap)):out;
    }
    private int difficultyRank(String d,String focus){String safeDifficulty=Objects.toString(d,"Easy");String safeFocus=Objects.toString(focus,"Mixed");if(Set.of("Easy","Medium","Hard").contains(safeFocus))return safeDifficulty.equals(safeFocus)?0:2;if("Any".equals(safeFocus))return 0;if("Hard".equals(safeDifficulty))return 2;if("Medium".equals(safeDifficulty))return 1;return 0;}
    private int estimate(String d){return "Easy".equals(d)?15:("Hard".equals(d)?45:30);}
    private String clean(String s,int max){String v=s==null?"":s.trim();return v.length()>max?v.substring(0,max):v;}
}
