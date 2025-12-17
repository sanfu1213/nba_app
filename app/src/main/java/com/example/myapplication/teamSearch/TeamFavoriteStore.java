// app/src/main/java/com/example/myapplication/teamSearch/TeamFavoriteStore.java
package com.example.myapplication.teamSearch;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

public class TeamFavoriteStore {
    private static final String SP_NAME = "team_prefs";
    private static final String KEY_FAVS = "fav_team_ids";

    private static TeamFavoriteStore instance;
    private final SharedPreferences sp;

    // 私有建構子
    private TeamFavoriteStore(Context ctx) {
        sp = ctx.getApplicationContext().getSharedPreferences(SP_NAME, Context.MODE_PRIVATE);
    }

    // 單例
    public static synchronized TeamFavoriteStore getInstance(Context ctx) {
        if (instance == null) {
            instance = new TeamFavoriteStore(ctx);
        }
        return instance;
    }

    // 取得所有收藏的 team_id
    public Set<String> getAll() {
        Set<String> s = sp.getStringSet(KEY_FAVS, null);
        return (s == null) ? new HashSet<>() : new HashSet<>(s);
    }

    // 判斷是否已收藏
    public boolean contains(String id) {
        if (id == null || id.trim().isEmpty()) return false;
        return getAll().contains(id.trim());
    }

    // 新增收藏
    public void add(String id) {
        if (id == null || id.trim().isEmpty()) return;
        Set<String> s = getAll();
        s.add(id.trim());
        sp.edit().putStringSet(KEY_FAVS, s).apply();
    }

    // 移除收藏
    public void remove(String id) {
        if (id == null || id.trim().isEmpty()) return;
        Set<String> s = getAll();
        s.remove(id.trim());
        sp.edit().putStringSet(KEY_FAVS, s).apply();
    }

    // 清空所有收藏
    public void clearAll() {
        sp.edit().remove(KEY_FAVS).apply();
    }
}