package com.example.myapplication.playerSearch;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.myapplication.R;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class YearStatsAdapter extends RecyclerView.Adapter<YearStatsAdapter.VH> {

    private final List<Map<String, Object>> data = new ArrayList<>();

    /** 設置資料 */
    public void setData(List<Map<String, Object>> list) {
        data.clear();
        if (list != null) data.addAll(list);
        notifyDataSetChanged();
    }

    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_player_year_stat, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        Map<String, Object> row = data.get(position);

        String season = cleanYear(row.get("season"));
        int gp = intOf(row.get("gp"));

        h.tvSeason.setText(season);
        h.tvGP.setText(String.valueOf(gp));

        double pts = avg(row.get("pts"), gp);
        double reb = avg(row.get("reb"), gp);
        double ast = avg(row.get("ast"), gp);
        double stl = avg(row.get("stl"), gp);
        double blk = avg(row.get("blk"), gp);

        h.tvPTS.setText(format1(pts));
        h.tvREB.setText(format1(reb));
        h.tvAST.setText(format1(ast));
        h.tvSTL.setText(format1(stl));
        h.tvBLK.setText(format1(blk));

        h.tvFG.setText(pct(row.get("fg_pct")));
        h.tvFG3.setText(pct(row.get("fg3_pct")));
        h.tvFT.setText(pct(row.get("ft_pct")));
    }

    @Override
    public int getItemCount() {
        return data.size();
    }

    static class VH extends RecyclerView.ViewHolder {

        TextView tvSeason, tvGP, tvPTS, tvREB, tvAST, tvSTL, tvBLK, tvFG, tvFG3, tvFT;

        VH(@NonNull View itemView) {
            super(itemView);
            tvSeason = itemView.findViewById(R.id.tvSeason);
            tvGP     = itemView.findViewById(R.id.tvGP);
            tvPTS    = itemView.findViewById(R.id.tvPTS);
            tvREB    = itemView.findViewById(R.id.tvREB);
            tvAST    = itemView.findViewById(R.id.tvAST);
            tvSTL    = itemView.findViewById(R.id.tvSTL);
            tvBLK    = itemView.findViewById(R.id.tvBLK);
            tvFG     = itemView.findViewById(R.id.tvFG);
            tvFG3    = itemView.findViewById(R.id.tvFG3);
            tvFT     = itemView.findViewById(R.id.tvFT);
        }
    }

    // ========= 工具函式 =========

    private static String nz(Object o) {
        return (o == null) ? "" : String.valueOf(o);
    }


    /** 場均計算 = 總和 / GP */
    private static double avg(Object total, int gp) {
        if (gp <= 0) return 0.0;
        double t = doubleOf(total);
        return t / gp;
    }


    /** 格式化：1 位小數 */
    private static String format1(double v) {
        return String.format(Locale.US, "%.1f", v);
    }

    /** 百分比格式 */
    private static String pct(Object o) {
        double v = doubleOf(o);
        if (v <= 0) return "-";
        return String.format(Locale.US, "%.1f%%", v * 100.0);
    }

    private static double doubleOf(Object o) {
        try {
            if (o == null) return 0.0;
            if (o instanceof Number) return ((Number) o).doubleValue();
            return Double.parseDouble(String.valueOf(o));
        } catch (Exception e) {
            return 0.0;
        }
    }

    private static int intOf(Object o) {
        try {
            if (o == null) return 0;
            if (o instanceof Number) return ((Number) o).intValue();
            return Integer.parseInt(String.valueOf(o));
        } catch (Exception e) {
            return 0;
        }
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
}