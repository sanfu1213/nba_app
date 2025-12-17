package com.example.myapplication.gameSchedule;

import com.google.firebase.Timestamp;
import java.util.Map;

public class Game {
    private String id;                 // Firestore doc id
    private String game_id;
    private String game_date;          // "YYYY-MM-DD"（可選）
    private String status;             // "Scheduled" / "Final" / 進行中描述（舊資料也可能塞 ISO）
    private Integer period;            // 0=未開賽
    private String time;               // 例如剩餘時間（可空）
    private Timestamp start_time_utc;  // 若有就用
    private String date_utc;           // ★ ISO8601 UTC，例如 "2025-11-09T02:00:00Z"

    private Map<String, Object> home_team;    // {id, team_id, abbreviation, full_name, city, ...}
    private Map<String, Object> visitor_team; // {id, team_id, abbreviation, full_name, city, ...}
    private Map<String, Object> scores;       // {home, visitor}

    public Game() {}

    // --------- 基本 getter / setter ---------
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getGame_id() { return game_id; }
    public void setGame_id(String game_id) { this.game_id = game_id; }

    public String getGame_date() { return game_date; }
    public void setGame_date(String game_date) { this.game_date = game_date; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Integer getPeriod() { return period; }
    public void setPeriod(Integer period) { this.period = period; }

    public String getTime() { return time; }
    public void setTime(String time) { this.time = time; }

    public Timestamp getStart_time_utc() { return start_time_utc; }
    public void setStart_time_utc(Timestamp start_time_utc) { this.start_time_utc = start_time_utc; }

    // ★ 正確地回傳 Firestore 的 date_utc
    public String getDate_utc() { return date_utc; }
    public void setDate_utc(String date_utc) { this.date_utc = date_utc; }

    public Map<String, Object> getHome_team() { return home_team; }
    public void setHome_team(Map<String, Object> home_team) { this.home_team = home_team; }

    public Map<String, Object> getVisitor_team() { return visitor_team; }
    public void setVisitor_team(Map<String, Object> visitor_team) { this.visitor_team = visitor_team; }

    public Map<String, Object> getScores() { return scores; }
    public void setScores(Map<String, Object> scores) { this.scores = scores; }

    // --------- 便利方法（原本就有） ---------
    public String getHomeAbbr() { return mapStr(home_team, "abbreviation"); }
    public String getHomeName() { return mapStr(home_team, "full_name"); }
    public String getVisitorAbbr() { return mapStr(visitor_team, "abbreviation"); }
    public String getVisitorName() { return mapStr(visitor_team, "full_name"); }

    public int getHomeScore() { return mapInt(scores, "home"); }
    public int getVisitorScore() { return mapInt(scores, "visitor"); }

    // --------- 新增：從 map 直接拿 team_id / city 等 ---------
    // team_id / id
    public String getHomeTeamId() {
        String v = mapStr(home_team, "team_id");
        if (v != null && !v.isEmpty()) return v;
        return mapStr(home_team, "id");
    }

    public String getVisitorTeamId() {
        String v = mapStr(visitor_team, "team_id");
        if (v != null && !v.isEmpty()) return v;
        return mapStr(visitor_team, "id");
    }

    // city
    public String getHomeCity() {
        return mapStr(home_team, "city");
    }

    public String getVisitorCity() {
        return mapStr(visitor_team, "city");
    }

    // 如果之後需要 nickname 也可以這樣加：
    public String getHomeNickname() {
        return mapStr(home_team, "nickname");
    }

    public String getVisitorNickname() {
        return mapStr(visitor_team, "nickname");
    }

    // --------- 共用工具 ---------
    private static String mapStr(Map<String, Object> m, String k) {
        if (m == null) return null;
        Object v = m.get(k);
        return v != null ? String.valueOf(v) : null;
    }

    private static int mapInt(Map<String, Object> m, String k) {
        if (m == null) return 0;
        Object v = m.get(k);
        if (v instanceof Number) return ((Number) v).intValue();
        try { return Integer.parseInt(String.valueOf(v)); } catch (Exception ignore) { return 0; }
    }
}