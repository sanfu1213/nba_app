// app/src/main/java/com/example/myapplication/game_schedule.java
package com.example.myapplication;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.PagerSnapHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.example.myapplication.common.TeamLogoRepo;
import com.example.myapplication.gameSchedule.DateStripAdapter;
import com.example.myapplication.gameSchedule.Game;
import com.example.myapplication.gameSchedule.GameAdapter;
import com.google.firebase.FirebaseApp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class game_schedule extends AppCompatActivity {

    // 對外傳入參數（新鍵）
    public static final String EXTRA_TARGET_DATE_LOCAL  = "target_date_local"; // yyyy-MM-dd（以台北為準）
    public static final String EXTRA_TARGET_DATE_UTC_MS = "target_utc_ms";     // long UTC 毫秒
    // 兼容舊鍵
    private static final String EXTRA_SELECTED_DATE_OLD = "selected_date";     // yyyy-MM-dd
    private static final String EXTRA_SELECTED_MS_OLD   = "selected_utc_ms";   // long UTC 毫秒

    private static final String COLLECTION = "nba_games";
    private static final DateTimeFormatter ISO_Z =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
    private static final ZoneId Z_TW = ZoneId.of("Asia/Taipei");

    private static final int INIT_MONTHS_BEFORE = 3;
    private static final int INIT_MONTHS_AFTER  = 3;
    private static final int VISIBLE_COUNT = 7;

    private FirebaseFirestore db;
    private ProgressBar progress;
    private TextView tvEmpty, tvMonth;
    private RecyclerView rvGames, rvDateStrip;
    private GameAdapter adapter;
    private LinearLayoutManager stripLm;
    private DateStripAdapter stripAdapter;
    private PagerSnapHelper snapHelper;

    private final List<LocalDate> buffer = new ArrayList<>();
    private LocalDate selectedDate;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_game_schedule);

        ImageView home = findViewById(R.id.home);
        home.setOnClickListener(v -> startActivity(new Intent(this, MainActivity2.class)));

        FirebaseApp.initializeApp(this);
        db = FirebaseFirestore.getInstance();

        tvMonth     = findViewById(R.id.tvMonth);
        progress    = findViewById(R.id.progress);
        tvEmpty     = findViewById(R.id.tvEmpty);
        rvGames     = findViewById(R.id.rvGames);
        rvDateStrip = findViewById(R.id.rvDateStrip);

        rvGames.setLayoutManager(new LinearLayoutManager(this));
        rvGames.setHasFixedSize(true);
        adapter = new GameAdapter(this, db);
        rvGames.setAdapter(adapter);

        adapter.setOnReminderClickListener(this::showReminderConfirm);

        adapter.setOnTeamClickListener((abbr, teamId, fullName, city) -> {
            Intent it = new Intent(game_schedule.this, com.example.myapplication.teamSearch.TeamDetailActivity.class);
            it.putExtra("abbreviation", abbr);
            it.putExtra("team_id", teamId);
            it.putExtra("full_name", fullName);
            it.putExtra("city", city);
            startActivity(it);
        });

        selectedDate = resolveInitialDateFromIntent();
        rebuildBufferAround(selectedDate);

        stripLm = new LinearLayoutManager(this, RecyclerView.HORIZONTAL, false);
        rvDateStrip.setLayoutManager(stripLm);
        stripAdapter = new DateStripAdapter();
        rvDateStrip.setAdapter(stripAdapter);

        int initIndex = indexOf(buffer, selectedDate);
        stripAdapter.setData(new ArrayList<>(buffer), initIndex);

        snapHelper = new PagerSnapHelper();
        snapHelper.attachToRecyclerView(rvDateStrip);

        rvDateStrip.post(() -> {
            int rvW = rvDateStrip.getWidth();
            int itemW = Math.max(1, rvW / VISIBLE_COUNT);
            stripAdapter.setItemWidthPx(itemW);
            int sidePadding = Math.max(0, (rvW - itemW) / 2);
            rvDateStrip.setPadding(sidePadding, 0, sidePadding, 0);
            rvDateStrip.setClipToPadding(false);
            stripLm.scrollToPosition(initIndex);
            rvDateStrip.post(() -> rvDateStrip.smoothScrollToPosition(initIndex));
        });

        stripAdapter.setOnDateClickListener((date, pos) -> {
            if (pos != stripAdapter.getSelectedPosition()) {
                stripAdapter.setSelectedPosition(pos);
            }
            selectedDate = date;
            updateMonthLabel(date);
            queryFor(date);
            rvDateStrip.smoothScrollToPosition(pos);
        });

        rvDateStrip.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView rv, int newState) {
                super.onScrollStateChanged(rv, newState);
                if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    View center = snapHelper.findSnapView(stripLm);
                    if (center != null) {
                        int pos = stripLm.getPosition(center);
                        if (pos != RecyclerView.NO_POSITION &&
                                pos != stripAdapter.getSelectedPosition()) {
                            LocalDate date = stripAdapter.getItem(pos);
                            stripAdapter.setSelectedPosition(pos);
                            selectedDate = date;
                            updateMonthLabel(date);
                            queryFor(date);
                        }
                    }
                }
            }
        });

        updateMonthLabel(selectedDate);
        tvMonth.setOnClickListener(v -> showPicker());
        queryFor(selectedDate);
    }

    private LocalDate resolveInitialDateFromIntent() {
        Intent it = getIntent();
        if (it != null) {
            // 新鍵：yyyy-MM-dd
            String local = it.getStringExtra(EXTRA_TARGET_DATE_LOCAL);
            if (local != null && !local.trim().isEmpty()) {
                try { return LocalDate.parse(local.trim()); } catch (Exception ignore) {}
            }
            // 舊鍵：yyyy-MM-dd
            String old = it.getStringExtra(EXTRA_SELECTED_DATE_OLD);
            if (old != null && !old.trim().isEmpty()) {
                try { return LocalDate.parse(old.trim()); } catch (Exception ignore) {}
            }
            // 新鍵：UTC 毫秒
            long msNew = it.getLongExtra(EXTRA_TARGET_DATE_UTC_MS, Long.MIN_VALUE);
            if (msNew != Long.MIN_VALUE) {
                try { return Instant.ofEpochMilli(msNew).atZone(Z_TW).toLocalDate(); } catch (Exception ignore) {}
            }
            // 舊鍵：UTC 毫秒
            long msOld = it.getLongExtra(EXTRA_SELECTED_MS_OLD, Long.MIN_VALUE);
            if (msOld != Long.MIN_VALUE) {
                try { return Instant.ofEpochMilli(msOld).atZone(Z_TW).toLocalDate(); } catch (Exception ignore) {}
            }
        }
        return LocalDate.now(Z_TW);
    }

    private void showReminderConfirm(GameAdapter.ReminderPayload p) {
        String msg = p.awayAbbr + " VS " + p.homeAbbr + "\n"
                + "開球：" + p.startHHmmTaipei ;

        new AlertDialog.Builder(this)
                .setTitle("設定提醒")
                .setMessage(msg)
                .setPositiveButton("確定", (d, w) -> goToReminder(p))
                .setNegativeButton("取消", null)
                .show();
    }

    private void goToReminder(GameAdapter.ReminderPayload p) {
        Intent it = new Intent(this, game_reminder.class);
        it.putExtra("away_abbr", p.awayAbbr);
        it.putExtra("home_abbr", p.homeAbbr);
        it.putExtra("start_utc_ms", p.startMillisUtc);
        it.putExtra("start_hhmm_tw", p.startHHmmTaipei);
        startActivity(it);
    }

    private void showPicker() {
        LocalDate d = selectedDate;
        new android.app.DatePickerDialog(this,
                (view, y, m, day) -> {
                    LocalDate picked = LocalDate.of(y, m + 1, day);
                    ensureDateVisible(picked);
                    int idx = indexOf(buffer, picked);
                    stripAdapter.setData(new ArrayList<>(buffer), idx);
                    stripAdapter.setSelectedPosition(idx);
                    selectedDate = picked;
                    updateMonthLabel(picked);
                    queryFor(picked);
                    rvDateStrip.post(() -> rvDateStrip.smoothScrollToPosition(idx));
                },
                d.getYear(), d.getMonthValue() - 1, d.getDayOfMonth()
        ).show();
    }

    private void ensureDateVisible(@NonNull LocalDate target) {
        if (buffer.isEmpty()
                || target.isBefore(buffer.get(0))
                || target.isAfter(buffer.get(buffer.size() - 1))) {
            rebuildBufferAround(target);
        }
    }

    private void rebuildBufferAround(@NonNull LocalDate target) {
        buffer.clear();
        buffer.addAll(buildDatesRange(
                target.minusMonths(INIT_MONTHS_BEFORE),
                target.plusMonths(INIT_MONTHS_AFTER)
        ));
    }

    private List<LocalDate> buildDatesRange(LocalDate startInclusive, LocalDate endInclusive) {
        LocalDate s = YearMonth.from(startInclusive).atDay(1);
        LocalDate e = YearMonth.from(endInclusive).atEndOfMonth();
        List<LocalDate> out = new ArrayList<>();
        LocalDate cur = s;
        while (!cur.isAfter(e)) {
            out.add(cur);
            cur = cur.plusDays(1);
        }
        return out;
    }

    private int indexOf(List<LocalDate> list, LocalDate d) {
        int idx = list.indexOf(d);
        return Math.max(0, idx);
    }

    private void updateMonthLabel(LocalDate date) {
        tvMonth.setText(date.getYear() + " 年 " + date.getMonthValue() + " 月");
    }

    private void showLoading(boolean show) {
        progress.setVisibility(show ? View.VISIBLE : View.GONE);
        tvEmpty.setVisibility(View.GONE);
    }

    private void queryFor(LocalDate localDateTW) {
        showLoading(true);

        ZonedDateTime startLocal = localDateTW.atStartOfDay(Z_TW);
        ZonedDateTime endLocal   = startLocal.plusDays(1);
        ZonedDateTime startUtc   = startLocal.withZoneSameInstant(ZoneOffset.UTC);
        ZonedDateTime endUtc     = endLocal.withZoneSameInstant(ZoneOffset.UTC);

        String startIso = startUtc.format(ISO_Z);
        String endIso   = endUtc.format(ISO_Z);

        db.collection(COLLECTION)
                .orderBy("date_utc")
                .whereGreaterThanOrEqualTo("date_utc", startIso)
                .whereLessThan("date_utc", endIso)
                .limit(200)
                .get()
                .addOnSuccessListener(this::applySnapshot)
                .addOnFailureListener(e -> {
                    showLoading(false);
                    adapter.setData(Collections.emptyList());
                    tvEmpty.setVisibility(View.VISIBLE);
                });
    }

    private void applySnapshot(@Nullable QuerySnapshot snap) {
        showLoading(false);
        ArrayList<Game> list = new ArrayList<>();
        if (snap != null) {
            for (DocumentSnapshot d : snap.getDocuments()) {
                Game g = d.toObject(Game.class);
                if (g == null) continue;
                g.setId(d.getId());
                list.add(g);
            }
        }
        list.sort((a, b) -> {
            String x = a.getDate_utc(), y = b.getDate_utc();
            if (x == null && y == null) return 0;
            if (x == null) return 1;
            if (y == null) return -1;
            return x.compareTo(y);
        });
        if (list.isEmpty()) {
            adapter.setData(Collections.emptyList());
            tvEmpty.setVisibility(View.VISIBLE);
        } else {
            adapter.setData(list);
            tvEmpty.setVisibility(View.GONE);
        }
    }
}