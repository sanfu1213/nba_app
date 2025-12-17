package com.example.myapplication;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import java.util.concurrent.atomic.AtomicBoolean;

public class MainActivity extends AppCompatActivity {

    // 同一個 app 行程只顯示一次提示
    private static final AtomicBoolean TOASTED_ONCE = new AtomicBoolean(false);

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // 你已改為 assets 離線圖檔，不再預載或連網


        TextView startBtn = findViewById(R.id.startButton);
        if (startBtn != null) {
            startBtn.setOnClickListener(v ->
                    startActivity(new Intent(MainActivity.this, MainActivity2.class)));
        }
    }

    private void maybeToastOnce() {
        if (TOASTED_ONCE.compareAndSet(false, true)) {
            Toast.makeText(this, "隊徽離線快取已就緒", Toast.LENGTH_SHORT).show();
        }
    }
}