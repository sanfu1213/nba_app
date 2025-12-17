package com.example.myapplication;

import android.content.Intent;
import android.os.Bundle;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.card.MaterialCardView;

public class MainActivity2 extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main2);

        // 使用 MaterialCardView 對應新版 XML
        MaterialCardView btnPlayerSearch   = findViewById(R.id.btn_player_search);
        MaterialCardView btnTeamSearch     = findViewById(R.id.btn_team_search);
        MaterialCardView btnBasketballTips = findViewById(R.id.btn_basketball_tips);
        MaterialCardView btnGameReminder   = findViewById(R.id.btn_game_reminder);
        MaterialCardView btnLogoGame       = findViewById(R.id.btn_logo_game);
        MaterialCardView btnTacticsBoard   = findViewById(R.id.btn_tactics_board);

        // 球員查詢
        btnPlayerSearch.setOnClickListener(v ->
                startActivity(new Intent(MainActivity2.this, player_search.class)));

        // 球隊查詢
        btnTeamSearch.setOnClickListener(v ->
                startActivity(new Intent(MainActivity2.this, team_search.class)));

        // 即時賽程
        btnBasketballTips.setOnClickListener(v ->
                startActivity(new Intent(MainActivity2.this, game_schedule.class)));

        // 球賽提醒
        btnGameReminder.setOnClickListener(v ->
                startActivity(new Intent(MainActivity2.this, game_reminder.class)));

        // 籃球小遊戲（連到 fun_game）
        btnLogoGame.setOnClickListener(v ->
                startActivity(new Intent(MainActivity2.this, fun_game.class)));

        // 戰術模擬
        btnTacticsBoard.setOnClickListener(v ->
                startActivity(new Intent(MainActivity2.this, tactics_board.class)));
    }
}