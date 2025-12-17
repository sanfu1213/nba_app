package com.example.myapplication;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.widget.Toast;

import androidx.core.app.NotificationCompat;

public class ReminderReceiver extends BroadcastReceiver {
    private static final String CHANNEL_ID = "game_reminder_channel";

    @Override
    public void onReceive(Context context, Intent intent) {
        String team = intent.getStringExtra("team");

        // ✅ 測試：廣播是否真的被觸發
        Toast.makeText(context, "收到提醒：" + team, Toast.LENGTH_SHORT).show();

        // 點通知會回到 App 主頁
        Intent notificationIntent = new Intent(context, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context,
                0,
                notificationIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);

        // ✅ Android 8.0+ 需要創建通知頻道
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "比賽提醒",
                    NotificationManager.IMPORTANCE_HIGH
            );
            channel.setDescription("提醒使用者比賽即將開始");
            manager.createNotificationChannel(channel);
        }

        // ✅ 建立通知內容
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)  // 建議先用系統圖示測試
                .setContentTitle("比賽提醒")
                .setContentText("即將開始：" + team)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH); // 對 Android 7.1 以下有效

        // 發送通知
        manager.notify((int) System.currentTimeMillis(), builder.build());
    }
}
