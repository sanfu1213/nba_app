package com.example.myapplication;

import android.app.Application;

import com.example.myapplication.common.TeamLogoRepo;
import com.google.firebase.FirebaseApp;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreSettings;

import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public class App extends Application {

    private static final ZoneId Z_TW = ZoneId.of("Asia/Taipei");
    private static final DateTimeFormatter ISO_Z =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);

    @Override public void onCreate() {
        super.onCreate();

        // Firebase 初始化 + 開啟離線快取
        FirebaseApp.initializeApp(this);
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        FirebaseFirestoreSettings settings = new FirebaseFirestoreSettings.Builder()
                .setPersistenceEnabled(true)   // 啟用本地快取
                .build();
        db.setFirestoreSettings(settings);

        // 1) 預先載入球隊 logo 對照（含你 Firestore → Map 的索引）
        TeamLogoRepo.getInstance().ensureLoaded(this, db, null);

        // 2) 預先把近期賽事文件載入本地快取（TeamDetailActivity 查詢時可即刻命中）
        preloadGamesWindow(db, 21, 21);  // 過去 21 天 + 未來 21 天
    }

    /** 把一段日期範圍內的 nba_games 先拉到本地快取。*/
    private void preloadGamesWindow(FirebaseFirestore db, int pastDays, int futureDays) {
        ZonedDateTime nowTW = ZonedDateTime.now(Z_TW);

        ZonedDateTime startLocal = nowTW.minusDays(pastDays).toLocalDate().atStartOfDay(Z_TW);
        ZonedDateTime endLocal   = nowTW.plusDays(futureDays).toLocalDate().atStartOfDay(Z_TW);

        String startIso = startLocal.withZoneSameInstant(ZoneOffset.UTC).format(ISO_Z);
        String endIso   = endLocal.withZoneSameInstant(ZoneOffset.UTC).format(ISO_Z);

        db.collection("nba_games")
                .orderBy("date_utc")
                .whereGreaterThanOrEqualTo("date_utc", startIso)
                .whereLessThan("date_utc", endIso)
                .limit(1200) // 安全上限，僅為預熱，不做任何 UI 使用
                .get()
                .addOnSuccessListener(snap -> { /* no-op: 目的只是把文件放進快取 */ })
                .addOnFailureListener(e -> { /* 忽略。即使失敗也不影響正常流程 */ });
    }
}