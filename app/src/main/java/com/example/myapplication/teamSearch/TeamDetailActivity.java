// app/src/main/java/com/example/myapplication/teamSearch/TeamDetailActivity.java
package com.example.myapplication.teamSearch;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.example.myapplication.R;
import com.example.myapplication.game_schedule;
import com.example.myapplication.playerSearch.PlayerDetailActivity;
import com.example.myapplication.common.TeamLogoRepo;
import com.google.firebase.FirebaseApp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class TeamDetailActivity extends AppCompatActivity {

    public static final String ACTION_TEAM_FAV_CHANGED = "com.example.myapplication.TEAM_FAV_CHANGED";
    public static final String EXTRA_FAV_KEY = "key";
    public static final String EXTRA_FAV_STATE = "isFav";

    private TextView tvTitle, tvZhName, tvEnName, chipAbbr, tvCity, tvFounded;
    private ImageView ivLogo, ivFavorite, ivAddFavorite;

    private TextView tvWins, tvLosses, tvWinPct;

    private LinearLayout llUpcomingList, llRecentList, llRosterList, llStarList;
    private TextView tvUpcomingEmpty, tvRecentEmpty, tvRosterEmpty, tvStarEmpty;

    private View rosterHeader, rosterContent;
    private ImageView ivRosterArrowDown, ivRosterArrowUp;

    private View starHeader, starContent;
    private ImageView ivStarArrowDown, ivStarArrowUp;

    private String docId, teamId, enName, abbr, city, logoUrl;
    private long founded;

    private String favKey;
    private boolean isFavNow;

    private final SimpleDateFormat DAY_FMT  = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
    private final SimpleDateFormat SHOW_FMT = new SimpleDateFormat("MM/dd HH:mm", Locale.TAIWAN);

    private static final Map<String, String> ZH_MAP = createZhMap();

    @Override protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_team_detail);

        bindViews();
        readExtras();
        renderHeader();
        initFavoriteButtons();
        initRosterCollapsible();

        setUpcoming(new ArrayList<>());
        setRecent(new ArrayList<>());
        setRoster(new ArrayList<>());

        setStars(new ArrayList<>());
        initStarCollapsible();
        setStars(new ArrayList<>());

        fetchGamesAndFill();
        fetchRosterAndFill();
        fetchStarByAbbr(FirebaseFirestore.getInstance());
        ensureHeaderFromFirestoreIfMissing();

        // 只有「一開始就有 teamId」時，這裡先載入一次戰績
        if (!TextUtils.isEmpty(teamId)) {
            loadSeasonInfo();
        }

        Log.d("TEAMDETAIL_INIT",
                "received: team_id=" + getIntent().getStringExtra("team_id") +
                        ", abbr=" + getIntent().getStringExtra("abbreviation") +
                        ", full=" + getIntent().getStringExtra("full_name") +
                        ", city=" + getIntent().getStringExtra("city"));

        Log.d("TEAMDETAIL_CHECK", "teamId=" + teamId + ", abbr=" + abbr);
    }

    // ---------------- Firestore: games ----------------
    private void fetchGamesAndFill() {
        FirebaseApp.initializeApp(this);
        FirebaseFirestore db = FirebaseFirestore.getInstance();

        db.collection("nba_games")
                .whereEqualTo("home_team.abbreviation", abbr)
                .limit(80)
                .get()
                .addOnSuccessListener(snapHome ->
                        db.collection("nba_games")
                                .whereEqualTo("visitor_team.abbreviation", abbr)
                                .limit(80)
                                .get()
                                .addOnSuccessListener(snapAway -> {
                                    List<DocumentSnapshot> all = new ArrayList<>();
                                    all.addAll(snapHome.getDocuments());
                                    all.addAll(snapAway.getDocuments());

                                    long now = System.currentTimeMillis();
                                    List<GameRow> upcoming = new ArrayList<>();
                                    List<GameRow> recent   = new ArrayList<>();

                                    for (DocumentSnapshot d : all) {
                                        String iso = nz(d.getString("date_utc"));
                                        if (iso.isEmpty()) continue;
                                        long ms;
                                        try { ms = Instant.parse(iso).toEpochMilli(); }
                                        catch (Exception e) { continue; }

                                        String ha = mapStr(d.get("home_team"), "abbreviation");
                                        String va = mapStr(d.get("visitor_team"), "abbreviation");
                                        String status = nz(d.getString("status"));

                                        boolean isFinal = "Final".equalsIgnoreCase(status);
                                        Integer vs = readScore(d, "visitor");
                                        Integer hs = readScore(d, "home");
                                        boolean isHome = abbr.equalsIgnoreCase(ha);

                                        GameRow row = new GameRow(ms, va, ha, isFinal, vs, hs, isHome);

                                        if (!isFinal && ms > now) upcoming.add(row);
                                        else recent.add(row);
                                    }

                                    upcoming.sort((a, b) -> Long.compare(a.dateUtcMillis, b.dateUtcMillis));
                                    recent.sort((a, b) -> Long.compare(b.dateUtcMillis, a.dateUtcMillis));

                                    setUpcoming(upcoming);
                                    setRecent(recent);
                                })
                );
    }

    // ---------------- Firestore: roster ----------------
    private void fetchRosterAndFill() {
        FirebaseApp.initializeApp(this);
        FirebaseFirestore db = FirebaseFirestore.getInstance();

        if (!TextUtils.isEmpty(teamId)) {
            db.collection("nba_players")
                    .whereEqualTo("is_active", true)
                    .whereEqualTo("current_team.team_id", teamId)
                    .limit(80)
                    .get()
                    .addOnSuccessListener(snap -> {
                        List<PlayerRow> rows = buildPlayerRowsFromNbaPlayers(snap.getDocuments());
                        if (!rows.isEmpty()) { setRoster(rows); return; }
                        fetchRosterByAbbr(db);
                    })
                    .addOnFailureListener(e -> fetchRosterByAbbr(db));
        } else {
            fetchRosterByAbbr(db);
        }
    }

    private void fetchRosterByAbbr(FirebaseFirestore db) {
        String ab = nz(abbr).toUpperCase(Locale.US);
        db.collection("nba_players")
                .whereEqualTo("is_active", true)
                .whereEqualTo("latest_team.abbreviation", ab)
                .limit(80)
                .get()
                .addOnSuccessListener(snap -> setRoster(buildPlayerRowsFromNbaPlayers(snap.getDocuments())))
                .addOnFailureListener(e -> setRoster(new ArrayList<>()));
    }

    private void fetchStarByAbbr(FirebaseFirestore db) {
        String ab = nz(abbr).toUpperCase(Locale.US);
        db.collection("nba_players")
                .whereEqualTo("is_star", true)
                .whereEqualTo("latest_team.abbreviation", ab)
                .limit(80)
                .get()
                .addOnSuccessListener(snap -> setStars(buildStarRowsFromNbaPlayers(snap.getDocuments())))
                .addOnFailureListener(e -> setStars(new ArrayList<>()));
    }

    private List<PlayerRow> buildPlayerRowsFromNbaPlayers(List<DocumentSnapshot> docs) {
        List<PlayerRow> out = new ArrayList<>();
        for (DocumentSnapshot d : docs) {
            String pid   = d.getId();
            String name  = firstNonEmpty(
                    d.getString("full_name"),
                    d.getString("name"),
                    joinName(d.getString("first_name"), d.getString("last_name"))
            );
            if (name.isEmpty()) continue;

            String pos    = firstNonEmpty(d.getString("position"), d.getString("pos"));
            String jersey = firstNonEmpty(d.getString("jersey_number"), d.getString("jersey"), d.getString("number"));
            String photo  = firstNonEmpty(d.getString("photo_url"), d.getString("headshot_url"), d.getString("image_url"));

            String sub = buildSub(pos, jersey);
            out.add(new PlayerRow(pid, name, sub, photo));
        }
        return out;
    }

    private List<StarRow> buildStarRowsFromNbaPlayers(List<DocumentSnapshot> docs) {
        List<StarRow> out = new ArrayList<>();
        for (DocumentSnapshot d : docs) {
            String pid   = d.getId();
            String name  = firstNonEmpty(
                    d.getString("full_name"),
                    d.getString("name"),
                    joinName(d.getString("first_name"), d.getString("last_name"))
            );
            if (name.isEmpty()) continue;

            String pos    = firstNonEmpty(d.getString("position"), d.getString("pos"));
            String jersey = firstNonEmpty(d.getString("jersey_number"), d.getString("jersey"), d.getString("number"));
            String photo  = firstNonEmpty(d.getString("photo_url"), d.getString("headshot_url"), d.getString("image_url"));

            String sub = buildSub(pos, jersey);
            out.add(new StarRow(pid, name, sub, photo));
        }
        return out;
    }

    private static String buildSub(String pos, String jersey) {
        String p = nz(pos).trim();
        String j = nz(jersey).trim();
        if (!p.isEmpty() && !j.isEmpty()) return p + " • #" + j;
        if (!p.isEmpty()) return p;
        if (!j.isEmpty()) return "#" + j;
        return "";
    }

    private static String firstNonEmpty(String... s) {
        for (String v : s) if (v != null && !v.trim().isEmpty()) return v.trim();
        return "";
    }

    private static String joinName(String first, String last) {
        String f = nz(first).trim(), l = nz(last).trim();
        if (f.isEmpty() && l.isEmpty()) return "";
        return (f + " " + l).trim();
    }

    private static String mapStr(Object obj, String key) {
        if (!(obj instanceof Map)) return "";
        Object v = ((Map<?, ?>) obj).get(key);
        return v == null ? "" : String.valueOf(v);
    }

    // ---------------- bind data ----------------
    public void setUpcoming(List<GameRow> rows) {
        llUpcomingList.removeAllViews();
        if (rows == null || rows.isEmpty()) { tvUpcomingEmpty.setVisibility(View.VISIBLE); return; }
        tvUpcomingEmpty.setVisibility(View.GONE);
        int cap = Math.min(5, rows.size());
        for (int i = 0; i < cap; i++) addGameRow(llUpcomingList, rows.get(i));
    }

    public void setRecent(List<GameRow> rows) {
        llRecentList.removeAllViews();
        if (rows == null || rows.isEmpty()) { tvRecentEmpty.setVisibility(View.VISIBLE); return; }
        tvRecentEmpty.setVisibility(View.GONE);
        int cap = Math.min(5, rows.size());
        for (int i = 0; i < cap; i++) addGameRow(llRecentList, rows.get(i));
    }

    public void setRoster(List<PlayerRow> players) {
        llRosterList.removeAllViews();
        if (players == null || players.isEmpty()) { tvRosterEmpty.setVisibility(View.VISIBLE); return; }
        tvRosterEmpty.setVisibility(View.GONE);
        for (PlayerRow p : players) addPlayerRow(p);
    }

    public void setStars(List<StarRow> stars) {
        llStarList.removeAllViews();
        if (stars == null || stars.isEmpty()) { tvStarEmpty.setVisibility(View.VISIBLE); return; }
        tvStarEmpty.setVisibility(View.GONE);
        for (StarRow s : stars) addStarRow(s);
    }

    // ---------------- internal ----------------
    private void bindViews() {
        tvTitle   = findViewById(R.id.tvTitle);
        tvZhName  = findViewById(R.id.tvZhName);
        tvEnName  = findViewById(R.id.tvEnName);
        chipAbbr  = findViewById(R.id.chipAbbr);
        tvCity    = findViewById(R.id.tvCity);
        tvFounded = findViewById(R.id.tvFounded);
        ivLogo    = findViewById(R.id.ivLogo);

        tvWins   = findViewById(R.id.tvWins);
        tvLosses = findViewById(R.id.tvLosses);
        tvWinPct = findViewById(R.id.tvWinPct);

        ivFavorite    = findViewById(R.id.ivFavorite);
        ivAddFavorite = findViewById(R.id.ivAddFavorite);

        llUpcomingList  = findViewById(R.id.llUpcomingList);
        llRecentList    = findViewById(R.id.llRecentList);
        llRosterList    = findViewById(R.id.llRosterList);
        tvUpcomingEmpty = findViewById(R.id.tvUpcomingEmpty);
        tvRecentEmpty   = findViewById(R.id.tvRecentEmpty);
        tvRosterEmpty   = findViewById(R.id.tvRosterEmpty);

        llStarList       = findViewById(R.id.llStarList);
        tvStarEmpty      = findViewById(R.id.tvStarEmpty);
        starHeader       = findViewById(R.id.starHeader);
        starContent      = findViewById(R.id.starContent);
        ivStarArrowDown  = findViewById(R.id.ivStarArrow_down);
        ivStarArrowUp    = findViewById(R.id.ivStarArrow_up);

        rosterHeader       = findViewById(R.id.rosterHeader);
        rosterContent      = findViewById(R.id.rosterContent);
        ivRosterArrowDown  = findViewById(R.id.ivRosterArrow_down);
        ivRosterArrowUp    = findViewById(R.id.ivRosterArrow_up);
    }

    private void readExtras() {
        Intent in = getIntent();
        docId   = nz(in.getStringExtra("doc_id"));
        teamId  = nz(in.getStringExtra("team_id"));
        if (TextUtils.isEmpty(teamId)) {
            long idNum = in.getLongExtra("team_id", 0L);
            if (idNum > 0) teamId = String.valueOf(idNum);
        }
        enName  = nz(in.getStringExtra("full_name"));
        abbr    = nz(in.getStringExtra("abbreviation")).toUpperCase(Locale.US);
        city    = nz(in.getStringExtra("city"));
        founded = in.getLongExtra("year_founded", 0L);
        logoUrl = nz(in.getStringExtra("logo_url"));
    }

    private void renderHeader() {
        String zh = zhFromAbbr(abbr, enName);
        tvTitle.setText(TextUtils.isEmpty(zh) ? enName : zh + "隊");

        tvZhName.setText(TextUtils.isEmpty(zh) ? enName : zh);
        tvEnName.setText(enName.isEmpty() ? "-" : enName);
        chipAbbr.setText(abbr.isEmpty() ? "-" : abbr);
        tvCity.setText(city.isEmpty() ? "城市 -" : "城市 " + city);
        tvFounded.setText(founded > 0 ? (founded + " 成立") : "年成立 -");

        if (!loadLogoFromAssetsFirst()) {
            String fromRepo = safeLogoFromRepo();
            if (!TextUtils.isEmpty(fromRepo)) {
                ImageLoader.loadUrl(ivLogo, fromRepo, R.drawable.ic_team);
            } else if (!TextUtils.isEmpty(teamId) && teamId.matches("^\\d{10}$")) {
                String cdn = "https://cdn.nba.com/logos/nba/" + teamId + "/global/L/logo.png";
                ImageLoader.loadUrl(ivLogo, cdn, R.drawable.ic_team);
            } else {
                ImageLoader.loadGameLogo(ivLogo, abbr, enName, null);
            }
        }
    }

    private boolean loadLogoFromAssetsFirst() {
        List<String> candidates = new ArrayList<>();

        String abbrLower = nz(abbr).toLowerCase(Locale.US);
        String abbrUpper = nz(abbr).toUpperCase(Locale.US);
        String id        = nz(teamId);
        String fullKey   = nz(enName).trim()
                .toLowerCase(Locale.US)
                .replace(' ', '_')
                .replace('-', '_');

        if (!abbrLower.isEmpty()) candidates.add("nba_logos/" + abbrLower + ".png");
        if (!abbrUpper.isEmpty()) candidates.add("nba_logos/" + abbrUpper + ".png");
        if (!id.isEmpty())        candidates.add("nba_logos/" + id + ".png");
        if (!fullKey.isEmpty())   candidates.add("nba_logos/" + fullKey + ".png");

        for (String path : candidates) {
            try (InputStream is = getAssets().open(path)) {
                Bitmap bmp = BitmapFactory.decodeStream(is);
                if (bmp != null) {
                    ivLogo.setImageBitmap(bmp);
                    return true;
                }
            } catch (Exception ignore) {}
        }
        return false;
    }

    private String safeLogoFromRepo() {
        TeamLogoRepo repo = TeamLogoRepo.getInstance();
        String byAbbr = repo.getLogo(abbr);
        if (!TextUtils.isEmpty(byAbbr)) return byAbbr;
        String byFull = repo.getLogo(enName);
        if (!TextUtils.isEmpty(byFull)) return byFull;
        String zh = zhFromAbbr(abbr, null);
        String byZh = repo.getLogo(zh);
        if (!TextUtils.isEmpty(byZh)) return byZh;
        return repo.getLogo(teamId);
    }

    private void initFavoriteButtons() {
        favKey = favoriteKey();
        isFavNow = TeamFavoriteStore.getInstance(this).contains(favKey);
        applyFavUi(isFavNow);

        ivFavorite.setOnClickListener(v -> {
            TeamFavoriteStore.getInstance(this).add(favKey);
            isFavNow = true;
            applyFavUi(true);
            emitFavoriteChange(true);
        });
        ivAddFavorite.setOnClickListener(v -> {
            TeamFavoriteStore.getInstance(this).remove(favKey);
            isFavNow = false;
            applyFavUi(false);
            emitFavoriteChange(false);
        });
    }

    private void initRosterCollapsible() {
        collapseRoster(false);
        if (rosterHeader != null) rosterHeader.setOnClickListener(v -> toggleRoster());
        if (ivRosterArrowDown != null) ivRosterArrowDown.setOnClickListener(v -> expandRoster(true));
        if (ivRosterArrowUp != null)   ivRosterArrowUp.setOnClickListener(v -> collapseRoster(true));
    }

    private void initStarCollapsible() {
        collapseStars(false);
        if (starHeader != null) starHeader.setOnClickListener(v -> toggleStars());
        if (ivStarArrowDown != null) ivStarArrowDown.setOnClickListener(v -> expandStars(true));
        if (ivStarArrowUp != null)   ivStarArrowUp.setOnClickListener(v -> collapseStars(true));
    }

    private void toggleRoster() {
        if (rosterContent == null) return;
        boolean isShown = rosterContent.getVisibility() == View.VISIBLE;
        if (isShown) collapseRoster(true); else expandRoster(true);
    }

    private void toggleStars() {
        if (starContent == null) return;
        boolean shown = starContent.getVisibility() == View.VISIBLE;
        if (shown) collapseStars(true); else expandStars(true);
    }

    private void expandRoster(boolean animate) {
        if (rosterContent == null) return;
        rosterContent.setVisibility(View.VISIBLE);
        ivRosterArrowDown.setVisibility(View.GONE);
        ivRosterArrowUp.setVisibility(View.VISIBLE);
    }

    private void expandStars(boolean animate) {
        if (starContent == null) return;
        starContent.setVisibility(View.VISIBLE);
        ivStarArrowDown.setVisibility(View.GONE);
        ivStarArrowUp.setVisibility(View.VISIBLE);
    }

    private void collapseRoster(boolean animate) {
        if (rosterContent == null) return;
        rosterContent.setVisibility(View.GONE);
        ivRosterArrowDown.setVisibility(View.VISIBLE);
        ivRosterArrowUp.setVisibility(View.GONE);
    }

    private void collapseStars(boolean animate) {
        if (starContent == null) return;
        starContent.setVisibility(View.GONE);
        ivStarArrowDown.setVisibility(View.VISIBLE);
        ivStarArrowUp.setVisibility(View.GONE);
    }

    private void emitFavoriteChange(boolean newState) {
        Intent b = new Intent(ACTION_TEAM_FAV_CHANGED).setPackage(getPackageName());
        b.putExtra(EXTRA_FAV_KEY, favKey);
        b.putExtra(EXTRA_FAV_STATE, newState);
        sendBroadcast(b);

        Intent r = new Intent();
        r.putExtra(EXTRA_FAV_KEY, favKey);
        r.putExtra(EXTRA_FAV_STATE, newState);
        setResult(RESULT_OK, r);
    }

    private void applyFavUi(boolean fav) {
        ivFavorite.setVisibility(fav ? View.GONE : View.VISIBLE);
        ivAddFavorite.setVisibility(fav ? View.VISIBLE : View.GONE);
    }

    private String favoriteKey() {
        if (!TextUtils.isEmpty(teamId)) return teamId;
        if (!TextUtils.isEmpty(abbr))   return abbr.toUpperCase(Locale.US);
        return docId;
    }

    private void addGameRow(LinearLayout container, GameRow g) {
        View item = LayoutInflater.from(this).inflate(R.layout.item_team_game_row, container, false);

        TextView tvZh    = item.findViewById(R.id.tvZh);
        TextView tvVs    = item.findViewById(R.id.tvVs);
        TextView tvTime  = item.findViewById(R.id.tvTime);
        TextView tvScore = item.findViewById(R.id.tvScore);

        tvVs.setText(g.visitorAbbr + " vs " + g.homeAbbr);

        String zhVisitor = zhFromAbbr(g.visitorAbbr, g.visitorAbbr);
        String zhHome    = zhFromAbbr(g.homeAbbr, g.homeAbbr);
        tvZh.setText(zhVisitor + " vs " + zhHome);

        if (g.isFinal && g.visitorScore != null && g.homeScore != null) {
            tvScore.setVisibility(View.VISIBLE);
            tvTime.setVisibility(View.GONE);
            tvScore.setText(g.visitorScore + " : " + g.homeScore);
        } else {
            tvScore.setVisibility(View.GONE);
            tvTime.setVisibility(View.VISIBLE);
            tvTime.setText(SHOW_FMT.format(new Date(g.dateUtcMillis)));
        }

        item.setOnClickListener(v -> {
            String day = DAY_FMT.format(new Date(g.dateUtcMillis));
            Intent i = new Intent(this, game_schedule.class);
            i.putExtra(game_schedule.EXTRA_TARGET_DATE_LOCAL, day);
            startActivity(i);
        });

        container.addView(item);
    }

    private void addPlayerRow(PlayerRow p) {
        View item = LayoutInflater.from(this).inflate(R.layout.item_team_roster_row, llRosterList, false);
        ImageView ivHead = item.findViewById(R.id.ivHead);
        TextView  tvName = item.findViewById(R.id.tvName);
        TextView  tvSub  = item.findViewById(R.id.tvSub);

        tvName.setText(p.fullName);
        tvSub.setText(nz(p.position));

        if (!TextUtils.isEmpty(p.photoUrl)) {
            ImageLoader.loadUrl(ivHead, p.photoUrl, R.drawable.ic_person_placeholder);
        } else {
            ivHead.setImageResource(R.drawable.ic_person_placeholder);
        }

        item.setOnClickListener(v -> {
            Intent i = new Intent(this, PlayerDetailActivity.class);
            i.putExtra("doc_id", nz(p.playerId));
            i.putExtra("full_name", nz(p.fullName));
            i.putExtra("photo_url", nz(p.photoUrl));
            startActivity(i);
        });

        llRosterList.addView(item);
    }

    private void addStarRow(StarRow p) {
        View item = LayoutInflater.from(this).inflate(R.layout.item_team_star_row, llStarList, false);
        ImageView ivHead = item.findViewById(R.id.ivHead);
        TextView  tvName = item.findViewById(R.id.tvName);
        TextView  tvSub  = item.findViewById(R.id.tvSub);

        tvName.setText(p.fullName);
        tvSub.setText(nz(p.position));

        if (!TextUtils.isEmpty(p.photoUrl)) {
            ImageLoader.loadUrl(ivHead, p.photoUrl, R.drawable.ic_person_placeholder);
        } else {
            ivHead.setImageResource(R.drawable.ic_person_placeholder);
        }

        item.setOnClickListener(v -> {
            Intent i = new Intent(this, PlayerDetailActivity.class);
            i.putExtra("doc_id", nz(p.playerId));
            i.putExtra("full_name", nz(p.fullName));
            i.putExtra("photo_url", nz(p.photoUrl));
            startActivity(i);
        });

        llStarList.addView(item);
    }

    private void ensureHeaderFromFirestoreIfMissing() {
        boolean need = TextUtils.isEmpty(enName)
                || TextUtils.isEmpty(city)
                || founded <= 0
                || TextUtils.isEmpty(teamId);

        if (!need) return;

        String keyAbbr = nz(abbr).toUpperCase(Locale.US);
        if (keyAbbr.isEmpty()) return;

        FirebaseFirestore.getInstance()
                .collection("nba_teams")
                .whereEqualTo("abbreviation", keyAbbr)
                .limit(1)
                .get()
                .addOnSuccessListener(snap -> {
                    if (snap != null && !snap.isEmpty()) {
                        DocumentSnapshot d = snap.getDocuments().get(0);

                        if (TextUtils.isEmpty(teamId))  teamId  = teamId = d.getId(); // ← 用 documentId 當 teamId;
                        if (TextUtils.isEmpty(enName))  enName  = asStr(d.get("full_name"));
                        if (TextUtils.isEmpty(city))    city    = asStr(d.get("city"));

                        Number n = (Number) d.get("year_founded");
                        if (n != null) founded = n.longValue();

                        renderHeader();

                        // ★★★★★ 修正重點：teamId 補齊後，再載入戰績
                        if (!TextUtils.isEmpty(teamId)) {
                            loadSeasonInfo();
                        }
                    }
                });
    }

    private static String asStr(Object o){ return o==null? null:String.valueOf(o); }

    // -------- models --------
    public static class GameRow {
        public final long   dateUtcMillis;
        public final String visitorAbbr;
        public final String homeAbbr;
        public final boolean isFinal;
        public final Integer visitorScore;
        public final Integer homeScore;
        public final boolean isHome;

        public GameRow(long ms, String va, String ha,
                       boolean isFinal, Integer vs, Integer hs, boolean isHome) {
            this.dateUtcMillis = ms;
            this.visitorAbbr = va == null ? "" : va.toUpperCase(Locale.US);
            this.homeAbbr    = ha == null ? "" : ha.toUpperCase(Locale.US);
            this.isFinal = isFinal;
            this.visitorScore = vs;
            this.homeScore = hs;
            this.isHome = isHome;
        }

        public GameRow(long ms, String va, String ha) {
            this(ms, va, ha, false, null, null, false);
        }
    }

    public static class PlayerRow {
        public final String playerId;
        public final String fullName;
        public final String position;
        public final String photoUrl;
        public PlayerRow(String playerId, String fullName, String position, String photoUrl) {
            this.playerId = playerId;
            this.fullName = fullName;
            this.position = position;
            this.photoUrl = photoUrl;
        }
    }

    public static class StarRow {
        public final String playerId;
        public final String fullName;
        public final String position;
        public final String photoUrl;

        public StarRow(String playerId, String fullName, String position, String photoUrl) {
            this.playerId = playerId;
            this.fullName = fullName;
            this.position = position;
            this.photoUrl = photoUrl;
        }
    }

    // -------- utils --------
    private int dp(int v) { return Math.round(getResources().getDisplayMetrics().density * v); }
    private static String nz(String s) { return s == null ? "" : s; }

    private static Integer readScore(DocumentSnapshot d, String side) {
        Object scoresObj = d.get("scores");
        if (scoresObj instanceof Map) {
            Integer v = toInt(((Map<?, ?>) scoresObj).get(side));
            if (v != null) return v;
        }
        Object sideObj = d.get(side);
        if (sideObj instanceof Map) {
            Integer v = toInt(((Map<?, ?>) sideObj).get("score"));
            if (v != null) return v;
        }
        return toInt(d.get(side + "_score"));
    }

    private static Integer toInt(Object o) {
        if (o == null) return null;
        if (o instanceof Number) return ((Number) o).intValue();
        try { return Integer.parseInt(String.valueOf(o)); } catch (Exception ignore) { return null; }
    }

    private static String zhFromAbbr(String abbr, String fallbackEn) {
        if (abbr == null) return fallbackEn == null ? "-" : fallbackEn;
        String key = abbr.trim().toUpperCase(Locale.US);
        String zh = ZH_MAP.get(key);
        if (zh != null && !zh.isEmpty()) return zh;
        return (fallbackEn == null || fallbackEn.isEmpty()) ? "-" : fallbackEn;
    }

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

    private void loadSeasonInfo() {
        if (TextUtils.isEmpty(teamId)) {
            Log.d("TEAMDETAIL", "teamId empty");
            return;
        }

        FirebaseFirestore.getInstance()
                .collection("nba_teams")
                .document(teamId)   // ★★★ 用 docId 查
                .get()
                .addOnSuccessListener(d -> {
                    if (d == null || !d.exists()) {
                        Log.d("TEAMDETAIL", "no team doc for id=" + teamId);
                        return;
                    }

                    Map<String, Object> season = (Map<String, Object>) d.get("season_info_2526");
                    if (season == null) {
                        Log.d("TEAMDETAIL", "no season_info_2526");
                        return;
                    }

                    int wins   = ((Number) season.getOrDefault("wins", 0)).intValue();
                    int losses = ((Number) season.getOrDefault("losses", 0)).intValue();
                    double pct = ((Number) season.getOrDefault("win_pct", 0d)).doubleValue();

                    tvWins.setText("勝：" + wins);
                    tvLosses.setText("敗：" + losses);
                    tvWinPct.setText("勝率：" + String.format(Locale.US, "%.3f", pct));
                });
    }
}