package com.example.myapplication.gameSchedule;

import android.content.Context;
import android.content.Intent;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.myapplication.R;
import com.example.myapplication.teamSearch.ImageLoader;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.DocumentSnapshot;

import java.lang.reflect.Method;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.*;

/** 賽程列表 Adapter（含「設定提醒」資料打包） */
public class GameAdapter extends RecyclerView.Adapter<GameAdapter.VH> {

    // Abbreviation to official team ID map
    private static final Map<String, String> IDMAP = new HashMap<>();
    static {
        IDMAP.put("ATL","1610612737"); IDMAP.put("BOS","1610612738"); IDMAP.put("CLE","1610612739");
        IDMAP.put("NOP","1610612740"); IDMAP.put("CHI","1610612741"); IDMAP.put("DAL","1610612742");
        IDMAP.put("DEN","1610612743"); IDMAP.put("GSW","1610612744"); IDMAP.put("HOU","1610612745");
        IDMAP.put("LAC","1610612746"); IDMAP.put("LAL","1610612747"); IDMAP.put("MIA","1610612748");
        IDMAP.put("MIL","1610612749"); IDMAP.put("MIN","1610612750"); IDMAP.put("BKN","1610612751");
        IDMAP.put("NYK","1610612752"); IDMAP.put("ORL","1610612753"); IDMAP.put("IND","1610612754");
        IDMAP.put("PHI","1610612755"); IDMAP.put("PHX","1610612756"); IDMAP.put("POR","1610612757");
        IDMAP.put("SAC","1610612758"); IDMAP.put("SAS","1610612759"); IDMAP.put("TOR","1610612761");
        IDMAP.put("UTA","1610612762"); IDMAP.put("MEM","1610612763"); IDMAP.put("WAS","1610612764");
        IDMAP.put("OKC","1610612765"); IDMAP.put("CHA","1610612766");
    }

    public interface OnItemClickListener { void onItemClick(Game g); }

    public interface OnReminderClickListener { void onReminderClick(ReminderPayload p); }

    public interface OnTeamClickListener {
        void onTeamClick(String teamAbbr, String teamId, String teamFullName, String teamCity);
    }
    private final FirebaseFirestore db;

    public static final class ReminderPayload {
        public final String awayAbbr, homeAbbr;
        public final long startMillisUtc;
        public final String startHHmmTaipei;

        public ReminderPayload(String awayAbbr, String homeAbbr, long startMillisUtc, String startHHmmTaipei) {
            this.awayAbbr = awayAbbr;
            this.homeAbbr = homeAbbr;
            this.startMillisUtc = startMillisUtc;
            this.startHHmmTaipei = startHHmmTaipei;
        }
    }

    private static final String TAG = "GameAdapter";

    private final List<Game> data = new ArrayList<>();
    private OnItemClickListener listener;
    private OnReminderClickListener reminderListener;
    private OnTeamClickListener teamClickListener;

    private final SimpleDateFormat isoUtc = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
    private final SimpleDateFormat twHM   = new SimpleDateFormat("HH:mm", Locale.TAIWAN);

    private final Context ctx;

    public GameAdapter(Context ctx, FirebaseFirestore db) {
        this.ctx = ctx.getApplicationContext();
        this.db  = db;
        isoUtc.setTimeZone(TimeZone.getTimeZone("UTC"));
        twHM.setTimeZone(TimeZone.getTimeZone("Asia/Taipei"));
        setHasStableIds(true);
    }

    public void setOnItemClickListener(OnItemClickListener l) { this.listener = l; }

    public void setOnReminderClickListener(OnReminderClickListener l) { this.reminderListener = l; }

    public void setOnTeamClickListener(OnTeamClickListener l) { this.teamClickListener = l; }

    public void setData(List<Game> list) {
        data.clear();
        if (list != null) data.addAll(list);
        notifyDataSetChanged();
    }

