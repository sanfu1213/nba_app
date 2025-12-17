package com.example.myapplication.playerSearch;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashSet;
import java.util.Set;

public class StarDefaultsStore {
    private static final String SP_NAME = "player_prefs";
    private static final String KEY_STAR_DEFAULTS = "star_default_player_ids";
    private final SharedPreferences sp;

    public StarDefaultsStore(Context ctx) {
        sp = ctx.getApplicationContext().getSharedPreferences(SP_NAME, Context.MODE_PRIVATE);
    }

    public Set<String> getAll() {
        Set<String> s = sp.getStringSet(KEY_STAR_DEFAULTS, null);
        return (s == null) ? new HashSet<>() : new HashSet<>(s);
    }

    public void replaceAll(Set<String> ids) {
        sp.edit().putStringSet(KEY_STAR_DEFAULTS, new HashSet<>(ids != null ? ids : new HashSet<>())).apply();
    }

    public void add(String id) {
        if (id == null || id.trim().isEmpty()) return;
        Set<String> s = getAll();
        s.add(id.trim());
        sp.edit().putStringSet(KEY_STAR_DEFAULTS, s).apply();
    }

    public void remove(String id) {
        if (id == null || id.trim().isEmpty()) return;
        Set<String> s = getAll();
        s.remove(id.trim());
        sp.edit().putStringSet(KEY_STAR_DEFAULTS, s).apply();
    }
}