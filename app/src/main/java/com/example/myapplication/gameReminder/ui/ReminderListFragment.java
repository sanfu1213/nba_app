package com.example.myapplication.gameReminder.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.myapplication.R;
import com.example.myapplication.gameReminder.data.AppDatabase;
import com.example.myapplication.gameReminder.data.ReminderEntity;

import java.util.List;

public class ReminderListFragment extends Fragment {

    private RecyclerView recyclerView;
    private ReminderAdapter adapter;

    public ReminderListFragment() {}

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_reminder_list, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view,
                              @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        recyclerView = view.findViewById(R.id.reminderRecyclerView);
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        TextView textEmpty = view.findViewById(R.id.textEmpty);

        new Thread(() -> {
            AppDatabase db = AppDatabase.getInstance(requireContext());
            List<ReminderEntity> reminders = db.reminderDao().getAll();

            requireActivity().runOnUiThread(() -> {
                if (reminders.isEmpty()) {
                    textEmpty.setVisibility(View.VISIBLE);
                    recyclerView.setVisibility(View.GONE);
                } else {
                    adapter = new ReminderAdapter(requireContext(), reminders, db.reminderDao());
                    recyclerView.setAdapter(adapter);
                    textEmpty.setVisibility(View.GONE);
                    recyclerView.setVisibility(View.VISIBLE);
                }
            });
        }).start();
    }

}
