package com.example.myapplication.playerSearch;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.example.myapplication.R;
import com.example.myapplication.teamSearch.ImageLoader;
import java.util.*;

public class PlayerAdapter extends RecyclerView.Adapter<PlayerAdapter.VH> {

    // 你的版型：ivAddFavorite = 紅心、ivFavorite = 空心
    private static final boolean RED_HEART_IS_IV_ADD = true;

    public interface OnItemClickListener { void onItemClick(Player player); }
    private OnItemClickListener itemClickListener;
    public void setOnItemClickListener(OnItemClickListener l) { this.itemClickListener = l; }

    public interface OnFavoriteChangedListener { void onChanged(Player player, boolean isFavorite); }
    private OnFavoriteChangedListener favoriteChangedListener;
    public void setOnFavoriteChangedListener(OnFavoriteChangedListener l) { this.favoriteChangedListener = l; }

    private final List<Player> data = new ArrayList<>();
    private final Set<String> favoriteIds    = new HashSet<>(); // 紅心層
    private final Set<String> starDefaultIds = new HashSet<>(); // 預設明星層
    private boolean pinFavoritesFirst = true;

    public void setPinFavoritesFirst(boolean enable) { this.pinFavoritesFirst = enable; sortIfNeeded(); notifyDataSetChanged(); }
    public void setFavoriteIds(Set<String> ids) { favoriteIds.clear(); if (ids!=null) favoriteIds.addAll(ids); sortIfNeeded(); notifyDataSetChanged(); }
    public void setStarDefaultIds(Set<String> ids){ starDefaultIds.clear(); if (ids!=null) starDefaultIds.addAll(ids); sortIfNeeded(); notifyDataSetChanged(); }

    private void setFavoriteInternal(Player p, boolean isFav) {
        String key = keyOf(p); if (key == null) return;
        if (isFav) { favoriteIds.add(key); starDefaultIds.remove(key); }
        else       { favoriteIds.remove(key); /* 回到 star 層由外部決定是否加入 */ }
        if (favoriteChangedListener != null) favoriteChangedListener.onChanged(p, isFav);
    }

    public void setData(List<Player> list) { data.clear(); if (list!=null) data.addAll(list); sortIfNeeded(); notifyDataSetChanged(); }

    private void sortIfNeeded() {
        if (!pinFavoritesFirst && starDefaultIds.isEmpty()) return;
        Collections.sort(data, (a,b)->{
            int ra = tierRank(a), rb = tierRank(b);
            if (ra!=rb) return Integer.compare(ra, rb); // 0=紅心,1=star,2=other
            String ta = safe(a.getTeam_abbr()), tb = safe(b.getTeam_abbr());
            int c = ta.compareToIgnoreCase(tb); if (c!=0) return c;
            return safe(a.getFull_name()).compareToIgnoreCase(safe(b.getFull_name()));
        });
    }

    private int tierRank(Player p){ String k=keyOf(p); if(k==null) return 2; if(favoriteIds.contains(k)) return 0; if(starDefaultIds.contains(k)) return 1; return 2; }
    private boolean isFavorite(Player p){ String k=keyOf(p); return k!=null && favoriteIds.contains(k); }
    private String keyOf(Player p){ if(p==null) return null; String id=p.getId(); return (id!=null && !id.trim().isEmpty())? id.trim(): null; }

    @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType){
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_player, parent, false);
        return new VH(v);
    }

    @Override public void onBindViewHolder(@NonNull VH h, int position){
        Player p = data.get(position);

        h.tvName.setText(safe(p.getFull_name()));
        String abbr = safe(p.getTeam_abbr()).toUpperCase();
        String pos  = safe(p.getPosition());
        Boolean act = (p.getIs_active() != null) ? p.getIs_active() : p.getActive();
        h.tvSub.setText(abbr + " • " + pos + " • " + ((act!=null && act) ? "Active" : "Inactive"));

        String primary = nzOrNull(p.getPhoto_url());
        String pid = nzOrNull(p.getId());
        String fallback = (pid!=null)? "https://cdn.nba.com/headshots/nba/latest/1040x760/"+pid+".png": null;
        if(primary==null && fallback==null) h.ivPhoto.setImageResource(R.drawable.ic_person_placeholder);
        else ImageLoader.loadWithFallback(h.ivPhoto, primary, fallback, R.drawable.ic_person_placeholder);

        // 先清殘留
        h.ivFavorite.setOnClickListener(null);
        h.ivAddFavorite.setOnClickListener(null);
        h.ivFavorite.setVisibility(View.GONE);     // 空心
        h.ivAddFavorite.setVisibility(View.GONE);  // 紅心

        boolean fav = isFavorite(p);

        // 規則：在 favoriteIds 中 → 顯示紅心；否則顯示空心
        if (RED_HEART_IS_IV_ADD) {
            h.ivAddFavorite.setVisibility(fav ? View.VISIBLE : View.GONE); // 紅心
            h.ivFavorite.setVisibility(fav ? View.GONE : View.VISIBLE);    // 空心
        } else {
            h.ivFavorite.setVisibility(fav ? View.VISIBLE : View.GONE);    // 紅心
            h.ivAddFavorite.setVisibility(fav ? View.GONE : View.VISIBLE); // 空心
        }

        // 點空心 → 收藏
        View emptyIcon = RED_HEART_IS_IV_ADD ? h.ivFavorite : h.ivAddFavorite;
        emptyIcon.setOnClickListener(v -> {
            setFavoriteInternal(p, true);
            notifyDataSetChanged();
        });

        // 點紅心 → 取消
        View redIcon   = RED_HEART_IS_IV_ADD ? h.ivAddFavorite : h.ivFavorite;
        redIcon.setOnClickListener(v -> {
            setFavoriteInternal(p, false);
            notifyDataSetChanged();
        });

        if (itemClickListener != null) h.itemView.setOnClickListener(v -> itemClickListener.onItemClick(p));
        else h.itemView.setOnClickListener(null);
    }

    @Override public int getItemCount(){ return data.size(); }

    static class VH extends RecyclerView.ViewHolder{
        ImageView ivPhoto; TextView tvName, tvSub;
        ImageView ivFavorite, ivAddFavorite; // ivFavorite=空心、ivAddFavorite=紅心
        VH(@NonNull View itemView){
            super(itemView);
            ivPhoto = itemView.findViewById(R.id.ivPhoto);
            tvName  = itemView.findViewById(R.id.tvName);
            tvSub   = itemView.findViewById(R.id.tvSub);
            ivFavorite    = itemView.findViewById(R.id.ivFavorite);
            ivAddFavorite = itemView.findViewById(R.id.ivAddFavorite);
        }
    }

    private static String safe(String s){ return s==null? "": s; }
    private static String nzOrNull(String s){ return (s==null || s.trim().isEmpty())? null: s.trim(); }
}