package com.example.myapplication;

import android.app.AlertDialog;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;

public class TacticsAdapter extends RecyclerView.Adapter<TacticsAdapter.ViewHolder> {
    private List<Tactic> tactics;
    private Context context;

    public TacticsAdapter(List<Tactic> tactics, Context context) {
        this.tactics = tactics;
        this.context = context;
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView title;
        public ViewHolder(View view) {
            super(view);
            title = view.findViewById(R.id.tacticTitle);
        }
    }

    @Override
    public TacticsAdapter.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.tactic_item, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(ViewHolder holder, int position) {
        Tactic tactic = tactics.get(position);
        holder.title.setText(tactic.getName());

        holder.itemView.setOnClickListener(v -> {
            new AlertDialog.Builder(context)
                    .setTitle(tactic.getName())
                    .setMessage("📋 描述:\n" + tactic.getDescription() +
                            "\n\n🎯 用途:\n" + tactic.getUsage())
                    .setPositiveButton("確定", null)
                    .show();
        });
    }

    @Override
    public int getItemCount() {
        return tactics.size();
    }
}
