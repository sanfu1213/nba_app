package com.example.myapplication.common;

import android.content.Context;

import com.example.myapplication.R;

import java.util.Locale;

public final class LogoResolver {
    private LogoResolver() {}

    /** 依縮寫回傳 drawable 資源 id；找不到就回預設 ic_team。 */
    public static int getLogoRes(Context ctx, String abbr) {
        if (abbr == null || abbr.trim().isEmpty()) return R.drawable.ic_team;
        String key = "nba_logo_" + abbr.trim().toLowerCase(Locale.US); // e.g. nba_logo_hou
        int id = ctx.getResources().getIdentifier(key, "drawable", ctx.getPackageName());
        return id != 0 ? id : R.drawable.ic_team;
    }
}