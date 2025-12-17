package com.example.myapplication.playerSearch;

import android.content.Intent;
import android.text.TextUtils;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.example.myapplication.R;
import com.example.myapplication.teamSearch.ImageLoader;
import com.example.myapplication.teamSearch.TeamDetailActivity;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldPath;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** PlayerDetailActivity */
public class PlayerDetailActivity extends AppCompatActivity {

    private ImageView ivHead, ivCareerDown, ivCareerUp;
    private ImageView ivFavorite, ivAddFavorite;
    private TextView tvTitle, tvFullName, tagActive, tagStar, tvLatestTeam, tvCareerEmpty;
    private View careerHeader, careerContent;
    private LinearLayout llCareerList;
    private LinearLayout llRelatedList; // 相關球員容器

    private String docId;
    private String fullName;
    private String firstName;
    private String lastName;
    private Boolean isActiveFromIntent;
    private String photoUrlFromIntent;

    private FavoriteStore favStore;
    private LatestTeam latestTeamFromIntentOrBound = null;

    @Override protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_player_detail);

        bindViews();

        Intent in = getIntent();
        docId = nz(in.getStringExtra("doc_id"));
        fullName = nz(in.getStringExtra("full_name"));
        firstName = nz(in.getStringExtra("first_name"));
        lastName = nz(in.getStringExtra("last_name"));
        isActiveFromIntent = in.getBooleanExtra("is_active", false);
        photoUrlFromIntent = nz(in.getStringExtra("photo_url"));

        tvTitle.setText("球員資料");
        tvFullName.setText(firstNonEmpty(fullName, joinName(firstName, lastName)));

        if (!TextUtils.isEmpty(photoUrlFromIntent)) {
            ImageLoader.loadUrl(ivHead, photoUrlFromIntent, R.drawable.ic_person_placeholder);
        } else {
            ivHead.setImageResource(R.drawable.ic_person_placeholder);
        }

        tagActive.setText(Boolean.TRUE.equals(isActiveFromIntent) ? "現役" : "退役");
        tagStar.setVisibility(View.GONE);
        tvLatestTeam.setText("");

        favStore = new FavoriteStore(this);
        applyFavUi(favStore.contains(docId));

        ivFavorite.setOnClickListener(v -> {
            if (TextUtils.isEmpty(docId)) return;
            favStore.add(docId);
            applyFavUi(true);
        });
        ivAddFavorite.setOnClickListener(v -> {
            if (TextUtils.isEmpty(docId)) return;
            favStore.remove(docId);
            applyFavUi(false);
        });

        setupCareerCollapsible();

        FirebaseApp.initializeApp(this);
        var docRef = FirebaseFirestore.getInstance()
                .collection("nba_players")
                .document(docId);

