package com.example.myapplication.minigames.runner;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.myapplication.R;

public class RunningGameActivity extends AppCompatActivity {

    private RunnerGameView gameView;
    private LinearLayout host;
    private TextView tvPause, tvResult, tvBest, tvRestart, tvQuit;

    // 開始遮罩＋倒數
    private View startOverlay;
    private TextView tvCountdown;
    private TextView tvStart;

    private int bestScore = 0;

    // 倒數相關
    private int countdownValue = 3;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable countdownRunnable = new Runnable() {
        @Override
        public void run() {
            countdownValue--;
            if (countdownValue > 0) {
                tvCountdown.setText(String.valueOf(countdownValue));
                handler.postDelayed(this, 1000);
            } else {
                // 顯示 GO!
                tvCountdown.setText("GO!");
                handler.postDelayed(() -> {
                    // 關掉開始遮罩，正式開始遊戲
                    startOverlay.setVisibility(View.GONE);
                    tvCountdown.setVisibility(View.GONE);
                    tvStart.setVisibility(View.VISIBLE); // 下次要用時再顯示

                    // 開始遊戲
                    gameView.startGame();
                    tvPause.setText("暫停");
                }, 500);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_running_game);

        gameView   = findViewById(R.id.gameView);
        host       = findViewById(R.id.host);
        tvPause    = findViewById(R.id.tvPause);
        tvResult   = findViewById(R.id.tvResult);
        tvBest     = findViewById(R.id.tvBest);
        tvRestart  = findViewById(R.id.tvRestart);
        tvQuit     = findViewById(R.id.tvQuit);

        // 開始遮罩 + 倒數
        startOverlay = findViewById(R.id.startOverlay);
        tvCountdown  = findViewById(R.id.tvCountdown);
        tvStart      = findViewById(R.id.tvStart);

        // 一進來：顯示開始遮罩，遊戲先不要跑
        startOverlay.setVisibility(View.VISIBLE);
        tvCountdown.setVisibility(View.GONE);
        tvStart.setVisibility(View.VISIBLE);
        tvPause.setText("暫停");   // 文字先設好，但沒開始前不要按

        // 開始按鈕：按下後跑 3→2→1→GO
        tvStart.setOnClickListener(v -> startCountdown());

        // 遊戲結束 callback
        gameView.setGameOverListener(score -> {
            if (score > bestScore) bestScore = score;
            tvResult.setText("分數：" + score);
            tvBest.setText("最佳紀錄：" + bestScore);

            host.setVisibility(View.VISIBLE);
            tvPause.setText("暫停");
        });

        tvPause.setOnClickListener(v -> {
            // 若結算面板或開始遮罩存在，就不要處理暫停
            if (host.getVisibility() == View.VISIBLE) return;
            if (startOverlay.getVisibility() == View.VISIBLE) return;

            if (tvPause.getText().equals("暫停")) {
                gameView.pause();
                tvPause.setText("繼續");
            } else {
                gameView.resume();
                tvPause.setText("暫停");
            }
        });

        tvRestart.setOnClickListener(v -> {
            host.setVisibility(View.GONE);

            // 重新開始也走「開始＋倒數」流程
            handler.removeCallbacks(countdownRunnable);
            startOverlay.setVisibility(View.VISIBLE);
            tvStart.setVisibility(View.VISIBLE);
            tvCountdown.setVisibility(View.GONE);
            tvPause.setText("暫停");
        });

        tvQuit.setOnClickListener(v -> finish());

        // 原本這行移除：不在 onCreate 就直接開始，改由倒數結束後 startGame()
        // gameView.startGame();
    }

    private void startCountdown() {
        // 每次重新開始倒數前先清掉舊的 runnable
        handler.removeCallbacks(countdownRunnable);

        tvStart.setVisibility(View.GONE);
        tvCountdown.setVisibility(View.VISIBLE);

        countdownValue = 3;
        tvCountdown.setText(String.valueOf(countdownValue));

        handler.postDelayed(countdownRunnable, 1000);
    }

    @Override
    protected void onPause() {
        super.onPause();
        // 若遊戲正在進行且沒有遮罩，離開畫面時暫停一下
        if (startOverlay.getVisibility() != View.VISIBLE &&
                host.getVisibility() != View.VISIBLE) {
            gameView.pause();
            tvPause.setText("繼續");
        }
        handler.removeCallbacks(countdownRunnable);
    }
}
