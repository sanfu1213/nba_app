package com.example.myapplication.teamSearch;

public class Team {
 private String id;            // Firestore doc id
 private String team_id;       // 10 位數字字串
 private String full_name;
 private String abbreviation;  // 例：ATL
 private String nickname;      // 例：Hawks
 private String city;
 private String state;
 private Long year_founded;    // 用 Long 儲存年份
 private String logo_url;

 public Team() {}

 // ---------- Getters ----------
 public String getId() { return id; }
 public String getTeam_id() { return team_id; }
 public String getFull_name() { return full_name; }
 public String getAbbreviation() { return abbreviation; }
 public String getNickname() { return nickname; }
 public String getCity() { return city; }
 public String getState() { return state; }
 public Long getYear_founded() { return year_founded; }
 public String getLogo_url() { return logo_url; }

 // ---------- Setters ----------
 public void setId(String id) { this.id = id; }
 public void setTeam_id(String team_id) { this.team_id = team_id; }
 public void setFull_name(String full_name) { this.full_name = full_name; }
 public void setAbbreviation(String abbreviation) { this.abbreviation = abbreviation; }
 public void setNickname(String nickname) { this.nickname = nickname; }
 public void setCity(String city) { this.city = city; }
 public void setState(String state) { this.state = state; }
 public void setYear_founded(Long year_founded) { this.year_founded = year_founded; }
 public void setLogo_url(String logo_url) { this.logo_url = logo_url; }

 // ---------- 工具 ----------
 /** 統一回傳可用作 key 的值（team_id > id > abbreviation） */
 public String getKey() {
  if (team_id != null && !team_id.trim().isEmpty()) return team_id.trim();
  if (id != null && !id.trim().isEmpty()) return id.trim();
  if (abbreviation != null && !abbreviation.trim().isEmpty()) return abbreviation.trim().toUpperCase();
  return null;
 }

 @Override
 public String toString() {
  return "Team{" +
          "id='" + id + '\'' +
          ", team_id='" + team_id + '\'' +
          ", full_name='" + full_name + '\'' +
          ", abbreviation='" + abbreviation + '\'' +
          ", nickname='" + nickname + '\'' +
          ", city='" + city + '\'' +
          ", state='" + state + '\'' +
          ", year_founded=" + year_founded +
          ", logo_url='" + logo_url + '\'' +
          '}';
 }
}