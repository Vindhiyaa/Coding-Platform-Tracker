package com.codingtracker.dao;

import com.codingtracker.util.DBConnection;
import java.sql.*;
import java.util.*;

/** Owns bookmark-library queries and the user's per-problem study notes. */
public class BookmarkDAO {
    public List<Map<String,Object>> list(int uid, String search, String platform, String difficulty,
                                         String status, String collection, boolean dueOnly, String dateRange) throws SQLException {
        List<Map<String,Object>> out = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT p.id,p.title,p.platform,p.difficulty,p.topic,p.status,p.problem_url url,b.created_at bookmarkedAt, " +
                "COALESCE(d.collection_name,'Unsorted') collectionName,COALESCE(d.priority,'Normal') priority,d.key_insight keyInsight,d.algorithm_pattern algorithmPattern," +
                "d.time_complexity timeComplexity,d.space_complexity spaceComplexity,d.mistake_notes mistakeNotes,d.hint_notes hintNotes,d.learning_notes learningNotes," +
                "r.next_revision nextRevision, (r.next_revision IS NULL OR r.next_revision<=CURDATE()) revisionDue " +
                "FROM bookmarks b JOIN problems p ON p.id=b.problem_id AND p.user_id=b.user_id " +
                "LEFT JOIN bookmark_details d ON d.user_id=b.user_id AND d.problem_id=b.problem_id " +
                "LEFT JOIN revisions r ON r.user_id=b.user_id AND r.problem_id=b.problem_id AND r.status='Pending' WHERE b.user_id=? ");
        List<Object> args = new ArrayList<>(); args.add(uid);
        if (search != null && !search.isBlank()) {
            sql.append("AND (LOWER(p.title) LIKE ? OR LOWER(COALESCE(p.topic,'')) LIKE ? OR LOWER(COALESCE(d.key_insight,'')) LIKE ?) ");
            String term = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
            args.add(term); args.add(term); args.add(term);
        }
        if (platform != null && !platform.isBlank()) { sql.append("AND p.platform=? "); args.add(platform); }
        if (difficulty != null && !difficulty.isBlank()) { sql.append("AND p.difficulty=? "); args.add(difficulty); }
        if (status != null && !status.isBlank()) { sql.append("AND p.status=? "); args.add(status); }
        if (collection != null && !collection.isBlank()) { sql.append("AND COALESCE(d.collection_name,'Unsorted')=? "); args.add(collection); }
        if (dueOnly) sql.append("AND (r.next_revision IS NULL OR r.next_revision<=CURDATE()) ");
        if ("7days".equals(dateRange)) sql.append("AND b.created_at>=DATE_SUB(NOW(),INTERVAL 7 DAY) ");
        else if ("30days".equals(dateRange)) sql.append("AND b.created_at>=DATE_SUB(NOW(),INTERVAL 30 DAY) ");
        else if ("older".equals(dateRange)) sql.append("AND b.created_at<DATE_SUB(NOW(),INTERVAL 30 DAY) ");
        sql.append("ORDER BY CASE WHEN r.next_revision IS NULL OR r.next_revision<=CURDATE() THEN 0 ELSE 1 END, " +
                "CASE COALESCE(d.priority,'Normal') WHEN 'High' THEN 0 WHEN 'Normal' THEN 1 ELSE 2 END,b.created_at DESC");
        try (Connection c = DBConnection.getConnection(); PreparedStatement s = c.prepareStatement(sql.toString())) {
            for (int i=0;i<args.size();i++) s.setObject(i+1,args.get(i));
            try (ResultSet r=s.executeQuery()) { while (r.next()) {
                Map<String,Object> m=new LinkedHashMap<>();
                for (String key : new String[]{"id","title","platform","difficulty","topic","status","url","bookmarkedAt","collectionName","priority","keyInsight","algorithmPattern","timeComplexity","spaceComplexity","mistakeNotes","hintNotes","learningNotes","nextRevision"}) m.put(key,r.getObject(key));
                m.put("revisionDue",r.getBoolean("revisionDue")); out.add(m);
            }}
        }
        return out;
    }

    public List<String> collections(int uid) throws SQLException {
        List<String> out=new ArrayList<>();
        String sql="SELECT DISTINCT COALESCE(d.collection_name,'Unsorted') name FROM bookmarks b LEFT JOIN bookmark_details d ON d.user_id=b.user_id AND d.problem_id=b.problem_id WHERE b.user_id=? ORDER BY name";
        try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement(sql)){s.setInt(1,uid);try(ResultSet r=s.executeQuery()){while(r.next())out.add(r.getString(1));}}
        return out;
    }

    public void saveDetails(int uid, int problemId, String collection, String priority, String insight,
                            String pattern, String timeComplexity, String spaceComplexity,
                            String mistakes, String hint, String notes) throws SQLException {
        try(Connection c=DBConnection.getConnection()) {
            try(PreparedStatement check=c.prepareStatement("SELECT 1 FROM bookmarks b JOIN problems p ON p.id=b.problem_id AND p.user_id=b.user_id WHERE b.user_id=? AND b.problem_id=?")){
                check.setInt(1,uid);check.setInt(2,problemId);try(ResultSet r=check.executeQuery()){if(!r.next())throw new SQLException("Bookmark not found for this user.");}
            }
            String p = ("High".equals(priority)||"Low".equals(priority))?priority:"Normal";
            String col = clean(collection,100); if(col.isBlank())col="Unsorted";
            String sql="INSERT INTO bookmark_details(user_id,problem_id,collection_name,priority,key_insight,algorithm_pattern,time_complexity,space_complexity,mistake_notes,hint_notes,learning_notes) VALUES(?,?,?,?,?,?,?,?,?,?,?) " +
                    "ON DUPLICATE KEY UPDATE collection_name=VALUES(collection_name),priority=VALUES(priority),key_insight=VALUES(key_insight),algorithm_pattern=VALUES(algorithm_pattern),time_complexity=VALUES(time_complexity),space_complexity=VALUES(space_complexity),mistake_notes=VALUES(mistake_notes),hint_notes=VALUES(hint_notes),learning_notes=VALUES(learning_notes)";
            try(PreparedStatement s=c.prepareStatement(sql)){s.setInt(1,uid);s.setInt(2,problemId);s.setString(3,col);s.setString(4,p);s.setString(5,clean(insight,12000));s.setString(6,clean(pattern,150));s.setString(7,clean(timeComplexity,80));s.setString(8,clean(spaceComplexity,80));s.setString(9,clean(mistakes,12000));s.setString(10,clean(hint,12000));s.setString(11,clean(notes,12000));s.executeUpdate();}
        }
    }

    public List<Map<String,Object>> similarProblems(int uid, int problemId) throws SQLException {
        List<Map<String,Object>> out=new ArrayList<>();
        String sql="SELECT p.id,p.title,p.platform,p.difficulty,p.topic,p.status,p.problem_url url, " +
                "CASE WHEN NULLIF(TRIM(p.topic),'') IS NOT NULL AND LOWER(p.topic)=LOWER(src.topic) THEN 'Same topic' ELSE 'Similar difficulty' END reason " +
                "FROM problems src JOIN problems p ON p.user_id=src.user_id AND p.id<>src.id " +
                "AND ((NULLIF(TRIM(src.topic),'') IS NOT NULL AND LOWER(p.topic)=LOWER(src.topic)) OR p.difficulty=src.difficulty) " +
                "WHERE src.user_id=? AND src.id=? ORDER BY (LOWER(COALESCE(p.topic,''))=LOWER(COALESCE(src.topic,''))) DESC,(p.status='Pending') DESC,p.difficulty,p.title LIMIT 12";
        try(Connection c=DBConnection.getConnection();PreparedStatement s=c.prepareStatement(sql)){s.setInt(1,uid);s.setInt(2,problemId);try(ResultSet r=s.executeQuery()){while(r.next()){Map<String,Object> m=new LinkedHashMap<>();for(String k:new String[]{"id","title","platform","difficulty","topic","status","url","reason"})m.put(k,r.getObject(k));out.add(m);}}}
        return out;
    }

    private String clean(String value,int max){String s=value==null?"":value.trim();return s.length()>max?s.substring(0,max):s;}
}
