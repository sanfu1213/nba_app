package com.example.myapplication.playerSearch;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashSet;
import java.util.Set;

public class FavoriteStore {
    private static final String SP_NAME = "player_prefs";
    private static final String KEY_FAVS = "fav_player_ids";
    private final SharedPreferences sp;

    public FavoriteStore(Context ctx) {
        sp = ctx.getApplicationContext().getSharedPreferences(SP_NAME, Context.MODE_PRIVATE);
    }

    public Set<String> getAll() {
        Set<String> s = sp.getStringSet(KEY_FAVS, null);
        return (s == null) ? new HashSet<>() : new HashSet<>(s);
    }

    public boolean contains(String id) {
        if (id == null || id.trim().isEmpty()) return false;
        return getAll().contains(id.trim());
    }

    public void add(String id) {
        if (id == null || id.trim().isEmpty()) return;
        Set<String> s = getAll();
        s.add(id.trim());
        sp.edit().putStringSet(KEY_FAVS, s).apply();
    }

    public void remove(String id) {
        if (id == null || id.trim().isEmpty()) return;
        Set<String> s = getAll();
        s.remove(id.trim());
        sp.edit().putStringSet(KEY_FAVS, s).apply();
    }

    /** 一鍵清空所有最愛，用於你現在的「重置」需求 */
    public void clearAll() {
        sp.edit().remove(KEY_FAVS).apply();
    }
}