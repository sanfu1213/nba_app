// app/src/main/java/com/example/myapplication/common/TeamLogoRepo.java
package com.example.myapplication.common;

import android.content.Context;

import androidx.annotation.Nullable;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class TeamLogoRepo {

    private static final TeamLogoRepo INSTANCE = new TeamLogoRepo();
    public static TeamLogoRepo getInstance() { return INSTANCE; }

    private final Map<String, String> logos = new ConcurrentHashMap<>();
    private volatile boolean loaded = false;
    private final Object lock = new Object();

    private TeamLogoRepo() {}

    /** 是否已載入完成（給外部檢查用） */
    public boolean isLoaded() {
        return loaded;
    }

    /** 讀 logo 對照。key 可用：縮寫、英文全名、中文名、team_id（10 位數字）。大小寫不敏感。 */
    @Nullable
    public String getLogo(@Nullable String key) {
        if (key == null) return null;
        return logos.get(normalizeKey(key));
    }

    /** 可手動塞資料（測試或覆蓋）。 */
    public void putLogo(@Nullable String key, @Nullable String url) {
        if (key == null || url == null || url.trim().isEmpty()) return;
        logos.put(normalizeKey(key), normalizeUrl(url));
    }

    /**
     * 從 Firestore 的 "nba_teams" 一次載入並建立多鍵索引：
     * - id（team_id，10 位數字）
     * - abbreviation
     * - full_name
     * - name_zh / name_zh_tw（如果有）
     * 還會把 URL 正規化；若缺 logo_url 但有 team_id，就用 NBA CDN 規律 URL。
     */
    public void ensureLoaded(Context ctx, FirebaseFirestore db, @Nullable Runnable onReady) {
        if (loaded) {
            if (onReady != null) onReady.run();
            return;
        }
        synchronized (lock) {
            if (loaded) {
                if (onReady != null) onReady.run();
                return;
            }
            db.collection("nba_teams")
                    .get()
                    .addOnSuccessListener(snap -> {
                        if (snap != null) {
                            for (DocumentSnapshot d : snap.getDocuments()) {
                                String teamId = asString(d.get("id"));               // 1610612738
                                String abbr   = asString(d.get("abbreviation"));     // BOS
                                String full   = asString(d.get("full_name"));        // Boston Celtics
                                String zh     = asString(d.get("name_zh"));          // 塞爾提克（若有）
                                String zhTw   = asString(d.get("name_zh_tw"));       // 繁中（若有）
                                String url    = asString(d.get("logo_url"));         // http(s) 或 gs:// 或 //

                                if ((url == null || url.isEmpty()) && looksLikeTeamId(teamId)) {
                                    url = nbaCdnUrl(teamId); // 預設 CDN
                                }

                                index(abbr, url);
                                index(full, url);
                                index(zh, url);
                                index(zhTw, url);
                                index(teamId, url); // 允許用 team_id 直接取
                            }
                        }
                        loaded = true;
                        if (onReady != null) onReady.run();
                    })
                    .addOnFailureListener(e -> {
                        // 失敗也標記 loaded，避免無限等待；前端還有多重備援。
                        loaded = true;
                        if (onReady != null) onReady.run();
                    });
        }
    }

    // ---------------------- 工具 ----------------------

    private static void index(@Nullable String key, @Nullable String url) {
        if (key == null || url == null || url.trim().isEmpty()) return;
        INSTANCE.logos.put(normalizeKey(key), normalizeUrl(url));
    }

    private static String normalizeKey(String s) {
        return s.trim().toUpperCase(Locale.US);
    }

    /** 將 // 與 http:// 一律升級成 https://，gs:// 原樣保留交由 ImageLoader 處理。 */
    private static String normalizeUrl(String u) {
        String s = u.trim();
        if (s.startsWith("//")) return "https:" + s;
        if (s.startsWith("http://")) return "https://" + s.substring(7);
        return s;
    }

    private static boolean looksLikeTeamId(@Nullable String id) {
        return id != null && id.matches("^\\d{10}$");
    }

    private static String nbaCdnUrl(String teamId) {
        return "https://cdn.nba.com/logos/nba/" + teamId + "/global/L/logo.png";
    }

    private static String asString(@Nullable Object o) {
        return o == null ? null : String.valueOf(o);
    }
    public String getUrl(@Nullable String key) {
        return getLogo(key);
    }
}