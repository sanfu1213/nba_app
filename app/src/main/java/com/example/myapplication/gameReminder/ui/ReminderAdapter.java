package com.example.myapplication.gameReminder.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.RecyclerView;

import com.example.myapplication.R;
import com.example.myapplication.gameReminder.data.ReminderDao;
import com.example.myapplication.gameReminder.data.ReminderEntity;

import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ReminderAdapter extends RecyclerView.Adapter<ReminderAdapter.VH> {

    private final List<ReminderEntity> items;
    private final Context ctx;
    private final ReminderDao dao;

    public ReminderAdapter(Context context, List<ReminderEntity> list, ReminderDao reminderDao) {
        this.items = list;
        this.ctx = context;
        this.dao = reminderDao;
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_reminder_row, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        ReminderEntity e = items.get(position);

        String awayLabel = safe(e.awayTeam); // 可能是「湖人隊 (LAL)」或「LAL」
        String homeLabel = safe(e.homeTeam);

        String awayAbbr = extractAbbrOrKeep(awayLabel);
        String homeAbbr = extractAbbrOrKeep(homeLabel);

        h.tvTitle.setText(awayAbbr + " vs " + homeAbbr);

        SimpleDateFormat fmt = new SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.TAIWAN);
        fmt.setTimeZone(TimeZone.getTimeZone("Asia/Taipei"));
        h.tvSub.setText(fmt.format(new Date(e.timeMillis)));

        boolean past = e.timeMillis < System.currentTimeMillis();
        h.tvStatus.setText(past ? "✅ 已發生" : "⏳ 未發生");

        loadTeamLogoFromAssets(awayAbbr, h.ivAwayLogo);
        loadTeamLogoFromAssets(homeAbbr, h.ivHomeLogo);

        h.itemView.setOnLongClickListener(v -> {
            new AlertDialog.Builder(ctx)
                    .setTitle("刪除提醒")
                    .setMessage("確定要刪除此提醒嗎？")
                    .setPositiveButton("刪除", (d, w) -> {
                        int idx = h.getBindingAdapterPosition();
                        if (idx == RecyclerView.NO_POSITION) return;
                        ReminderEntity target = items.get(idx);
                        new Thread(() -> {
                            dao.delete(target);
                            ((AppCompatActivity) ctx).runOnUiThread(() -> {
                                items.remove(idx);
                                notifyItemRemoved(idx);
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
    public int getItemCount() { return items == null ? 0 : items.size(); }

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

    private static String safe(String s) { return s == null ? "" : s; }

    private static String extractAbbrOrKeep(String label) {
        if (label == null) return "";
        Matcher m = Pattern.compile("\\(([A-Z]{2,4})\\)").matcher(label);
        return m.find() ? m.group(1) : label.trim();
    }

    private void loadTeamLogoFromAssets(String abbr, ImageView target) {
        String key = abbr == null ? "" : abbr.trim().toLowerCase(Locale.US);
        if (key.isEmpty()) { target.setImageResource(R.drawable.ic_team); return; }
        try (InputStream is = ctx.getAssets().open("nba_logos/" + key + ".png")) {
            Bitmap bmp = BitmapFactory.decodeStream(is);
            if (bmp != null) { target.setImageBitmap(bmp); return; }
        } catch (Exception ignore) {}
        target.setImageResource(R.drawable.ic_team);
    }
}