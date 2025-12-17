package com.example.myapplication;

import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.IBinder;

import androidx.annotation.Nullable;

public class TaskRemovalWatcher extends Service {

    // 與遊戲內使用到的偏好名稱/鍵保持一致
    private static final String PREF_NAME = "logo_game_stats";

    @Nullable @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        // ✅ 使用者從多工把 App 劃掉時會回呼這裡 → 清空資料
        SharedPreferences prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE);
        prefs.edit().clear().apply();
        stopSelf();
    }
}
