package com.example.myapplication;

import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.PendingIntent;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.myapplication.gameReminder.data.AppDatabase;
import com.example.myapplication.gameReminder.data.ReminderDao;
import com.example.myapplication.gameReminder.data.ReminderEntity;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class game_reminder extends AppCompatActivity {

    public static final String EXTRA_AWAY_ABBR = "away_abbr";
    public static final String EXTRA_HOME_ABBR = "home_abbr";
    public static final String EXTRA_START_UTC_MS = "start_utc_ms";

    private static final TimeZone TZ_TAIPEI = TimeZone.getTimeZone("Asia/Taipei");

    private Calendar calendar;

    private AutoCompleteTextView etHome;
    private AutoCompleteTextView etAway;
    private TextInputEditText etDate;
    private TextInputEditText etTime;
    private TextView btnCreate;
    private ImageView ivHome;

    private RecyclerView rvReminders;
    private TextView tvEmpty;
    private ReminderRowAdapter adapter;

    private ReminderDao reminderDao;
    private boolean extrasFilled = false;

    private static final String[] NBA_TEAMS = {
            "塞爾提克隊 (BOS)", "籃網隊 (BKN)", "尼克隊 (NYK)", "76人隊 (PHI)", "暴龍隊 (TOR)",
            "公牛隊 (CHI)", "騎士隊 (CLE)", "活塞隊 (DET)", "溜馬隊 (IND)", "公鹿隊 (MIL)",
            "老鷹隊 (ATL)", "黃蜂隊 (CHA)", "熱火隊 (MIA)", "魔術隊 (ORL)", "巫師隊 (WAS)",
            "金塊隊 (DEN)", "灰狼隊 (MIN)", "雷霆隊 (OKC)", "拓荒者隊 (POR)", "爵士隊 (UTA)",
            "勇士隊 (GSW)", "快艇隊 (LAC)", "湖人隊 (LAL)", "太陽隊 (PHX)", "國王隊 (SAC)",
            "獨行俠隊 (DAL)", "火箭隊 (HOU)", "灰熊隊 (MEM)", "鵜鶘隊 (NOP)", "馬刺隊 (SAS)"
    };

    private static final HashMap<String, String> ABBR_MAP = buildAbbrMap();
    private static HashMap<String, String> buildAbbrMap() {
        HashMap<String, String> map = new HashMap<>();
        Pattern p = Pattern.compile("\\(([A-Z]{2,4})\\)");
        for (String s : NBA_TEAMS) {
            Matcher m = p.matcher(s);
            if (m.find()) map.put(m.group(1), s);
        }
        return map;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_game_reminder);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1);
        }

        calendar = Calendar.getInstance();
        reminderDao = AppDatabase.getInstance(this).reminderDao();

        etHome  = findViewById(R.id.etHome);
        etAway  = findViewById(R.id.etAway);
        etDate  = findViewById(R.id.etDate);
        etTime  = findViewById(R.id.etTime);
        btnCreate = findViewById(R.id.btnCreate);
        ivHome = findViewById(R.id.home);

        rvReminders = findViewById(R.id.rvReminders);
        tvEmpty = findViewById(R.id.tvEmpty);

        ivHome.setOnClickListener(v -> {
            Intent intent = new Intent(this, MainActivity2.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
        });

        ArrayAdapter<String> teamAdapter =
                new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, NBA_TEAMS);
        etHome.setAdapter(teamAdapter);
        etAway.setAdapter(teamAdapter);
        etHome.setThreshold(0);
        etAway.setThreshold(0);
        etHome.setOnFocusChangeListener((v, hasFocus) -> { if (hasFocus) etHome.showDropDown(); });
        etAway.setOnFocusChangeListener((v, hasFocus) -> { if (hasFocus) etAway.showDropDown(); });

        TextInputLayout tilHome = findViewById(R.id.tilHome);
        TextInputLayout tilAway = findViewById(R.id.tilAway);
        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {
                if (tilHome != null) tilHome.setHint(etHome.getText().length() == 0 ? "主隊" : "");
                if (tilAway != null) tilAway.setHint(etAway.getText().length() == 0 ? "客隊" : "");
            }
            @Override public void afterTextChanged(Editable s) {}
        };
        etHome.addTextChangedListener(watcher);
        etAway.addTextChangedListener(watcher);

        etDate.setFocusable(false);
        etDate.setOnClickListener(v -> {
            DatePickerDialog d = new DatePickerDialog(this,
                    (view, y, m, dOfM) -> {
                        calendar.set(Calendar.YEAR, y);
                        calendar.set(Calendar.MONTH, m);
                        calendar.set(Calendar.DAY_OF_MONTH, dOfM);
                        updateDateTimePreview();
                    },
                    calendar.get(Calendar.YEAR),
                    calendar.get(Calendar.MONTH),
                    calendar.get(Calendar.DAY_OF_MONTH));
            d.show();
        });

        etTime.setFocusable(false);
        etTime.setOnClickListener(v -> {
            TimePickerDialog t = new TimePickerDialog(this,
                    (view, h, min) -> {
                        calendar.set(Calendar.HOUR_OF_DAY, h);
                        calendar.set(Calendar.MINUTE, min);
                        calendar.set(Calendar.SECOND, 0);
                        updateDateTimePreview();
                    },
                    calendar.get(Calendar.HOUR_OF_DAY),
                    calendar.get(Calendar.MINUTE),
                    true);
            t.show();
        });

        btnCreate.setOnClickListener(v -> setReminder());

        rvReminders.setLayoutManager(new LinearLayoutManager(this));
        loadRemindersIntoList();

        fillFromExtrasIfAny();
        updateDateTimePreview();
    }

    private void fillFromExtrasIfAny() {
        Intent it = getIntent();
        if (it == null) return;

        String awayAbbr = it.getStringExtra(EXTRA_AWAY_ABBR);
        String homeAbbr = it.getStringExtra(EXTRA_HOME_ABBR);
        long startMs = it.getLongExtra(EXTRA_START_UTC_MS, 0L);

        if (notEmpty(awayAbbr) && notEmpty(homeAbbr)) {
            String awayLabel = ABBR_MAP.getOrDefault(awayAbbr.toUpperCase(Locale.US), awayAbbr);
            String homeLabel = ABBR_MAP.getOrDefault(homeAbbr.toUpperCase(Locale.US), homeAbbr);
            etAway.setText(awayLabel);
            etHome.setText(homeLabel);
            extrasFilled = true;
        }
        if (startMs > 0) calendar.setTimeInMillis(startMs);
    }

    private void setReminder() {
        AlarmManager alarmManager = (AlarmManager) getSystemService(ALARM_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                !alarmManager.canScheduleExactAlarms()) {
            startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM));
            return;
        }

        String home = safe(etHome.getText());
        String away = safe(etAway.getText());
        if (home.isEmpty() || away.isEmpty()) {
            Toast.makeText(this, "請輸入主隊與客隊", Toast.LENGTH_SHORT).show();
            return;
        }
        if (home.equals(away)) {
            new AlertDialog.Builder(this)
                    .setTitle("錯誤的輸入內容")
                    .setMessage("主場與客場隊伍不可相同")
                    .setPositiveButton("確認", null)
                    .show();
            return;
        }

        long triggerTime = calendar.getTimeInMillis();
        if (triggerTime < System.currentTimeMillis()) {
            Toast.makeText(this, "提醒時間不可小於現在", Toast.LENGTH_SHORT).show();
            return;
        }

        String title = extractAbbrOrKeep(away) + " vs " + extractAbbrOrKeep(home);
        Intent intent = new Intent(this, ReminderReceiver.class);
        intent.putExtra("team", title);

        PendingIntent pi = PendingIntent.getBroadcast(
                this,
                (int) System.currentTimeMillis(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pi);
        else
            alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerTime, pi);

        ReminderEntity entity = new ReminderEntity(away, home, triggerTime);
        new Thread(() -> {
            reminderDao.insert(entity);
            runOnUiThread(() -> {
                toastCreated(title, triggerTime);
                loadRemindersIntoList();
            });
        }).start();
    }

    private void loadRemindersIntoList() {
        new Thread(() -> {
            List<ReminderEntity> data = reminderDao.getAllOrderByTimeDesc();
            runOnUiThread(() -> {
                if (adapter == null) {
                    adapter = new ReminderRowAdapter(this, data, reminderDao,
                            item -> {
                                etAway.setText(item.awayTeam);
                                etHome.setText(item.homeTeam);
                                calendar.setTimeInMillis(item.timeMillis);
                                updateDateTimePreview();
                            });
                    rvReminders.setAdapter(adapter);
                } else {
                    adapter.setData(data);
                }
                tvEmpty.setVisibility((data == null || data.isEmpty()) ? View.VISIBLE : View.GONE);
            });
        }).start();
    }

    private void updateDateTimePreview() {
        SimpleDateFormat d = new SimpleDateFormat("yyyy/MM/dd", Locale.TAIWAN);
        SimpleDateFormat t = new SimpleDateFormat("HH:mm", Locale.TAIWAN);
        d.setTimeZone(TZ_TAIPEI);
        t.setTimeZone(TZ_TAIPEI);
        etDate.setText(d.format(calendar.getTime()));
        etTime.setText(t.format(calendar.getTime()));
    }

    private void toastCreated(String title, long triggerTime) {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.TAIWAN);
        fmt.setTimeZone(TimeZone.getTimeZone("Asia/Taipei"));
        Toast.makeText(this, "提醒已設定：" + title + "\n時間：" + fmt.format(triggerTime), Toast.LENGTH_LONG).show();
    }

    private static boolean notEmpty(String s) { return s != null && !s.trim().isEmpty(); }
    private static String safe(CharSequence cs) { return cs == null ? "" : cs.toString().trim(); }

    private static String extractAbbrOrKeep(String label) {
        Matcher m = Pattern.compile("\\(([A-Z]{2,4})\\)").matcher(label == null ? "" : label);
        return m.find() ? m.group(1) : (label == null ? "" : label);
    }

    private static String toAbbrForTitle(String label) {
        String ab = extractFromParen(label);
        return ab != null ? ab : label;
    }

    private static String extractFromParen(String s) {
        if (s == null) return null;
        Matcher m = Pattern.compile("\\(([A-Z]{2,4})\\)").matcher(s);
        return m.find() ? m.group(1) : null;
    }

    private static void loadTeamLogoFromAssets(Context ctx, String abbr, ImageView into) {
        if (into == null) return;
        String key = abbr == null ? "" : abbr.trim().toLowerCase(Locale.US);
        if (key.isEmpty()) { into.setImageResource(R.drawable.ic_team); return; }
        try (InputStream is = ctx.getAssets().open("nba_logos/" + key + ".png")) {
            Bitmap bmp = BitmapFactory.decodeStream(is);
            if (bmp != null) { into.setImageBitmap(bmp); return; }
        } catch (Exception ignored) {}
        into.setImageResource(R.drawable.ic_team);
    }

    private static class ReminderRowAdapter extends RecyclerView.Adapter<ReminderRowAdapter.VH> {
        interface OnItemClick { void onClick(ReminderEntity item); }

        private final Context ctx;
        private final ReminderDao dao;
        private List<ReminderEntity> data;
        private final OnItemClick clicker;
        private final SimpleDateFormat fmt;

        ReminderRowAdapter(Context ctx, List<ReminderEntity> data, ReminderDao dao, OnItemClick c) {
            this.ctx = ctx;
            this.data = data;
            this.dao = dao;
            this.clicker = c;
            this.fmt = new SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.TAIWAN);
            this.fmt.setTimeZone(TimeZone.getTimeZone("Asia/Taipei"));
        }

        void setData(List<ReminderEntity> d) {
            this.data = d;
            notifyDataSetChanged();
        }

        @NonNull @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_reminder_row, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            ReminderEntity item = data.get(position);

            String awayAbbr = toAbbrForTitle(item.awayTeam);
            String homeAbbr = toAbbrForTitle(item.homeTeam);

            h.tvTitle.setText(awayAbbr + " vs " + homeAbbr);
            h.tvSub.setText(fmt.format(item.timeMillis));

            boolean past = item.timeMillis < System.currentTimeMillis();
            h.tvStatus.setText(past ? "已發生" : "未觸發");

            loadTeamLogoFromAssets(ctx, awayAbbr, h.ivAwayLogo);
            loadTeamLogoFromAssets(ctx, homeAbbr, h.ivHomeLogo);

            h.itemView.setOnClickListener(v -> {
                if (clicker != null) clicker.onClick(item);
            });

            h.itemView.setOnLongClickListener(v -> {
                new AlertDialog.Builder(ctx)
                        .setTitle("刪除提醒")
                        .setMessage("確定要刪除此提醒嗎？")
                        .setPositiveButton("刪除", (d, w) -> {
                            new Thread(() -> {
                                dao.delete(item);
                                ((AppCompatActivity) ctx).runOnUiThread(() -> {
                                    int idx = h.getBindingAdapterPosition();
                                    if (idx != RecyclerView.NO_POSITION) {
                                        data.remove(idx);
                                        notifyItemRemoved(idx);
                                    } else {
                                        notifyDataSetChanged();
                                    }
                                    Toast.makeText(ctx, "已刪除提醒", Toast.LENGTH_SHORT).show();
                                });
                            }).start();
                        })
                        .setNegativeButton("取消", null)
                        .show();
                return true;
            });
        }

        @Override
        public int getItemCount() { return data == null ? 0 : data.size(); }

        static class VH extends RecyclerView.ViewHolder {
            ImageView ivAwayLogo, ivHomeLogo;
            TextView tvTitle, tvSub, tvStatus;

            VH(@NonNull View v) {
                super(v);
                ivAwayLogo = v.findViewById(R.id.ivAwayLogo);
                ivHomeLogo = v.findViewById(R.id.ivHomeLogo);
                tvTitle = v.findViewById(R.id.tvTitle);
                tvSub = v.findViewById(R.id.tvSub);
                tvStatus = v.findViewById(R.id.tvStatus);
            }
        }
    }
}