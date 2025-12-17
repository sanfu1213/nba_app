package com.example.myapplication.gameReminder.data;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "reminder_table")
public class ReminderEntity {

    @PrimaryKey(autoGenerate = true)
    public int id;

    public String awayTeam;
    public String homeTeam;
    public long timeMillis;

    public ReminderEntity(String awayTeam, String homeTeam, long timeMillis) {
        this.awayTeam = awayTeam;
        this.homeTeam = homeTeam;
        this.timeMillis = timeMillis;
    }
}