// 先用 SERVER（最新）
// 失敗 → fallback CACHE（至少能顯示）
        docRef.get(Source.SERVER)
                .addOnSuccessListener(d -> {
                    bindDoc(d);
                    buildRelatedPlayers(d);
                })
                .addOnFailureListener(err -> {
                    // fallback 用 Cache
                    docRef.get(Source.CACHE)
                            .addOnSuccessListener(d -> {
                                bindDoc(d);
                                buildRelatedPlayers(d);
                            })
                            .addOnFailureListener(e2 -> {
                                // 最後才顯示退役/基本資訊，不閃退
                                bindDoc(null);
                            });
                });
    }

    private void bindDoc(DocumentSnapshot d) {
        if (d == null || !d.exists()) return;

        String name = firstNonEmpty(
                d.getString("full_name"),
                d.getString("name"),
                joinName(d.getString("first_name"), d.getString("last_name")),
                tvFullName.getText().toString()
        );
        tvFullName.setText(name);

        Boolean isActive = d.getBoolean("is_active");
        if (isActive == null) isActive = isActiveFromIntent;
        tagActive.setText(Boolean.TRUE.equals(isActive) ? "現役" : "退役");

        Boolean isStar = d.getBoolean("is_star");
        tagStar.setVisibility(Boolean.TRUE.equals(isStar) ? View.VISIBLE : View.GONE);

        String photo = firstNonEmpty(
                d.getString("photo_url"),
                d.getString("headshot_url"),
                photoUrlFromIntent
        );
        if (!TextUtils.isEmpty(photo)) {
            ImageLoader.loadUrl(ivHead, photo, R.drawable.ic_person_placeholder);
        } else {
            ivHead.setImageResource(R.drawable.ic_person_placeholder);
        }

        LatestTeam lt = parseLatestTeam(d.get("latest_team"));
        latestTeamFromIntentOrBound = lt;
        if (lt != null) {
            String label = !TextUtils.isEmpty(lt.name) ? lt.name
                    : (!TextUtils.isEmpty(lt.abbr) ? lt.abbr : "");
            tvLatestTeam.setText(label);
        } else {
            tvLatestTeam.setText("");
        }

        List<Map<String, Object>> career = castListMap(d.get("career_teams"));
        setCareer(career, Boolean.TRUE.equals(isActive));
    }

    /** 經歷渲染：現役則最後一筆 to → 現在 */
    private void setCareer(List<Map<String, Object>> career, boolean isActive) {
        llCareerList.removeAllViews();
        if (career == null || career.isEmpty()) {
            tvCareerEmpty.setVisibility(View.VISIBLE);
            return;
        }
        tvCareerEmpty.setVisibility(View.GONE);

        for (int i = 0; i < career.size(); i++) {
            Map<String, Object> row = career.get(i);
            boolean isLast = (i == career.size() - 1);
            addCareerRow(row, isActive && isLast);
        }
    }

    private void addCareerRow(Map<String, Object> row, boolean markAsCurrent) {
        LayoutInflater inflater = LayoutInflater.from(this);

        // 收合版
        View collapsed = inflater.inflate(R.layout.item_player_career_row, llCareerList, false);

        ImageView ivLogo   = collapsed.findViewById(R.id.ivTeamLogo);
        TextView tvZh      = collapsed.findViewById(R.id.tvTeamZh);
        TextView tvEn      = collapsed.findViewById(R.id.tvTeamEn);
        TextView tvSpan    = collapsed.findViewById(R.id.tvSpan);
        TextView tvView    = collapsed.findViewById(R.id.tvViewTeam);
        TextView tvViewStats = collapsed.findViewById(R.id.tvViewStats);
        View root          = collapsed.findViewById(R.id.root);

        String abbr = nz(row.get("abbreviation")).toUpperCase(Locale.US);
        String en   = nz(row.get("name"));
        String zh   = zhFromAbbr(abbr, en);

        String from = cleanYear(row.get("from"));
        String to   = cleanYear(row.get("to"));
        if (markAsCurrent) to = "現在";

        String span;
        if (!from.isEmpty() && !to.isEmpty()) span = from + " - " + to;
        else if (!from.isEmpty()) span = from;
        else span = "";

        tvZh.setText(zh.isEmpty() ? en : zh);
        tvEn.setText(en);
        tvSpan.setText(span);

        loadTeamLogoFromAssets(abbr, ivLogo);

        // 展開版
        View expanded = inflater.inflate(R.layout.item_player_career_expanded, llCareerList, false);

        ImageView ivLogo2   = expanded.findViewById(R.id.ivTeamLogo);
        TextView tvZh2      = expanded.findViewById(R.id.tvTeamZh);
        TextView tvEn2      = expanded.findViewById(R.id.tvTeamEn);
        TextView tvSpan2    = expanded.findViewById(R.id.tvSpan);
        TextView tvViewTeam2 = expanded.findViewById(R.id.tvViewTeam);
        TextView tvCollapse = expanded.findViewById(R.id.tvCollapse);
        RecyclerView rvYearStats = expanded.findViewById(R.id.rvYearStats);

        tvZh2.setText(zh.isEmpty() ? en : zh);
        tvEn2.setText(en);
        tvSpan2.setText(span);
        loadTeamLogoFromAssets(abbr, ivLogo2);

        // 塞入逐年數據
        List<Map<String, Object>> yearly = castListMap(row.get("career_stats_yearly"));
        YearStatsAdapter ysAdapter = new YearStatsAdapter();
        ysAdapter.setData(yearly);
        rvYearStats.setLayoutManager(new LinearLayoutManager(this));
        rvYearStats.setAdapter(ysAdapter);

        // 查看球隊：收合版 + 展開版 都要可以進 TeamDetail
        View.OnClickListener goTeam = v -> {
            Intent i = new Intent(this, TeamDetailActivity.class);
            i.putExtra("abbreviation", abbr);
            i.putExtra("full_name", en);
            startActivity(i);
        };
        tvView.setOnClickListener(goTeam);
        root.setOnClickListener(goTeam);        // 維持你以前「點整張卡片」也能跳
        tvViewTeam2.setOnClickListener(goTeam);

        // 展開/收起
        collapsed.setVisibility(View.VISIBLE);
        expanded.setVisibility(View.GONE);

        View.OnClickListener expand = v -> {
            collapsed.setVisibility(View.GONE);
            expanded.setVisibility(View.VISIBLE);
        };
        View.OnClickListener collapse = v -> {
            expanded.setVisibility(View.GONE);
            collapsed.setVisibility(View.VISIBLE);
        };

        if (tvViewStats != null) {
            tvViewStats.setOnClickListener(expand);   // 點「查看生涯數據」→ 展開
        }
        if (tvCollapse != null) {
            tvCollapse.setOnClickListener(collapse);  // 點「收起」→ 收合
        }

        // 加進畫面：先收合版，再展開版（預設展開版 GONE，不佔空間）
        llCareerList.addView(collapsed);
        llCareerList.addView(expanded);
    }

    /** -------- 相關球員：三層 10+10+10，總 30，去重排除本人 -------- */
    private void buildRelatedPlayers(DocumentSnapshot self) {
        if (self == null || !self.exists()) { if (llRelatedList != null) llRelatedList.removeAllViews(); return; }

        final String selfId   = self.getId();
        final Boolean selfActive = boolOf(self.get("is_active"));
        final Boolean selfStar   = boolOf(self.get("is_star"));
        final String selfLatest  = upper(nz(mapStr(self.get("latest_team"), "abbreviation")));
        final List<String> selfCareerAbbrs = extractCareerAbbrs(self);

        FirebaseFirestore db = FirebaseFirestore.getInstance();

        Task<QuerySnapshot> t1 = db.collection("nba_players")
                .whereEqualTo("is_active", selfActive == null ? false : selfActive)
                .whereEqualTo("is_star",   selfStar   == null ? false : selfStar)
                .limit(60).get();

        Task<QuerySnapshot> t2a = db.collection("nba_players")
                .whereEqualTo("is_active", selfActive == null ? false : selfActive)
                .whereEqualTo("latest_team.abbreviation", selfLatest)
                .limit(80).get();

        Task<QuerySnapshot> t2b = db.collection("nba_players")
                .whereEqualTo("is_star", selfStar == null ? false : selfStar)
                .limit(80).get();

        Task<QuerySnapshot> t3seed;
        if (!selfCareerAbbrs.isEmpty()) {
            // 若你已建立 career_team_abbrs 陣列欄位，優先用 containsAny 提速
            List<String> seed = selfCareerAbbrs.size() > 10 ? selfCareerAbbrs.subList(0,10) : selfCareerAbbrs;
            t3seed = db.collection("nba_players")
                    .whereArrayContainsAny("career_team_abbrs", seed)
                    .limit(200).get();
        } else {
            t3seed = db.collection("nba_players")
                    .whereEqualTo("is_active", selfActive == null ? false : selfActive)
                    .limit(200).get();
        }

        Tasks.whenAllSuccess(t1, t2a, t2b, t3seed).addOnSuccessListener(results -> {
            QuerySnapshot r1  = (QuerySnapshot) results.get(0);
            QuerySnapshot r2a = (QuerySnapshot) results.get(1);
            QuerySnapshot r2b = (QuerySnapshot) results.get(2);
            QuerySnapshot r3s = (QuerySnapshot) results.get(3);

            Map<String, RelRow> pool = new LinkedHashMap<>();

            // Tier1 → 10
            pickInto(pool, r1.getDocuments(), selfId, 10, null);

            // Tier2a + 2b 合計補到 20
            int remain2 = Math.max(0, 20 - pool.size());
            if (remain2 > 0) {
                int took2a = pickInto(pool, r2a.getDocuments(), selfId, remain2, null);
                int left2b = Math.max(0, remain2 - took2a);
                if (left2b > 0) pickInto(pool, r2b.getDocuments(), selfId, left2b, null);
            }

            // Tier3 career 重疊補到 30
            int remain3 = Math.max(0, 30 - pool.size());
            if (remain3 > 0) {
                List<DocumentSnapshot> filtered = new ArrayList<>();
                for (DocumentSnapshot ds : r3s.getDocuments()) {
                    if (ds == null || !ds.exists()) continue;
                    if (ds.getId().equals(selfId)) continue;
                    if (pool.containsKey(ds.getId())) continue;
                    if (selfCareerAbbrs.isEmpty() || overlapWithSelfCareer(selfCareerAbbrs, ds)) {
                        filtered.add(ds);
                    }
                    if (filtered.size() >= 150) break;
                }
                pickInto(pool, filtered, selfId, remain3, null);
            }

            // render
            if (llRelatedList != null) {
                llRelatedList.removeAllViews();
                int shown = 0;
                for (RelRow row : pool.values()) {
                    addRelatedPlayerRow(row);
                    shown++;
                    if (shown >= 30) break;
                }
            }
        }).addOnFailureListener(e -> {
            if (llRelatedList != null) llRelatedList.removeAllViews();
        });
    }

    private int pickInto(Map<String, RelRow> pool,
                         List<DocumentSnapshot> docs,
                         String selfId,
                         int takeLimit,
                         java.util.function.Function<DocumentSnapshot, Boolean> extraFilter) {
        int took = 0;
        if (docs == null) return 0;
        for (DocumentSnapshot d : docs) {
            if (took >= takeLimit) break;
            if (d == null || !d.exists()) continue;
            if (d.getId().equals(selfId)) continue;
            if (pool.containsKey(d.getId())) continue;
            if (extraFilter != null) {
                try { if (!Boolean.TRUE.equals(extraFilter.apply(d))) continue; } catch (Exception ignore) {}
            }
            RelRow r = toRelRow(d);
            pool.put(d.getId(), r);
            took++;
        }
        return took;
    }

    private RelRow toRelRow(DocumentSnapshot d) {
        RelRow r = new RelRow();
        r.id = d.getId();
        r.fullName = firstNonEmpty(
                d.getString("full_name"),
                d.getString("name"),
                joinName(d.getString("first_name"), d.getString("last_name"))
        );
        String pos = firstNonEmpty(d.getString("position"), d.getString("pos"));
        String jersey = firstNonEmpty(d.getString("jersey_number"), d.getString("jersey"), d.getString("number"));
        r.sub = buildSub(pos, jersey);
        r.photoUrl = firstNonEmpty(d.getString("photo_url"), d.getString("headshot_url"), d.getString("image_url"));
        return r;
    }

    private List<String> extractCareerAbbrs(DocumentSnapshot d) {
        List<String> out = new ArrayList<>();
        Object ct = d.get("career_teams");
        if (ct instanceof List) {
            for (Object o : (List<?>) ct) {
                if (o instanceof Map) {
                    String ab = upper(nz(((Map<?, ?>) o).get("abbreviation")));
                    if (!ab.isEmpty()) out.add(ab);
                }
            }
        }
        return out;
    }

    private boolean overlapWithSelfCareer(List<String> self, DocumentSnapshot other) {
        if (self == null || self.isEmpty()) return false;
        Object ct = other.get("career_teams");
        if (!(ct instanceof List)) return false;
        for (Object o : (List<?>) ct) {
            if (o instanceof Map) {
                String ab = upper(nz(((Map<?, ?>) o).get("abbreviation")));
                if (!ab.isEmpty() && self.contains(ab)) return true;
            }
        }
        return false;
    }

    /** 渲染 Related 列（使用 item_related_player_row.xml） */
    private void addRelatedPlayerRow(RelRow p) {
        View item = LayoutInflater.from(this).inflate(R.layout.item_related_player_row, llRelatedList, false);
        ImageView iv = item.findViewById(R.id.ivHead);
        TextView tvName = item.findViewById(R.id.tvName);
        TextView tvSub  = item.findViewById(R.id.tvSub);
        TextView tvView = item.findViewById(R.id.tvViewPlayer);

        tvName.setText(p.fullName == null ? "-" : p.fullName);
        tvSub.setText(p.sub == null ? "" : p.sub);

        if (!TextUtils.isEmpty(p.photoUrl)) {
            ImageLoader.loadUrl(iv, p.photoUrl, R.drawable.ic_person_placeholder);
        } else {
            iv.setImageResource(R.drawable.ic_person_placeholder);
        }

        View.OnClickListener open = v -> {
            Intent i = new Intent(this, PlayerDetailActivity.class);
            i.putExtra("doc_id", p.id);
            i.putExtra("full_name", p.fullName);
            i.putExtra("photo_url", p.photoUrl);
            startActivity(i);
        };
        item.setOnClickListener(open);
        tvView.setOnClickListener(open);

        llRelatedList.addView(item);
    }

    // ------- 收藏、展合、工具 -------

    private void setupCareerCollapsible() {
        collapseCareer(false);
        if (careerHeader != null) careerHeader.setOnClickListener(v -> toggleCareer());
        if (ivCareerDown != null) ivCareerDown.setOnClickListener(v -> expandCareer(true));
        if (ivCareerUp != null)   ivCareerUp.setOnClickListener(v -> collapseCareer(true));
    }

    private void toggleCareer() {
        boolean shown = careerContent.getVisibility() == View.VISIBLE;
        if (shown) collapseCareer(true); else expandCareer(true);
    }

    private void expandCareer(boolean animate) {
        careerContent.setVisibility(View.VISIBLE);
        ivCareerDown.setVisibility(View.GONE);
        ivCareerUp.setVisibility(View.VISIBLE);
    }

    private void collapseCareer(boolean animate) {
        careerContent.setVisibility(View.GONE);
        ivCareerDown.setVisibility(View.VISIBLE);
        ivCareerUp.setVisibility(View.GONE);
    }

    private void applyFavUi(boolean fav) {
        if (ivFavorite != null)   ivFavorite.setVisibility(fav ? View.GONE : View.VISIBLE);
        if (ivAddFavorite != null) ivAddFavorite.setVisibility(fav ? View.VISIBLE : View.GONE);
    }

    private void bindViews() {
        tvTitle = findViewById(R.id.tvTitle);
        ivHead = findViewById(R.id.ivHead);
        tvFullName = findViewById(R.id.tvFullName);
        tagActive = findViewById(R.id.tagActive);
        tagStar = findViewById(R.id.tagStar);
        tvLatestTeam = findViewById(R.id.tvLatestTeam);

        ivFavorite = findViewById(R.id.ivFavorite);
        ivAddFavorite = findViewById(R.id.ivAddFavorite);

        careerHeader = findViewById(R.id.careerHeader);
        careerContent = findViewById(R.id.careerContent);
        ivCareerDown = findViewById(R.id.ivCareerArrow_down);
        ivCareerUp = findViewById(R.id.ivCareerArrow_up);
        llCareerList = findViewById(R.id.llCareerList);
        tvCareerEmpty = findViewById(R.id.tvCareerEmpty);

        llRelatedList = findViewById(R.id.llRelatedList); // 你的 related 區塊容器
    }

    // ---- 小工具 ----
    private static String firstNonEmpty(String... s) {
        for (String v : s) if (v != null && !v.trim().isEmpty()) return v.trim();
        return "";
    }
    private static String joinName(String first, String last) {
        String f = nz(first).trim(), l = nz(last).trim();
        if (f.isEmpty() && l.isEmpty()) return "";
        return (f + " " + l).trim();
    }
    private static String nz(Object o) { return o == null ? "" : String.valueOf(o); }
    private static String upper(String s){ return s==null? "": s.toUpperCase(Locale.US); }
    private static Boolean boolOf(Object o){
        if (o instanceof Boolean) return (Boolean) o;
        if (o == null) return null;
        String s = String.valueOf(o).trim().toLowerCase(Locale.US);
        if ("true".equals(s)) return true;
        if ("false".equals(s)) return false;
        return null;
    }
    private static String buildSub(String pos, String jersey) {
        String p = (pos==null? "":pos).trim();
        String j = (jersey==null? "":jersey).trim();
        if (!p.isEmpty() && !j.isEmpty()) return p + " • #" + j;
        if (!p.isEmpty()) return p;
        if (!j.isEmpty()) return "#" + j;
        return "";
    }
    private static String mapStr(Object obj, String key) {
        if (!(obj instanceof Map)) return "";
        Object v = ((Map<?, ?>) obj).get(key);
        return v == null ? "" : String.valueOf(v);
    }

    private void loadTeamLogoFromAssets(String abbr, ImageView target) {
        String key = (abbr == null) ? "" : abbr.trim().toLowerCase(Locale.US);
        if (key.isEmpty()) { target.setImageResource(R.drawable.ic_team); return; }
        try (java.io.InputStream is = getAssets().open("nba_logos/" + key + ".png")) {
            android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeStream(is);
            if (bmp != null) { target.setImageBitmap(bmp); return; }
        } catch (Exception ignore) {}
        target.setImageResource(R.drawable.ic_team);
    }

    private static String zhFromAbbr(String abbr, String fallbackEn) {
        if (abbr == null) return fallbackEn == null ? "" : fallbackEn;
        String key = abbr.trim().toUpperCase(Locale.US);
        String zh = ZH_TEAM.get(key);
        return (zh == null || zh.isEmpty()) ? (fallbackEn == null ? "" : fallbackEn) : zh;
    }

    private static final java.util.Map<String, String> ZH_TEAM = new java.util.HashMap<String, String>() {{
        put("BOS","塞爾提克"); put("BKN","籃網"); put("NYK","尼克"); put("PHI","76人"); put("TOR","暴龍");
        put("CHI","公牛"); put("CLE","騎士"); put("DET","活塞"); put("IND","溜馬"); put("MIL","公鹿");
        put("ATL","老鷹"); put("CHA","黃蜂"); put("MIA","熱火"); put("ORL","魔術"); put("WAS","巫師");
        put("DEN","金塊"); put("MIN","灰狼"); put("OKC","雷霆"); put("POR","拓荒者"); put("UTA","爵士");
        put("GSW","勇士"); put("LAC","快艇"); put("LAL","湖人"); put("PHX","太陽"); put("SAC","國王");
        put("DAL","獨行俠"); put("HOU","火箭"); put("MEM","灰熊"); put("NOP","鵜鶘"); put("SAS","馬刺");
    }};

    private LatestTeam parseLatestTeam(Object obj) {
        if (!(obj instanceof Map)) return null;
        Map<?, ?> m = (Map<?, ?>) obj;
        LatestTeam lt = new LatestTeam();
        lt.teamId = nz(m.get("team_id"));
        lt.abbr = nz(m.get("abbreviation")).toUpperCase(Locale.US);
        lt.name = nz(m.get("name"));
        return lt;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> castListMap(Object obj) {
        List<Map<String, Object>> out = new ArrayList<>();

        if (!(obj instanceof List)) return out;

        for (Object item : (List<?>) obj) {
            if (item instanceof Map) {
                out.add((Map<String, Object>) item);
            }
            // 若不是 Map（null、String、Number 等）→ 忽略避免崩潰
        }

        return out;
    }

    private static String cleanYear(Object o) {
        if (o == null) return "";
        String s = String.valueOf(o).trim();

        // 處理 1984.0 → 1984
        if (s.matches("\\d+\\.0")) {
            return s.replace(".0", "");
        }

        // 若是浮點數 1984.5 → 1984（保險）
        if (s.matches("\\d+\\.\\d+")) {
            return s.substring(0, s.indexOf('.'));
        }

        // 其他直接回傳
        return s;
    }

    private static class LatestTeam { String teamId; String abbr; String name; }
    private static class RelRow { String id; String fullName; String sub; String photoUrl; }
}