    @Override
    public long getItemId(int position) {
        Game g = data.get(position);
        String key = g.getGame_id() != null ? g.getGame_id() : g.getId();
        return key != null ? key.hashCode() : RecyclerView.NO_ID;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_game, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        Game g = data.get(position);

        String timeLocal = formatTWTime(g);
        String tag = deriveStatusTag(g);
        h.tvStatusTime.setText(tag == null ? timeLocal : timeLocal + "（" + tag + "）");

        String awayAbbr   = extractAbbrVisitor(g);
        String homeAbbr   = extractAbbrHome(g);
        String awayNick   = extractNicknameVisitor(g);
        String homeNick   = extractNicknameHome(g);
        String awayNameEn = extractNameVisitor(g);
        String homeNameEn = extractNameHome(g);
        String awayCity   = extractCityVisitor(g);
        String homeCity   = extractCityHome(g);

        String awayLine1 = zhFromAbbr(awayAbbr, awayNameEn);
        String homeLine1 = zhFromAbbr(homeAbbr, homeNameEn);
        String awayLine2 = firstNonEmptyIgnoreCase(awayNick, awayAbbr, "-");
        String homeLine2 = firstNonEmptyIgnoreCase(homeNick, homeAbbr, "-");
        h.tvAway.setText(awayLine1 + "\n" + awayLine2 + "\n客場");
        h.tvHome.setText(homeLine1 + "\n" + homeLine2 + "\n主場");

        String awayTeamId = IDMAP.get(awayAbbr.toUpperCase(Locale.US));
        String homeTeamId = IDMAP.get(homeAbbr.toUpperCase(Locale.US));

        ImageLoader.loadGameLogo(h.ivAwayLogo, awayAbbr, awayNameEn, awayTeamId);
        ImageLoader.loadGameLogo(h.ivHomeLogo, homeAbbr,  homeNameEn, homeTeamId);

        h.ivAwayLogo.setOnClickListener(v -> {
            if (teamClickListener != null) {
                teamClickListener.onTeamClick(
                        awayAbbr,
                        awayTeamId == null ? "" : awayTeamId,  // ★ 傳真 team_id
                        awayNameEn == null ? "" : awayNameEn,
                        awayCity == null ? "" : awayCity
                );
            }
        });

        h.ivHomeLogo.setOnClickListener(v -> {
            if (teamClickListener != null) {
                teamClickListener.onTeamClick(
                        homeAbbr,
                        homeTeamId == null ? "" : homeTeamId,  // ★ 傳真 team_id
                        homeNameEn == null ? "" : homeNameEn,
                        homeCity == null ? "" : homeCity
                );
            }
        });
        boolean notStarted = isNotStarted(g);
        if (notStarted) {
            h.tvScore.setVisibility(View.GONE);
            h.btnReminder.setVisibility(View.VISIBLE);
            h.btnReminder.setText("設定提醒");
            long startMsUtc = extractStartMillisUtc(g);
            ReminderPayload payload = new ReminderPayload(awayAbbr, homeAbbr, startMsUtc, timeLocal);
            h.btnReminder.setOnClickListener(v -> {
                if (reminderListener != null) reminderListener.onReminderClick(payload);
            });
        } else {
            h.btnReminder.setVisibility(View.GONE);
            h.tvScore.setVisibility(View.VISIBLE);
            h.tvScore.setText(g.getVisitorScore() + " : " + g.getHomeScore());
            h.tvScore.setOnClickListener(null);
        }

        h.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onItemClick(g);
        });
        Log.d("TEAM_ID_CHECK", "awayId=" + awayTeamId + " homeId=" + homeTeamId);
    }

    @Override
    public int getItemCount() { return data.size(); }

    private String extractAbbrVisitor(Game g) {
        return orFirstNonEmpty(
                callStr(g, "getVisitorAbbr"), callStr(g, "getVisitor_abbr"),
                callNestedStr(g, "getVisitor", "getAbbreviation"),
                callNestedStr(g, "getVisitor_team", "getAbbreviation")
        );
    }

    private String extractAbbrHome(Game g) {
        return orFirstNonEmpty(
                callStr(g, "getHomeAbbr"), callStr(g, "getHome_abbr"),
                callNestedStr(g, "getHome", "getAbbreviation"),
                callNestedStr(g, "getHome_team", "getAbbreviation")
        );
    }

    private String extractNameVisitor(Game g) {
        return orFirstNonEmpty(
                callStr(g, "getVisitorName"), callStr(g, "getVisitor_name"),
                callNestedStr(g, "getVisitor", "getFull_name"),
                callNestedStr(g, "getVisitor_team", "getFull_name"),
                callNestedStr(g, "getVisitor", "getName"),
                callNestedStr(g, "getVisitor_team", "getName"),
                callNestedStr(g, "getVisitor", "getTeam_name"),
                callNestedStr(g, "getVisitor_team", "getTeam_name")
        );
    }

    private String extractNameHome(Game g) {
        return orFirstNonEmpty(
                callStr(g, "getHomeName"), callStr(g, "getHome_name"),
                callNestedStr(g, "getHome", "getFull_name"),
                callNestedStr(g, "getHome_team", "getFull_name"),
                callNestedStr(g, "getHome", "getName"),
                callNestedStr(g, "getHome_team", "getName"),
                callNestedStr(g, "getHome", "getTeam_name"),
                callNestedStr(g, "getHome_team", "getTeam_name")
        );
    }

    private String extractNicknameVisitor(Game g) {
        String fromDoc = orFirstNonEmpty(
                callNestedStr(g, "getVisitor_team", "getNickname"),
                callNestedStr(g, "getVisitor", "getNickname")
        );
        if (fromDoc != null) return fromDoc;
        return NICK_BY_ABBR.get(normalizeKey(extractAbbrVisitor(g)));
    }

    private String extractNicknameHome(Game g) {
        String fromDoc = orFirstNonEmpty(
                callNestedStr(g, "getHome_team", "getNickname"),
                callNestedStr(g, "getHome", "getNickname")
        );
        if (fromDoc != null) return fromDoc;
        return NICK_BY_ABBR.get(normalizeKey(extractAbbrHome(g)));
    }


    private String extractCityVisitor(Game g) {
        return g.getVisitorCity();
    }

    private String extractCityHome(Game g) {
        return g.getHomeCity();
    }

    private String orFirstNonEmpty(String... arr) {
        for (String s : arr) {
            if (s != null && !s.trim().isEmpty() && !"-".equals(s)) return s;
        }
        return null;
    }

    private String callStr(Object obj, String method) {
        try {
            Method m = obj.getClass().getMethod(method);
            Object v = m.invoke(obj);
            return v instanceof String ? (String) v : null;
        } catch (Exception ignore) {
            return null;
        }
    }

    private String callNestedStr(Object obj, String g1, String g2) {
        try {
            Method m1 = obj.getClass().getMethod(g1);
            Object o = m1.invoke(obj);
            if (o == null) return null;
            Method m2 = o.getClass().getMethod(g2);
            Object v = m2.invoke(o);
            return v instanceof String ? (String) v : null;
        } catch (Exception ignore) {
            return null;
        }
    }

    private boolean isNotStarted(Game g) {
        Integer p = g.getPeriod();
        return (p == null || p == 0) && g.getHomeScore() == 0 && g.getVisitorScore() == 0;
    }

    private static boolean looksLikeIsoUtc(String s) {
        if (s == null) return false;
        return s.length() >= 20 && s.charAt(4) == '-' && s.charAt(7) == '-' &&
                s.charAt(10) == 'T' && s.endsWith("Z");
    }

    private String formatTWTime(Game g) {
        String iso = callStr(g, "getDate_utc");
        if (looksLikeIsoUtc(iso)) {
            try {
                Date d = isoUtc.parse(iso);
                if (d != null) return twHM.format(d);
            } catch (ParseException ignore) { }
        }
        Timestamp ts = g.getStart_time_utc();
        if (ts != null) return twHM.format(ts.toDate());
        String maybeIso = g.getStatus();
        if (looksLikeIsoUtc(maybeIso)) {
            try {
                Date d = isoUtc.parse(maybeIso);
                if (d != null) return twHM.format(d);
            } catch (ParseException ignore) { }
        }
        return "--:--";
    }

    private long extractStartMillisUtc(Game g) {
        String iso = callStr(g, "getDate_utc");
        if (looksLikeIsoUtc(iso)) {
            try {
                Date d = isoUtc.parse(iso);
                if (d != null) return d.getTime();
            } catch (ParseException ignore) { }
        }
        Timestamp ts = g.getStart_time_utc();
        if (ts != null) return ts.toDate().getTime();
        String maybeIso = g.getStatus();
        if (looksLikeIsoUtc(maybeIso)) {
            try {
                Date d = isoUtc.parse(maybeIso);
                if (d != null) return d.getTime();
            } catch (ParseException ignore) { }
        }
        return 0L;
    }

    private String deriveStatusTag(Game g) {
        String s = g.getStatus();
        if (s != null && !looksLikeIsoUtc(s)) {
            if (s.equalsIgnoreCase("Scheduled")) return "未開賽";
            if (s.equalsIgnoreCase("Final"))     return "已完賽";
            return "進行中";
        }
        Integer p = g.getPeriod();
        int hs = g.getHomeScore();
        int vs = g.getVisitorScore();
        if ((p == null || p == 0) && hs == 0 && vs == 0) return "未開賽";
        if (hs > 0 || vs > 0) return "進行中";
        return null;
    }

    private static final Map<String, String> ZH_TEAM = createZhMap();

    private static Map<String, String> createZhMap() {
        HashMap<String, String> m = new HashMap<>();
        m.put("BOS","塞爾提克"); m.put("BKN","籃網"); m.put("NYK","尼克"); m.put("PHI","76人"); m.put("TOR","暴龍");
        m.put("CHI","公牛"); m.put("CLE","騎士"); m.put("DET","活塞"); m.put("IND","溜馬"); m.put("MIL","公鹿");
        m.put("ATL","老鷹"); m.put("CHA","黃蜂"); m.put("MIA","熱火"); m.put("ORL","魔術"); m.put("WAS","巫師");
        m.put("DEN","金塊"); m.put("MIN","灰狼"); m.put("OKC","雷霆"); m.put("POR","拓荒者"); m.put("UTA","爵士");
        m.put("GSW","勇士"); m.put("LAC","快艇"); m.put("LAL","湖人"); m.put("PHX","太陽"); m.put("SAC","國王");
        m.put("DAL","獨行俠"); m.put("HOU","火箭"); m.put("MEM","灰熊"); m.put("NOP","鵜鶘"); m.put("SAS","馬刺");
        return m;
    }

    private String zhFromAbbr(String abbr, String fallbackEnglishName) {
        String key = normalizeKey(abbr);
        String zh  = key == null ? null : ZH_TEAM.get(key);
        if (zh != null) return zh;
        return (fallbackEnglishName != null && !fallbackEnglishName.isEmpty()) ? fallbackEnglishName : "-";
    }

    private static final Map<String, String> NICK_BY_ABBR = createNickMap();

    private static Map<String, String> createNickMap() {
        HashMap<String, String> m = new HashMap<>();
        m.put("ATL","Hawks"); m.put("BOS","Celtics"); m.put("BKN","Nets"); m.put("NYK","Knicks");
        m.put("PHI","76ers"); m.put("TOR","Raptors"); m.put("CHI","Bulls"); m.put("CLE","Cavaliers");
        m.put("DET","Pistons"); m.put("IND","Pacers"); m.put("MIL","Bucks"); m.put("CHA","Hornets");
        m.put("MIA","Heat"); m.put("ORL","Magic"); m.put("WAS","Wizards"); m.put("DEN","Nuggets");
        m.put("MIN","Timberwolves"); m.put("OKC","Thunder"); m.put("POR","Trail Blazers"); m.put("UTA","Jazz");
        m.put("GSW","Warriors"); m.put("LAC","Clippers"); m.put("LAL","Lakers"); m.put("PHX","Suns");
        m.put("SAC","Kings"); m.put("DAL","Mavericks"); m.put("HOU","Rockets"); m.put("MEM","Grizzlies");
        m.put("NOP","Pelicans"); m.put("SAS","Spurs");
        return m;
    }

    private static String normalizeKey(String s) {
        return (s == null || s.trim().isEmpty() || "-".equals(s))
                ? null : s.trim().toUpperCase(Locale.US);
    }

    private static String firstNonEmptyIgnoreCase(String a, String b, String fallback) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        if (b != null && !b.trim().isEmpty()) return b.trim().toUpperCase(Locale.US);
        return fallback;
    }

    static class VH extends RecyclerView.ViewHolder {
        TextView tvStatusTime, tvScore, tvAway, tvHome, btnReminder;
        ImageView ivAwayLogo, ivHomeLogo;

        VH(@NonNull View itemView) {
            super(itemView);
            tvStatusTime = itemView.findViewById(R.id.tvStatusTime);
            tvScore      = itemView.findViewById(R.id.tvScore);
            btnReminder  = itemView.findViewById(R.id.btnReminder);
            tvAway       = itemView.findViewById(R.id.tvAway);
            tvHome       = itemView.findViewById(R.id.tvHome);
            ivAwayLogo   = itemView.findViewById(R.id.ivAwayLogo);
            ivHomeLogo   = itemView.findViewById(R.id.ivHomeLogo);
        }
    }

    // private void fetchRealTeamIdThenOpen(String abbr, String fullName, String city) {
    //     if (abbr == null || abbr.trim().isEmpty()) return;
    //     String key = abbr.trim().toUpperCase(Locale.US);
    //
    //     db.collection("nba_teams")
    //             .whereEqualTo("abbreviation", key)
    //             .limit(1)
    //             .get()
    //             .addOnSuccessListener(snap -> {
    //                 String realId = "";
    //                 String realFull = fullName;
    //                 String realCity = city;
    //
    //                 if (snap != null && !snap.isEmpty()) {
    //                     DocumentSnapshot d = snap.getDocuments().get(0);
    //                     realId = String.valueOf(d.get("id"));
    //                     realFull = realFull == null || realFull.isEmpty() ? String.valueOf(d.get("full_name")) : realFull;
    //                     realCity = realCity == null || realCity.isEmpty() ? String.valueOf(d.get("city")) : realCity;
    //                 }
    //
    //                 Intent it = new Intent(ctx, com.example.myapplication.teamSearch.TeamDetailActivity.class);
    //                 it.putExtra("team_id", realId);
    //                 it.putExtra("abbreviation", key);
    //                 it.putExtra("full_name", realFull == null ? "" : realFull);
    //                 it.putExtra("city", realCity == null ? "" : realCity);
    //                 it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    //                 ctx.startActivity(it);
    //             });
    // }

    private void openTeamDetail(String abbr, String teamId, String fullName, String city) {
        Intent it = new Intent(ctx, com.example.myapplication.teamSearch.TeamDetailActivity.class);
        it.putExtra("team_id", teamId);
        it.putExtra("abbreviation", abbr);
        it.putExtra("full_name", fullName == null ? "" : fullName);
        it.putExtra("city", city == null ? "" : city);
        it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(it);
    }
}