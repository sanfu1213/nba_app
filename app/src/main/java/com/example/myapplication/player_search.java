package com.example.myapplication;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.Toast;


import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.myapplication.playerSearch.FavoriteStore;
import com.example.myapplication.playerSearch.StarDefaultsStore;
import com.example.myapplication.playerSearch.Player;
import com.example.myapplication.playerSearch.PlayerAdapter;
import com.example.myapplication.playerSearch.PlayerDetailActivity;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.FirebaseApp;
import com.google.firebase.firestore.*;

import java.util.*;

public class player_search extends AppCompatActivity {

    private FirebaseFirestore db;
    private CollectionReference playersRef;

    private TextInputEditText etQuery;
    private ProgressBar progress;
    private RecyclerView rvPlayers;
    private PlayerAdapter adapter;
    private ChipGroup chipsFilter;
    private Chip chipAll, chipActive, chipInactive;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable pendingSearch = null;
    private static final long DEBOUNCE_MS = 300;
    private static final int MIN_LEN = 2;
    private String lastIssuedQuery = "";

    private FavoriteStore favStore;
    private StarDefaultsStore starStore;
    private final Set<String> seededStarIds = new HashSet<>();
    private List<Player> currentData = new ArrayList<>();

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_player_search);

        ImageView home = findViewById(R.id.home);
        home.setOnClickListener(v -> startActivity(new Intent(this, MainActivity2.class)));

        FirebaseApp.initializeApp(this);
        db = FirebaseFirestore.getInstance();
        playersRef = db.collection("nba_players");

        favStore  = new FavoriteStore(this);
        starStore = new StarDefaultsStore(this);

        etQuery  = findViewById(R.id.etQuery);
        progress = findViewById(R.id.progress);
        rvPlayers= findViewById(R.id.rvPlayers);
        chipsFilter = findViewById(R.id.chipsFilter);
        chipAll = findViewById(R.id.chipAll);
        chipActive = findViewById(R.id.chipActive);
        chipInactive = findViewById(R.id.chipInactive);

        rvPlayers.setLayoutManager(new LinearLayoutManager(this));
        adapter = new PlayerAdapter();
        rvPlayers.setAdapter(adapter);

        adapter.setFavoriteIds(favStore.getAll());
        adapter.setStarDefaultIds(starStore.getAll());
        adapter.setPinFavoritesFirst(true);

        adapter.setOnItemClickListener(player -> {
            Intent i = new Intent(this, PlayerDetailActivity.class);
            i.putExtra("doc_id", player.getId());
            i.putExtra("full_name", player.getFull_name());
            i.putExtra("first_name", player.getFirst_name());
            i.putExtra("last_name", player.getLast_name());
            i.putExtra("is_active", isActive(player));
            i.putExtra("photo_url", player.getPhoto_url());
            startActivity(i);
        });

        adapter.setOnFavoriteChangedListener((player, isFavorite) -> {
            String pid = (player != null) ? player.getId() : null;
            if (pid == null || pid.trim().isEmpty()) return;

            if (isFavorite) {
                favStore.add(pid);
                starStore.remove(pid);
            } else {
                favStore.remove(pid);
                if (seededStarIds.contains(pid)) starStore.add(pid);
                else starStore.remove(pid);
            }

            adapter.setFavoriteIds(favStore.getAll());
            adapter.setStarDefaultIds(starStore.getAll());
            adapter.setData(currentData);
        });

        // 篩選列邏輯：預設顯示全部
        chipAll.setChecked(true);
        chipsFilter.setVisibility(View.GONE);

        chipAll.setOnCheckedChangeListener((button, checked) -> {
            if (checked) {
                chipActive.setChecked(false);
                chipInactive.setChecked(false);
                doRankedSearch(etQuery.getText().toString().trim());
            }
        });

        chipActive.setOnCheckedChangeListener((button, checked) -> {
            if (checked) {
                chipAll.setChecked(false);
                chipInactive.setChecked(false);
                doRankedSearch(etQuery.getText().toString().trim());
            }
        });

        chipInactive.setOnCheckedChangeListener((button, checked) -> {
            if (checked) {
                chipAll.setChecked(false);
                chipActive.setChecked(false);
                doRankedSearch(etQuery.getText().toString().trim());
            }
        });

        loadLocalFavoritesThenLocalStars();

        etQuery.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void afterTextChanged(Editable s) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                boolean showFilter = s != null && !s.toString().trim().isEmpty();
                chipsFilter.setVisibility(showFilter ? View.VISIBLE : View.GONE);

                if (pendingSearch != null) handler.removeCallbacks(pendingSearch);
                final String raw = s.toString().trim();
                if (raw.isEmpty()) {
                    lastIssuedQuery = "";
                    loadLocalFavoritesThenLocalStars();
                    return;
                }
                pendingSearch = () -> {
                    if (raw.length() < MIN_LEN) {
                        adapter.setData(new ArrayList<>());
                        showLoading(false);
                        return;
                    }
                    doRankedSearch(raw);
                };
                handler.postDelayed(pendingSearch, DEBOUNCE_MS);
            }
        });
    }

    private void loadLocalFavoritesThenLocalStars() {
        showLoading(true);
        final Set<String> favIds  = favStore.getAll();
        final Set<String> starIds = starStore.getAll();

        adapter.setFavoriteIds(favIds);
        adapter.setStarDefaultIds(starIds);

        // 已有本機預設 → 直接使用
        if (!starIds.isEmpty()) {
            fetchDocsByTiers(favIds, starIds);
            return;
        }

        // 沒有本機預設 → 依 is_active + is_star + latest_team.abbreviation 自動選每隊 1 位明星
        // 沒有本機預設 → 依 is_active + is_star + latest_team.abbreviation 自動選每隊 2 位明星
        playersRef
                .whereEqualTo("is_star", true)
                .limit(4000) // 放寬上限，確保每隊能挑到 2 位
                .get()
                .addOnSuccessListener(snap -> {
                    // key = TEAM_ABBR, value = 已挑到的此隊明星ID列表（最多2名）
                    Map<String, List<String>> perTeamPick = new LinkedHashMap<>();

                    for (QueryDocumentSnapshot d : snap) {
                        Boolean active = d.getBoolean("is_active");
                        if (active == null || !active) continue;

                        String teamAbbr = getAbbrFromLatestTeam(d);
                        if (teamAbbr.isEmpty()) continue;

                        List<String> picked = perTeamPick.computeIfAbsent(teamAbbr, k -> new ArrayList<>(2));
                        if (picked.size() < 2) {
                            picked.add(d.getId());
                        }
                        // 若已滿 2 名，略過
                    }

                    // 合併成去重後的 seed 集合，保持隊別穩定順序
                    Set<String> seed = new LinkedHashSet<>();
                    for (List<String> ids : perTeamPick.values()) {
                        seed.addAll(ids);
                    }

                    seededStarIds.clear();
                    seededStarIds.addAll(seed);

                    starStore.replaceAll(seed);
                    adapter.setStarDefaultIds(seed);
                    fetchDocsByTiers(favIds, seed);
                })
                .addOnFailureListener(e -> fetchDocsByTiers(favIds, new HashSet<>()));
    }



    private static String getAbbrFromLatestTeam(DocumentSnapshot d) {
        Object obj = d.get("latest_team");
        if (obj instanceof Map) {
            Object ab = ((Map<?, ?>) obj).get("abbreviation");
            if (ab != null) {
                String s = String.valueOf(ab).trim();
                if (!s.isEmpty()) return s.toUpperCase(Locale.US);
            }
        }
        return "";
    }

    private void fetchDocsByTiers(Set<String> favIds, Set<String> starIds) {
        batchedFetchByIds(new ArrayList<>(favIds), favList -> {
            // 預設明星扣掉已收藏的
            Set<String> starMinusFav = new HashSet<>(starIds);
            starMinusFav.removeAll(favIds);

            batchedFetchByIds(new ArrayList<>(starMinusFav), starList -> {
                showLoading(false);

                // 收藏：不再過濾現役 / 退役，全部保留
                List<Player> favoritePlayers = new ArrayList<>(favList);

                // 預設明星：仍只保留現役球員
                List<Player> starActive = new ArrayList<>();
                for (Player p : starList) {
                    if (isActive(p)) {
                        starActive.add(p);
                    }
                }

                // 合併：先收藏，再預設明星
                List<Player> merged = new ArrayList<>();
                merged.addAll(favoritePlayers);
                merged.addAll(starActive);

                final Set<String> starSet = starStore.getAll();

                // 排序：先依 tier (收藏→預設明星→其他)，再依隊縮寫 / 姓名
                merged.sort((a, b) -> {
                    int ra = tierRank(a.getId(), favIds, starSet);
                    int rb = tierRank(b.getId(), favIds, starSet);
                    if (ra != rb) return Integer.compare(ra, rb);

                    String ta = safe(a.getTeam_abbr()), tb = safe(b.getTeam_abbr());
                    int c = ta.compareToIgnoreCase(tb);
                    if (c != 0) return c;

                    return safe(a.getFull_name()).compareToIgnoreCase(safe(b.getFull_name()));
                });

                currentData = merged;
                adapter.setFavoriteIds(favIds);
                adapter.setStarDefaultIds(starSet);
                adapter.setData(merged);
            });
        });
    }

    private void doRankedSearch(String qRaw) {
        showLoading(true);
        final String q = qRaw.toLowerCase(Locale.ROOT);
        lastIssuedQuery = q;

        String[] parts = q.split("\\s+");
        Set<String> tokens = new HashSet<>();
        for (String p : parts) {
            String t = p.trim();
            if (t.length() >= MIN_LEN) tokens.add(t);
        }
        if (tokens.isEmpty()) {
            showLoading(false);
            adapter.setData(new ArrayList<>());
            return;
        }

        List<Task<?>> tasks = new ArrayList<>();
        for (String t : tokens) {
            tasks.add(playersRef.whereArrayContains("keywords", t).limit(50).get());
        }

        Tasks.whenAllSuccess(tasks).addOnCompleteListener(all -> {
            if (!q.equals(lastIssuedQuery)) return;
            showLoading(false);

            if (!all.isSuccessful()) {
                Toast.makeText(this, "查詢失敗", Toast.LENGTH_SHORT).show();
                return;
            }

            Map<String, Player> map = new LinkedHashMap<>();
            for (Object o : all.getResult()) {
                QuerySnapshot snap = (QuerySnapshot) o;
                for (QueryDocumentSnapshot doc : snap) {
                    Player p = doc.toObject(Player.class);
                    p.setId(doc.getId());
                    map.put(doc.getId(), p);
                }
            }

            List<Player> list = new ArrayList<>(map.values());
            // 根據 Chip 過濾
            if (chipActive.isChecked() && !chipInactive.isChecked()) {
                list.removeIf(p -> !isActive(p));
            } else if (chipInactive.isChecked() && !chipActive.isChecked()) {
                list.removeIf(player_search::isActive); // static 方法用 類別名::方法
            }// chipAll -> 不過濾

            final Set<String> favIds = favStore.getAll();
            final Set<String> starIds = starStore.getAll();
            adapter.setFavoriteIds(favIds);
            adapter.setStarDefaultIds(starIds);

            list.sort((a, b) -> {
                int ra = tierRank(a.getId(), favIds, starIds);
                int rb = tierRank(b.getId(), favIds, starIds);
                if (ra != rb) return Integer.compare(ra, rb);
                return safe(a.getFull_name()).compareToIgnoreCase(safe(b.getFull_name()));
            });

            currentData = list;
            adapter.setData(list);
        });
    }

    private void batchedFetchByIds(List<String> ids, java.util.function.Consumer<List<Player>> done) {
        if (ids == null || ids.isEmpty()) { done.accept(new ArrayList<>()); return; }
        List<Task<QuerySnapshot>> tasks = new ArrayList<>();
        for (int i = 0; i < ids.size(); i += 10) {
            List<String> sub = ids.subList(i, Math.min(i + 10, ids.size()));
            tasks.add(playersRef.whereIn(FieldPath.documentId(), sub).get());
        }
        Tasks.whenAllSuccess(tasks).addOnSuccessListener(results -> {
            List<Player> out = new ArrayList<>();
            for (Object o : results) {
                QuerySnapshot s = (QuerySnapshot) o;
                for (QueryDocumentSnapshot d : s) {
                    Player p = d.toObject(Player.class);
                    if (p != null) { p.setId(d.getId()); out.add(p); }
                }
            }
            done.accept(out);
        }).addOnFailureListener(e -> done.accept(new ArrayList<>()));
    }

    private static boolean isActive(Player p) {
        Boolean a = (p.getIs_active() != null) ? p.getIs_active() : p.getActive();
        return a != null && a;
    }

    private static int tierRank(String id, Set<String> favIds, Set<String> starIds) {
        if (id != null && favIds.contains(id)) return 0;
        if (id != null && starIds.contains(id)) return 1;
        return 2;
    }

    private static String safe(String s) { return s == null ? "" : s; }
    private void showLoading(boolean show) { progress.setVisibility(show ? View.VISIBLE : View.GONE); }
}