// app/src/main/java/com/example/myapplication/teamSearch/TeamAdapter.java
package com.example.myapplication.teamSearch;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.myapplication.R;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class TeamAdapter extends RecyclerView.Adapter<TeamAdapter.VH> {

    public interface OnItemClickListener { void onItemClick(Team team); }
    private OnItemClickListener itemClickListener;
    public void setOnItemClickListener(OnItemClickListener l) { this.itemClickListener = l; }

    public interface OnFavoriteChangedListener { void onChanged(Team team, boolean isFavorite); }
    private OnFavoriteChangedListener favoriteChangedListener;
    public void setOnFavoriteChangedListener(OnFavoriteChangedListener l) { this.favoriteChangedListener = l; }

    private final List<Team> data = new ArrayList<>();
    private final Set<String> favoriteIds = new HashSet<>();
    private boolean pinFavoritesFirst = true;

    public void setPinFavoritesFirst(boolean enable) {
        this.pinFavoritesFirst = enable;
        sortIfNeeded();
        notifyDataSetChanged();
    }

    public void setFavoriteIds(Set<String> ids) {
        favoriteIds.clear();
        if (ids != null) favoriteIds.addAll(ids);
        sortIfNeeded();
        notifyDataSetChanged();
    }

    public void setData(List<Team> list) {
        data.clear();
        if (list != null) data.addAll(list);
        sortIfNeeded();
        notifyDataSetChanged();
    }

    private void sortIfNeeded() {
        if (!pinFavoritesFirst || favoriteIds.isEmpty()) return;
        data.sort((a, b) -> {
            boolean fa = isFavorite(a);
            boolean fb = isFavorite(b);
            if (fa != fb) return fa ? -1 : 1; // 最愛置頂
            String ab = safe(a.getAbbreviation()).toUpperCase(Locale.US);
            String bb = safe(b.getAbbreviation()).toUpperCase(Locale.US);
            int c = ab.compareTo(bb);
            if (c != 0) return c;
            String za = zhNameFor(a);
            String zb = zhNameFor(b);
            return za.compareToIgnoreCase(zb);
        });
    }

    private boolean isFavorite(Team t) {
        String k = keyOf(t);
        return k != null && favoriteIds.contains(k);
    }

    /** key：優先 team_id(String)，否則用縮寫 */
    private String keyOf(Team t) {
        if (t == null) return null;
        String tid = safe(t.getTeam_id());
        if (!tid.isEmpty()) return tid; // 例如 "1610612747"
        String abbr = safe(t.getAbbreviation());
        if (!abbr.isEmpty()) return abbr.toUpperCase(Locale.US);
        return null;
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_team, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        Team t = data.get(position);

        String abbr = safe(t.getAbbreviation()).toUpperCase(Locale.US);
        String city = safe(t.getCity());
        Long founded = t.getYear_founded();

        String zhName = zhNameFor(t);
        h.tvName.setText(zhName.isEmpty() ? "-" : zhName + "隊");

        String sub = joinDot(
                emptyToNull(city),
                emptyToNull(abbr),
                founded != null && founded > 0 ? "成立 " + founded : null
        );
        h.tvSub.setText(sub.isEmpty() ? "-" : sub);

        // 隊徽（ImageLoader 第四參數是 String teamId，這裡直接傳）
        ImageLoader.loadGameLogo(h.ivLogo, abbr, zhName, t.getTeam_id());

        // 收藏圖示切換：空心(ivFavorite) / 紅心(ivAddFavorite)
        boolean fav = isFavorite(t);
        h.ivFavorite.setVisibility(fav ? View.GONE : View.VISIBLE);
        h.ivAddFavorite.setVisibility(fav ? View.VISIBLE : View.GONE);

        // 點空心 → 加入收藏
        h.ivFavorite.setOnClickListener(v -> {
            String k = keyOf(t);
            if (k != null) {
                favoriteIds.add(k);
                if (favoriteChangedListener != null) favoriteChangedListener.onChanged(t, true);
                sortIfNeeded();
                notifyDataSetChanged();
            }
        });

        // 點紅心 → 取消收藏
        h.ivAddFavorite.setOnClickListener(v -> {
            String k = keyOf(t);
            if (k != null) {
                favoriteIds.remove(k);
                if (favoriteChangedListener != null) favoriteChangedListener.onChanged(t, false);
                sortIfNeeded();
                notifyDataSetChanged();
            }
        });

        // 點整列
        h.itemView.setOnClickListener(v -> {
            if (itemClickListener != null) itemClickListener.onItemClick(t);
        });
    }

    @Override public int getItemCount() { return data.size(); }

    // --------- 中文隊名對照 ---------
    private static final HashMap<String, String> ZH_TEAM = new HashMap<>();
    static {
        ZH_TEAM.put("BOS", "塞爾提克");
        ZH_TEAM.put("BKN", "籃網");
        ZH_TEAM.put("NYK", "尼克");
        ZH_TEAM.put("PHI", "76人");
        ZH_TEAM.put("TOR", "暴龍");
        ZH_TEAM.put("CHI", "公牛");
        ZH_TEAM.put("CLE", "騎士");
        ZH_TEAM.put("DET", "活塞");
        ZH_TEAM.put("IND", "溜馬");
        ZH_TEAM.put("MIL", "公鹿");
        ZH_TEAM.put("ATL", "老鷹");
        ZH_TEAM.put("CHA", "黃蜂");
        ZH_TEAM.put("MIA", "熱火");
        ZH_TEAM.put("ORL", "魔術");
        ZH_TEAM.put("WAS", "巫師");
        ZH_TEAM.put("DEN", "金塊");
        ZH_TEAM.put("MIN", "灰狼");
        ZH_TEAM.put("OKC", "雷霆");
        ZH_TEAM.put("POR", "拓荒者");
        ZH_TEAM.put("UTA", "爵士");
        ZH_TEAM.put("GSW", "勇士");
        ZH_TEAM.put("LAC", "快艇");
        ZH_TEAM.put("LAL", "湖人");
        ZH_TEAM.put("PHX", "太陽");
        ZH_TEAM.put("SAC", "國王");
        ZH_TEAM.put("DAL", "獨行俠");
        ZH_TEAM.put("HOU", "火箭");
        ZH_TEAM.put("MEM", "灰熊");
        ZH_TEAM.put("NOP", "鵜鶘");
        ZH_TEAM.put("SAS", "馬刺");
    }

    // --------- 工具 ---------
    private static String zhNameFor(Team t) {
        String abbr = safe(t.getAbbreviation()).toUpperCase(Locale.US);
        String fallback = safe(t.getFull_name());
        String zh = ZH_TEAM.getOrDefault(abbr, fallback);
        return zh == null ? "" : zh;
    }

    private static String safe(String s) { return s == null ? "" : s.trim(); }

    private static String emptyToNull(String s) {
        return (s == null || s.trim().isEmpty()) ? null : s.trim();
    }

    private static String joinDot(String... parts) {
        List<String> out = new ArrayList<>();
        for (String p : parts) if (p != null && !p.trim().isEmpty()) out.add(p.trim());
        return android.text.TextUtils.join(" ・ ", out);
    }

    static class VH extends RecyclerView.ViewHolder {
        ImageView ivLogo;
        TextView tvName, tvSub;
        ImageView ivFavorite, ivAddFavorite; // 空心 / 紅心
        VH(@NonNull View itemView) {
            super(itemView);
            ivLogo       = itemView.findViewById(R.id.ivLogo);
            tvName       = itemView.findViewById(R.id.tvName);
            tvSub        = itemView.findViewById(R.id.tvSub);
            ivFavorite   = itemView.findViewById(R.id.ivFavorite);
            ivAddFavorite= itemView.findViewById(R.id.ivAddFavorite);
        }
    }
}