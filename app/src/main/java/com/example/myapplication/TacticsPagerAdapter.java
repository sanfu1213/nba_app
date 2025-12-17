package com.example.myapplication;

import android.content.Intent;                      // ← 新增
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

public class TacticsPagerAdapter extends RecyclerView.Adapter<TacticsPagerAdapter.PageVH> {

    private final List<Tactic> allTactics;    // 全部戰術
    private final List<List<Tactic>> pages;   // 每頁 3 筆
    private final ViewGroup parentForContext; // 取用 Context (from onCreateViewHolder)

    public TacticsPagerAdapter(List<Tactic> tactics) {
        this.allTactics = tactics != null ? tactics : new ArrayList<>();
        this.pages = chunkByThree(this.allTactics);
        this.parentForContext = null; // 會在 onCreateViewHolder 補
    }

    private List<List<Tactic>> chunkByThree(List<Tactic> src) {
        List<List<Tactic>> out = new ArrayList<>();
        for (int i = 0; i < src.size(); i += 3) {
            int end = Math.min(i + 3, src.size());
            out.add(new ArrayList<>(src.subList(i, end)));
        }
        if (out.isEmpty()) out.add(new ArrayList<>()); // 至少一頁，避免空陣列
        return out;
    }

    @NonNull
    @Override
    public PageVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.tactics_page_three_buttons, parent, false);
        return new PageVH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull PageVH holder, int position) {
        List<Tactic> pageData = pages.get(position);

        bindButton(holder.top, pageData, 0);
        bindButton(holder.mid, pageData, 1);
        bindButton(holder.bottom, pageData, 2);
    }

    private void bindButton(MaterialButton btn, List<Tactic> pageData, int idx) {
        if (idx < pageData.size()) {
            Tactic t = pageData.get(idx);
            btn.setVisibility(View.VISIBLE);
            btn.setText(t.getName());

            btn.setOnClickListener(v ->
                    new AlertDialog.Builder(v.getContext())
                            .setTitle(t.getName())
                            .setMessage("📋 描述：\n" + t.getDescription() +
                                    "\n\n🎯 用途：\n" + t.getUsage())
                            .setPositiveButton("套用戰術", (dialog, which) -> {

                                Intent intent = new Intent(v.getContext(), tactics_board.class);

                                String rawName = t.getName();

                                //  只有箱型一人盯防會轉成 boxandone
                                if (rawName.equals("箱型一人盯防")) {
                                    intent.putExtra("EXTRA_TACTIC_NAME", "boxandone");
                                } else {
                                    intent.putExtra("EXTRA_TACTIC_NAME", rawName);
                                }

                                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                                v.getContext().startActivity(intent);
                            })
                            .setNegativeButton("關閉", null)
                            .show()
            );

        } else {
            btn.setVisibility(View.GONE);
        }
    }


    @Override
    public int getItemCount() {
        return pages.size();
    }

    static class PageVH extends RecyclerView.ViewHolder {
        MaterialButton top, mid, bottom;
        PageVH(@NonNull View itemView) {
            super(itemView);
            top = itemView.findViewById(R.id.tacticBtnTop);
            mid = itemView.findViewById(R.id.tacticBtnMid);
            bottom = itemView.findViewById(R.id.tacticBtnBottom);
        }
    }
}
