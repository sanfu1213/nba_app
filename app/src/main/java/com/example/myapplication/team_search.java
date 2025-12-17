// app/src/main/java/com/example/myapplication/team_search.java
package com.example.myapplication;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.myapplication.teamSearch.Team;
import com.example.myapplication.teamSearch.TeamAdapter;
import com.example.myapplication.teamSearch.TeamDetailActivity;
import com.example.myapplication.teamSearch.TeamFavoriteStore;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.FirebaseApp;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class team_search extends AppCompatActivity {

    private static final String TAG = "team_search";

    private FirebaseFirestore db;
    private CollectionReference teamsRef;

    private TextInputEditText etQuery;
    private RecyclerView rvTeams;
    private ProgressBar progress;
    private TeamAdapter adapter;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable pendingSearch = null;
    private static final long DEBOUNCE_MS = 300;
    private static final int MIN_LEN = 2;
    private String lastIssuedQuery = "";

    // 最愛本機儲存
    private TeamFavoriteStore favStore;
    private final Set<String> favIds = new HashSet<>();

    // 目前畫面資料，給切換最愛後重排
    private List<Team> currentData = new ArrayList<>();

    // 廣播：詳細頁變更最愛時即時同步
    private BroadcastReceiver favReceiver;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_team_search);

        ImageView home = findViewById(R.id.home);
        etQuery   = findViewById(R.id.etQuery);
        rvTeams   = findViewById(R.id.rvTeams);
        progress  = findViewById(R.id.progress);

        if (home == null || etQuery == null || rvTeams == null || progress == null) {
            Log.e(TAG, "layout ids not found. check activity_team_search.xml ids.");
            return;
        }
        home.setOnClickListener(v -> startActivity(new Intent(this, MainActivity2.class)));

        // 最愛（單例）
        favStore = TeamFavoriteStore.getInstance(this);
        favIds.clear();
        favIds.addAll(favStore.getAll());

        // RecyclerView
        rvTeams.setLayoutManager(new LinearLayoutManager(this));
        adapter = new TeamAdapter();
        rvTeams.setAdapter(adapter);
        adapter.setFavoriteIds(favIds);

        // 點擊卡片 → 詳細頁
        adapter.setOnItemClickListener(team -> {
            Intent i = new Intent(this, com.example.myapplication.teamSearch.TeamDetailActivity.class);
            i.putExtra("doc_id", nz(team.getId()));
            i.putExtra("team_id", nz(team.getTeam_id()));
            i.putExtra("full_name", nz(team.getFull_name()));
            i.putExtra("abbreviation", nz(team.getAbbreviation()));
            i.putExtra("city", nz(team.getCity()));
            Long founded = team.getYear_founded();
            i.putExtra("year_founded", founded != null ? founded : 0L);
            startActivity(i);
        });

        // 點空心/紅心 → 同步最愛並重排
        adapter.setOnFavoriteChangedListener((team, isFavorite) -> {
            String key = team != null ? team.getKey() : null;
            if (key == null || key.isEmpty()) return;
            if (isFavorite) favStore.add(key); else favStore.remove(key);
            refreshFavoritesAndResort();
        });

        // 預設顯示 30 隊，並依最愛排序
        List<Team> base = prebuiltThirtyTeams();
        sortWithFavorites(base);
        currentData = base;
        adapter.setData(base);

        // Firebase
        try { FirebaseApp.initializeApp(this); } catch (Exception ignored) {}
        try {
            db = FirebaseFirestore.getInstance();
            teamsRef = db.collection("nba_teams");
        } catch (Exception e) {
            Log.e(TAG, "Firestore getInstance failed: " + e.getMessage());
        }

        // 搜尋
        etQuery.addTextChangedListener(new SimpleTextWatcher() {
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (pendingSearch != null) handler.removeCallbacks(pendingSearch);
                final String raw = s.toString().trim();
                if (raw.isEmpty()) {
                    List<Team> base2 = prebuiltThirtyTeams();
                    sortWithFavorites(base2);
                    currentData = base2;
                    adapter.setData(base2);
                    showLoading(false);
                    return;
                }
                pendingSearch = () -> {
                    if (raw.length() < MIN_LEN) {
                        List<Team> base3 = prebuiltThirtyTeams();
                        sortWithFavorites(base3);
                        currentData = base3;
                        adapter.setData(base3);
                        showLoading(false);
                        return;
                    }
                    doRankedSearch(raw);
                };
                handler.postDelayed(pendingSearch, DEBOUNCE_MS);
            }
        });

        // 廣播接收器：詳細頁即時推送最愛變更
        favReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context ctx, Intent intent) {
                if (intent == null) return;
                if (!TeamDetailActivity.ACTION_TEAM_FAV_CHANGED.equals(intent.getAction())) return;
                refreshFavoritesAndResort();
            }
        };
    }

    @Override
    protected void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter(TeamDetailActivity.ACTION_TEAM_FAV_CHANGED);
        // Android 13+ 要求指定旗標；使用 ContextCompat 可向下相容
        ContextCompat.registerReceiver(
                this,
                favReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
        );
    }

    @Override protected void onResume() {
        super.onResume();
        refreshFavoritesAndResort();
    }

    @Override protected void onStop() {
        super.onStop();
        try { unregisterReceiver(favReceiver); } catch (Exception ignored) {}
    }

    private void refreshFavoritesAndResort() {
        favIds.clear();
        favIds.addAll(favStore.getAll());
        adapter.setFavoriteIds(favIds);
        sortWithFavorites(currentData);
        adapter.setData(currentData);
    }

    private void doRankedSearch(String qRaw) {
        if (teamsRef == null) {
            Log.w(TAG, "teamsRef is null. fallback to prebuilt list.");
            List<Team> base = prebuiltThirtyTeams();
            sortWithFavorites(base);
            currentData = base;
            adapter.setData(base);
            showLoading(false);
            return;
        }

        showLoading(true);
        final String q = qRaw.toLowerCase(Locale.ROOT);
        lastIssuedQuery = q;

        teamsRef.whereArrayContains("keywords", q)
                .limit(40)
                .get()
                .addOnSuccessListener(snap -> {
                    if (!q.equals(lastIssuedQuery)) return;
                    List<Team> list = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : snap) {
                        Team t = new Team();

                        // Firestore doc id
                        t.setId(doc.getId());

                        // team_id 可能是 Long，也可能未來你自己改成 String，統一轉成字串塞進 Team
                        Object rawTeamId = doc.get("team_id");
                        if (rawTeamId instanceof Long) {
                            t.setTeam_id(String.valueOf((Long) rawTeamId));
                        } else if (rawTeamId != null) {
                            t.setTeam_id(String.valueOf(rawTeamId));
                        }

                        // 其他欄位照字串讀
                        t.setFull_name(doc.getString("full_name"));
                        t.setAbbreviation(doc.getString("abbreviation"));
                        t.setCity(doc.getString("city"));

                        // year_founded 可能是 Long，安全地抓
                        Long founded = null;
                        try {
                            founded = doc.getLong("year_founded");
                        } catch (Exception ignored) {}
                        t.setYear_founded(founded);

                        list.add(t);
                    }
                    if (list.isEmpty()) list = prebuiltThirtyTeams();
                    sortWithFavorites(list);
                    currentData = list;
                    adapter.setFavoriteIds(favStore.getAll());
                    adapter.setData(list);
                    showLoading(false);
                });
    }

    private void sortWithFavorites(List<Team> list) {
        if (list == null) return;
        final Set<String> favNow = favStore.getAll();
        list.sort(Comparator
                .comparing((Team t) -> isFavorite(t, favNow) ? 0 : 1)
                .thenComparing(t -> nz(t.getAbbreviation()).toUpperCase(Locale.US))
                .thenComparing(t -> nz(t.getFull_name())));
    }

    private boolean isFavorite(Team t, Set<String> favNow) {
        String key = t != null ? t.getKey() : null;
        return key != null && favNow.contains(key);
    }

    private void showLoading(boolean show) {
        if (progress != null) progress.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (pendingSearch != null) handler.removeCallbacks(pendingSearch);
    }

    private List<Team> prebuiltThirtyTeams() {
        List<Team> out = new ArrayList<>();
        List<String[]> rows = Arrays.asList(
                new String[]{"1610612737","Atlanta Hawks","ATL","Atlanta","1949"},
                new String[]{"1610612738","Boston Celtics","BOS","Boston","1946"},
                new String[]{"1610612751","Brooklyn Nets","BKN","Brooklyn","1967"},
                new String[]{"1610612752","New York Knicks","NYK","New York","1946"},
                new String[]{"1610612755","Philadelphia 76ers","PHI","Philadelphia","1946"},
                new String[]{"1610612761","Toronto Raptors","TOR","Toronto","1995"},
                new String[]{"1610612741","Chicago Bulls","CHI","Chicago","1966"},
                new String[]{"1610612739","Cleveland Cavaliers","CLE","Cleveland","1970"},
                new String[]{"1610612765","Detroit Pistons","DET","Detroit","1948"},
                new String[]{"1610612754","Indiana Pacers","IND","Indianapolis","1967"},
                new String[]{"1610612749","Milwaukee Bucks","MIL","Milwaukee","1968"},
                new String[]{"1610612766","Charlotte Hornets","CHA","Charlotte","1988"},
                new String[]{"1610612748","Miami Heat","MIA","Miami","1988"},
                new String[]{"1610612753","Orlando Magic","ORL","Orlando","1989"},
                new String[]{"1610612764","Washington Wizards","WAS","Washington","1961"},
                new String[]{"1610612743","Denver Nuggets","DEN","Denver","1967"},
                new String[]{"1610612750","Minnesota Timberwolves","MIN","Minneapolis","1989"},
                new String[]{"1610612760","Oklahoma City Thunder","OKC","Oklahoma City","1967"},
                new String[]{"1610612757","Portland Trail Blazers","POR","Portland","1970"},
                new String[]{"1610612762","Utah Jazz","UTA","Salt Lake City","1974"},
                new String[]{"1610612744","Golden State Warriors","GSW","San Francisco","1946"},
                new String[]{"1610612746","LA Clippers","LAC","Los Angeles","1970"},
                new String[]{"1610612747","Los Angeles Lakers","LAL","Los Angeles","1947"},
                new String[]{"1610612756","Phoenix Suns","PHX","Phoenix","1968"},
                new String[]{"1610612758","Sacramento Kings","SAC","Sacramento","1948"},
                new String[]{"1610612742","Dallas Mavericks","DAL","Dallas","1980"},
                new String[]{"1610612745","Houston Rockets","HOU","Houston","1967"},
                new String[]{"1610612763","Memphis Grizzlies","MEM","Memphis","1995"},
                new String[]{"1610612740","New Orleans Pelicans","NOP","New Orleans","2002"},
                new String[]{"1610612759","San Antonio Spurs","SAS","San Antonio","1976"}
        );
        for (String[] r : rows) {
            Team t = new Team();
            t.setId(r[0]);
            t.setTeam_id(r[0]);
            t.setFull_name(r[1]);
            t.setAbbreviation(r[2]);
            t.setCity(r[3]);
            try { t.setYear_founded(Long.valueOf(r[4])); } catch (Exception ignored) {}
            out.add(t);
        }
        return out;
    }

    private static String nz(String s) { return s == null ? "" : s; }

    private abstract static class SimpleTextWatcher implements android.text.TextWatcher {
        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
        @Override public void afterTextChanged(android.text.Editable s) {}
    }
}