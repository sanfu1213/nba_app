package com.example.myapplication.gameReminder.ui;

import android.content.Intent;
import android.os.Bundle;
import android.widget.ImageView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.FragmentTransaction;

import com.example.myapplication.MainActivity;
import com.example.myapplication.MainActivity2;
import com.example.myapplication.game_reminder;
import com.example.myapplication.R;


public class ReminderListActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_reminder_list);

        // 顯示 Fragment
        FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
        transaction.replace(R.id.reminder_fragment_container, new ReminderListFragment());
        transaction.commit();

        ImageView back = findViewById(R.id.返回);
        ImageView home = findViewById(R.id.home);

        back.setOnClickListener(v -> startActivity(new Intent(this, game_reminder.class)));
        home.setOnClickListener(v -> startActivity(new Intent(this, MainActivity2.class)));
    }
}
