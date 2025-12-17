package com.example.myapplication.playerSearch;

public class Player {
    private String id;
    private String first_name;
    private String last_name;
    private String full_name;

    private String team_abbr;
    private String position;

    // Firestore 可能出現 active 或 is_active，兩者都保留
    private Boolean active;
    private Boolean is_active;

    private String photo_url;

    public Player() {}

    // ---------- id ----------
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    // ---------- names ----------
    public String getFirst_name() { return first_name; }
    public String getLast_name()  { return last_name; }
    public String getFull_name()  { return full_name; }

    // ---------- team / pos ----------
    public String getTeam_abbr()  { return team_abbr; }
    public String getPosition()   { return position; }

    // ---------- active ----------
    public Boolean getActive()    { return active; }
    public Boolean getIs_active() { return (is_active != null) ? is_active : active; }

    // ---------- headshot ----------
    public String getPhoto_url()  { return photo_url; }
}