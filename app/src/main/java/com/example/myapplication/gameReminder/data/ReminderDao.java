package com.example.myapplication.gameReminder.data;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;

import java.util.List;

@Dao
public interface ReminderDao {

    @Insert
    void insert(ReminderEntity reminder);

    @Delete
    void delete(ReminderEntity reminder);

    // 原本的：依時間由早到晚
    @Query("SELECT * FROM reminder_table ORDER BY timeMillis ASC")
    List<ReminderEntity> getAll();

    // 新增的：依時間由晚到早（給 loadRemindersIntoList 用）
    @Query("SELECT * FROM reminder_table ORDER BY timeMillis DESC")
    List<ReminderEntity> getAllOrderByTimeDesc();

    // 新增的：用 id 刪除
    @Query("DELETE FROM reminder_table WHERE id = :id")
    void deleteById(int id);
}