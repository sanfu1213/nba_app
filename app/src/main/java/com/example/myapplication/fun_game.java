package com.example.myapplication;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.card.MaterialCardView;

public class fun_game extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.fun_game);

        View borderShoot = findViewById(R.id.borderShoot);
        MaterialCardView cardShoot = findViewById(R.id.cardShoot);
        View imgShoot = findViewById(R.id.imgShoot);
        View btnShoot = findViewById(R.id.btnShoot);

        View borderRunner = findViewById(R.id.borderRunner);
        MaterialCardView cardRunner = findViewById(R.id.cardRunner);
        View imgRunner = findViewById(R.id.imgRunner);
        View btnRunner = findViewById(R.id.btnRunner);

        ImageView home = findViewById(R.id.home);

        // 投籃小遊戲：整區可點
        setOpen(logo_game.class, borderShoot, cardShoot, imgShoot, btnShoot);

        // 運球闖關：整區可點
        setOpen(com.example.myapplication.minigames.runner.RunningGameActivity.class,
                borderRunner, cardRunner, imgRunner, btnRunner);

        // 回主頁
        home.setOnClickListener(v ->
                startActivity(new Intent(fun_game.this, MainActivity2.class)));
    }

    private void setOpen(Class<?> target, View... views) {
        View.OnClickListener l = v -> startActivity(new Intent(fun_game.this, target));
        for (View v : views) {
            if (v != null) v.setOnClickListener(l);
        }
    }
}