package com.example.myapplication.gameSchedule;

import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewGroup.MarginLayoutParams;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.myapplication.R;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class DateStripAdapter extends RecyclerView.Adapter<DateStripAdapter.VH> {

    public interface OnDateClickListener {
        void onDateClick(@NonNull LocalDate date, int position);
    }

    private final List<LocalDate> dates = new ArrayList<>();
    private int selectedPos = RecyclerView.NO_POSITION;
    private OnDateClickListener listener;
    private int itemWidthPx = 0; // 由 Activity 設定：rvWidth / 7

    public void setOnDateClickListener(OnDateClickListener l) {
        this.listener = l;
    }

    public void setItemWidthPx(int w) {
        this.itemWidthPx = Math.max(0, w);
        notifyDataSetChanged();
    }

    public void setData(@NonNull List<LocalDate> newDates, int newSelectedPos) {
        dates.clear();
        dates.addAll(newDates);
        selectedPos = (newSelectedPos >= 0 && newSelectedPos < dates.size()) ? newSelectedPos : 0;
        notifyDataSetChanged();
    }

    public void setSelectedPosition(int pos) {
        if (pos == selectedPos) return;
        int old = selectedPos;
        selectedPos = pos;
        if (old != RecyclerView.NO_POSITION) notifyItemChanged(old);
        if (selectedPos != RecyclerView.NO_POSITION) notifyItemChanged(selectedPos);
    }

    public int getSelectedPosition() {
        return selectedPos;
    }

    public LocalDate getItem(int position) {
        return dates.get(position);
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_date_chip, parent, false);

        if (itemWidthPx > 0) {
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            lp.width = itemWidthPx;
            v.setLayoutParams(lp);
        }
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        LocalDate d = dates.get(position);

        h.tvDow.setText(getDowZh(d));
        h.tvDay.setText(String.valueOf(d.getDayOfMonth()));

        boolean selected = position == selectedPos;

        // 圓形 chip 背景：選中=紫底；未選=透明+邊框
        h.tvDay.setBackgroundResource(selected ? R.drawable.bg_date_chip_selected
                : R.drawable.bg_date_chip_normal);

        // 文字樣式：選中=白字粗體；未選=維持 XML 預設（不變色、不降透明）
        if (selected) {
            h.tvDay.setTypeface(null, Typeface.BOLD);
            h.tvDay.setTextColor(h.itemView.getResources().getColor(
                    android.R.color.white, h.itemView.getContext().getTheme()));
            h.tvDow.setTextColor(h.itemView.getResources().getColor(
                    android.R.color.white, h.itemView.getContext().getTheme()));
        } else {
            h.tvDay.setTypeface(null, Typeface.NORMAL);
            // 回到 XML 設定的顏色（不變淡）
            h.tvDay.setTextColor(0xFF333333); // #333333
            h.tvDow.setTextColor(0xFF666666); // #666666
        }

        // 不再動 alpha，確保未選中不會變淡
        // h.tvDow.setAlpha(...)  // 已移除

        // 項目左右間距
        if (h.itemView.getLayoutParams() instanceof MarginLayoutParams) {
            MarginLayoutParams mlp = (MarginLayoutParams) h.itemView.getLayoutParams();
            mlp.leftMargin = mlp.rightMargin = dp(h.itemView, 4);
            h.itemView.setLayoutParams(mlp);
        }

        h.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onDateClick(d, position);
        });
    }

    @Override
    public int getItemCount() {
        return dates.size();
    }

    private static String getDowZh(LocalDate d) {
        switch (d.getDayOfWeek().getValue()) { // 1..7
            case 1: return "一";
            case 2: return "二";
            case 3: return "三";
            case 4: return "四";
            case 5: return "五";
            case 6: return "六";
            default: return "日";
        }
    }

    private static int dp(View v, int dp) {
        float d = v.getResources().getDisplayMetrics().density;
        return Math.round(dp * d);
    }

    static class VH extends RecyclerView.ViewHolder {
        TextView tvDow, tvDay;
        VH(@NonNull View itemView) {
            super(itemView);
            tvDow = itemView.findViewById(R.id.tvDow);
            tvDay = itemView.findViewById(R.id.tvDay);
        }
    }
}