package com.example.myapplication;

import android.animation.TimeInterpolator;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.*;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewTreeObserver;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.view.ViewGroup;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public class logo_game extends AppCompatActivity {

    private static final String PREF_NAME = "logo_game_stats";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_logo_game);

        // 監看從多工畫面被劃掉（Swipe away）→ 清空本地紀錄
        startService(new Intent(this, TaskRemovalWatcher.class));

        FrameLayout host = findViewById(R.id.gameHost);
        final BasketballView gameView = new BasketballView(this);
        host.addView(gameView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        gameView.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            @Override public void onGlobalLayout() {
                gameView.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                gameView.initIfNeeded();
            }
        });
    }

    // ========================= 投籃遊戲 =========================
    public static class BasketballView extends View {
        // ===== 背景（藍天白雲 + 看台 + 觀眾）=====
        private final Paint skyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cloudPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint standPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint seatPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint audiencePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint facePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint phonePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint crowdFlashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Shader skyShader;

        // 畫筆
        private final Paint ballPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint boardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint boardLine = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint hudPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint confettiPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        // ===== UI：開始／再玩一次／歷史鈕／暫停與暫停覆蓋層按鈕 =====
        private final Paint btnPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint btnTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF startBtnRect = new RectF();

        // 結算按鈕
        private final RectF replayBtnRect = new RectF();
        private final RectF historyBtnRect = new RectF();

        // 暫停（右上小鈕）與暫停覆蓋層三顆：重新開始、繼續遊戲、歷史戰績（垂直排列）
        private final RectF pauseBtnRect = new RectF();         // HUD 右上暫停小鈕
        private final RectF restartBtnRect = new RectF();       // 暫停覆蓋層：重新開始（此局不算）
        private final RectF resumeBtnRect = new RectF();        // 暫停覆蓋層：繼續遊戲
        private final RectF pauseHistoryBtnRect = new RectF();  // 暫停覆蓋層：歷史/返回
        private boolean showHistory = false; // 覆蓋層是否顯示歷史

        private long countdownStartNs = 0L;
        private static final long COUNTDOWN_MILLIS = 3_000;

        // ===== 遊戲階段 =====
        private enum Phase { WAITING_START, COUNTDOWN, PLAYING, PAUSED, GAME_OVER }
        private Phase phase = Phase.WAITING_START;

        // 籃框視覺
        private final RectF rimRect = new RectF();
        private float rimX, rimY, rimW, rimH;
        private float scoreLineY;
        private float rimLeftX, rimRightX;

        // 籃板（邏輯基準尺寸；實畫時會用 scale 放大）
        private float boardW, boardH;

        // 場景/物理
        private int W, H;
        private float floorY;
        private float ballX, ballY, ballR;
        private float prevBallY, prevBallX;
        private float vx, vy;
        private float gravity = 2100f, bounceK = 0.55f, airFriction = 0.998f;

        // 框移動
        private int rimDir = 1;

        // 投球狀態
        private enum State { IDLE, AIMING, FLYING }
        private State state = State.IDLE;
        private long lastNs = 0L;
        private float timeSec = 0f;

        // ===== 計分與統計 =====
        private int score = 0;
        private int high = 0;                 // 歷史最高分（持久化）
        private int combo = 0, bestCombo = 0; // 最佳連續（持久化）
        private int attempts = 0;
        private float comboFlash = 0f;
        private static final float COMBO_FLASH_MAX = 0.8f;
        private static final long GAME_MILLIS = 30_000;
        private long gameStartNs = 0L;
        private boolean gameOver = false, attemptScored = false;

        // 暫停時間凍結
        private long pausedAtNs = 0L;
        private long pauseRemainMsCached = 0L;

        // 歷史戰績（只存最近 50 筆；持久化）
        private static final int HISTORY_MAX = 50;
        private final List<RunRecord> history = new ArrayList<>();
        // 結束後待決定是否寫入的本局成績（按「再玩一次」才計入）
        private RunRecord pendingRecord = null;

        // 觸控
        private float touchDownX, touchDownY; private long touchDownT;
        private final float touchSlop;

        // 彩帶
        private final Random rnd = new Random();
        private final List<Confetti> confettis = new ArrayList<>();
        private final TimeInterpolator easeOut = new DecelerateInterpolator();

        // 觀眾
        private final List<Person> crowd = new ArrayList<>();
        private float standTop, standBottom;
        private float cheerTimer = 0f;
        private static final float CHEER_DURATION = 1.2f;

        private final int[] SHIRT_PALETTE = new int[]{
                Color.parseColor("#3A6EA5"),
                Color.parseColor("#2D9CDB"),
                Color.parseColor("#5DA399"),
                Color.parseColor("#E3B23C"),
                Color.parseColor("#C8553D"),
                Color.parseColor("#B497D6"),
                Color.parseColor("#4CAF50"),
                Color.parseColor("#F2994A")
        };

        // ===== 歷史清單捲動狀態 =====
        private float histScroll = 0f;
        private float histMaxScroll = 0f;
        private float histTouchY = 0f;
        private boolean histDragging = false;

        private static float clamp(float v, float min, float max) {
            return Math.max(min, Math.min(max, v));
        }


        // ===== 本地持久化 =====
        private SharedPreferences prefs;
        private static final String KEY_HIGH = "highScore";
        private static final String KEY_BEST_COMBO = "bestCombo";
        private static final String KEY_HISTORY = "historyJson";

        public BasketballView(Context ctx) {
            super(ctx);
            // 元件顏色
            ballPaint.setColor(Color.parseColor("#FF6F00"));
            rimPaint.setColor(Color.parseColor("#FF3D00"));
            boardPaint.setColor(Color.WHITE);

            boardLine.setColor(Color.LTGRAY);
            boardLine.setStyle(Paint.Style.STROKE);
            boardLine.setStrokeWidth(6f);

            linePaint.setColor(Color.BLACK);
            linePaint.setStrokeWidth(4f);
            linePaint.setStyle(Paint.Style.STROKE);

            // 左上 HUD → 黑字
            textPaint.setColor(Color.BLACK);
            textPaint.setTextSize(48f);
            textPaint.setTypeface(Typeface.create(Typeface.DEFAULT_BOLD, Typeface.BOLD));

            // 右上時間 → 白字
            hudPaint.setColor(Color.WHITE);
            hudPaint.setTextSize(60f);
            hudPaint.setTypeface(Typeface.create(Typeface.DEFAULT_BOLD, Typeface.BOLD));

            confettiPaint.setStyle(Paint.Style.FILL);

            // 背景與看台
            cloudPaint.setColor(Color.WHITE);
            cloudPaint.setAlpha(235);
            standPaint.setColor(Color.parseColor("#141922"));
            seatPaint.setColor(Color.parseColor("#0F131A"));
            audiencePaint.setStyle(Paint.Style.FILL);
            facePaint.setColor(Color.BLACK);
            phonePaint.setColor(Color.WHITE);
            crowdFlashPaint.setColor(Color.WHITE);
            crowdFlashPaint.setAlpha(0);

            // 按鈕樣式
            btnPaint.setColor(Color.parseColor("#222632"));
            btnPaint.setAlpha(230);
            btnTextPaint.setColor(Color.WHITE);
            btnTextPaint.setTextSize(64f);
            btnTextPaint.setTypeface(Typeface.create(Typeface.DEFAULT_BOLD, Typeface.BOLD));

            touchSlop = ViewConfiguration.get(ctx).getScaledTouchSlop();

            // SharedPreferences
            prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        }

        public void initIfNeeded() {
            if (W > 0) return;
            W = getWidth(); H = getHeight();

            // 尺寸基準
            ballR = W * 0.06f;
            floorY = H * 0.94f;

            // 基準籃板尺寸（實畫會再 scale）
            boardW = W * 0.30f;
            boardH = H * 0.10f;

            rimW = W * 0.35f;
            rimH = H * 0.035f;
            rimX = (W - rimW) / 2f;
            rimY = H * 0.30f;

            // 判定線
            scoreLineY = rimY + rimH * 0.9f;
            rimLeftX  = rimX;
            rimRightX = rimX + rimW;

            // 天空漸層
            skyShader = new LinearGradient(
                    0, 0, 0, H * 0.55f,
                    new int[]{ Color.parseColor("#8ED6FF"), Color.parseColor("#EAF6FF") },
                    new float[]{ 0f, 1f },
                    Shader.TileMode.CLAMP
            );
            skyPaint.setShader(skyShader);

            // 看台上下界
            standTop = rimY + rimH * 1.2f;
            standBottom = floorY - ballR * 2.2f;

            // 開始鈕
            float bw = W * 0.56f, bh = H * 0.11f;
            float btnTop = rimY + rimH + H*0.10f;
            startBtnRect.set((W - bw)/2f, btnTop, (W + bw)/2f, btnTop + bh);

            // 結算鈕
            float rbh = H * 0.10f;
            float rTop = H * 0.68f;
            float wSingle = W * 0.86f;
            replayBtnRect.set((W - wSingle)/2f, rTop, (W + wSingle)/2f, rTop + rbh);

            float hbh = H * 0.10f;
            float hTop = rTop + rbh + H * 0.012f;
            historyBtnRect.set((W - wSingle)/2f, hTop, (W + wSingle)/2f, hTop + hbh);

            // 暫停按鈕（右上）
            float pbSize = Math.min(W, H) * 0.08f;
            float pbMargin = Math.min(W, H) * 0.02f;
            pauseBtnRect.set(W - pbMargin - pbSize, pbMargin, W - pbMargin, pbMargin + pbSize);

            // 暫停覆蓋層
            float pBw = W * 0.86f;
            float pBh = H * 0.10f;
            float pGap = H * 0.012f;
            float pTop = H * 0.52f; // 稍微靠下
            float left = (W - pBw) / 2f;

            // 由上往下：重新開始、繼續遊戲、歷史戰績、離開遊戲
            restartBtnRect.set(left, pTop, left + pBw, pTop + pBh);
            resumeBtnRect.set(left, restartBtnRect.bottom + pGap, left + pBw, restartBtnRect.bottom + pGap + pBh);
            pauseHistoryBtnRect.set(left, resumeBtnRect.bottom + pGap, left + pBw, resumeBtnRect.bottom + pGap + pBh);

            buildCrowd();
            resetForNewSession();

            // 讀取持久化資料
            loadStatsFromPrefs();

            resumeLoop();
        }

        // 產生觀眾
        private void buildCrowd() {
            crowd.clear();
            if (standBottom <= standTop) return;

            int rows = 7;
            int cols = Math.max(24, (int)(W / (ballR * 1.1f)));
            float rowGap = (standBottom - standTop) / (rows + 1f);

            for (int r = 0; r < rows; r++) {
                float baseY = standTop + (r + 1) * rowGap;
                for (int c = 0; c < cols; c++) {
                    float x = (c + 0.5f) * (W * 1f / cols);

                    float headR = ballR * (0.20f + 0.02f * r);
                    float shoulderW = headR * 3.0f;
                    float shoulderH = headR * 1.2f;

                    float phase = rnd.nextFloat() * (float)Math.PI * 2f;
                    float bobAmp = headR * 0.12f;
                    float bobFreq = 0.8f + rnd.nextFloat() * 0.6f;

                    int shirt = SHIRT_PALETTE[rnd.nextInt(SHIRT_PALETTE.length)];
                    float h = 20f + rnd.nextFloat() * 40f;
                    float s = 0.18f + rnd.nextFloat() * 0.12f;
                    float v = 0.80f + rnd.nextFloat() * 0.12f;
                    int skin = Color.HSVToColor(new float[]{h, s, v});

                    boolean hasPhone = rnd.nextFloat() < (0.16f + r * 0.02f);
                    boolean naturalWave = rnd.nextFloat() < 0.08f;

                    Person p = new Person();
                    p.x = x + (rnd.nextFloat() - 0.5f) * headR * 0.6f;
                    p.baseY = baseY + (rnd.nextFloat() - 0.5f) * headR * 0.3f;
                    p.headR = headR;
                    p.shoulderW = shoulderW;
                    p.shoulderH = shoulderH;
                    p.shirtColor = shirt;
                    p.skinColor = skin;
                    p.phase = phase;
                    p.bobAmp = bobAmp;
                    p.bobFreq = bobFreq;
                    p.hasPhone = hasPhone;
                    p.naturalWave = naturalWave;
                    p.rowIndex = r;

                    p.eyeOffsetX = headR * 0.35f;
                    p.eyeOffsetY = headR * -0.1f;
                    p.eyeR = Math.max(1.2f, headR * 0.08f);
                    p.mouthW = headR * 0.8f;
                    p.mouthH = headR * 0.35f;
                    p.mouthYOffset = headR * 0.25f;
                    crowd.add(p);
                }
            }
        }

        // ===== 階段控制 =====
        private void resetForNewSession() {
            score = 0; combo = 0; /*bestCombo 保留*/ attempts = 0;
            gameOver = false;
            cheerTimer = 0f;
            state = State.IDLE;
            attemptScored = false;
            showHistory = false;
            pendingRecord = null;
            resetBall();
            phase = Phase.WAITING_START;
        }

        private void startCountdown() {
            phase = Phase.COUNTDOWN;
            countdownStartNs = System.nanoTime();
            state = State.IDLE;
            resetBall();
        }

        private void beginPlayNow(long nowNs) {
            phase = Phase.PLAYING;
            gameStartNs = nowNs;
            gameOver = false;
            showHistory = false;
            state = State.IDLE;
            resetBall();
        }

        private void endGame() {
            gameOver = true;
            phase = Phase.GAME_OVER;
            state = State.IDLE;

            // 不立即寫入歷史；先暫存，等結算點「再玩一次」才計入
            RunRecord r = new RunRecord();
            r.timeMs = System.currentTimeMillis();
            r.score = score;
            r.attempts = attempts;
            r.acc = (attempts > 0) ? (score * 100f / attempts) : 0f;
            r.bestCombo = Math.max(bestCombo, combo);
            pendingRecord = r;
        }

        private void resetBall() {
            ballX = W * 0.5f;
            ballY = floorY - ballR;
            prevBallX = ballX; prevBallY = ballY;
            vx = vy = 0f;
        }

        private void resumeLoop() { lastNs = System.nanoTime(); postInvalidateOnAnimation(); }

        private long getRemainingMs(long nowNs) {
            long usedMs = (nowNs - gameStartNs) / 1_000_000;
            long remain = GAME_MILLIS - usedMs;
            return Math.max(0, remain);
        }

        private void enterPause(long nowNs) {
            if (phase != Phase.PLAYING) return;
            phase = Phase.PAUSED;
            pausedAtNs = nowNs;
            pauseRemainMsCached = getRemainingMs(nowNs);
            state = State.IDLE;
        }

        private void exitPause(long nowNs) {
            if (phase != Phase.PAUSED) return;
            gameStartNs = nowNs - (GAME_MILLIS - pauseRemainMsCached) * 1_000_000L;
            phase = Phase.PLAYING;
            pausedAtNs = 0L;
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            long now = System.nanoTime();
            float dt = (lastNs == 0L) ? 0 : (now - lastNs) / 1_000_000_000f;
            lastNs = now;
            timeSec += dt;

            long remainMs = 0;
            if (phase == Phase.PLAYING) {
                remainMs = getRemainingMs(now);
                if (remainMs <= 0) { remainMs = 0; endGame(); }
            } else if (phase == Phase.PAUSED) {
                remainMs = pauseRemainMsCached;
            }

            if (phase == Phase.PLAYING) { updateRim(dt); updateBall(dt); }

            updateConfetti(dt);
            if (comboFlash > 0) comboFlash -= dt;
            if (cheerTimer > 0f && phase == Phase.PLAYING) cheerTimer = Math.max(0f, cheerTimer - dt);

            if (phase == Phase.COUNTDOWN) {
                long passed = (now - countdownStartNs) / 1_000_000;
                long left = Math.max(0, COUNTDOWN_MILLIS - passed);
                if (left == 0) beginPlayNow(now);
            }

            // 背景
            drawBackground(c);

            // ======= 籃板 + 籃框（籃框在籃板正中間；只放大籃板） =======
            float hoopCX = rimX + rimW / 2f;
            float hoopCY = rimY + rimH / 2f;

            // 視覺放大倍率（只影響籃板）
            final float BOARD_SCALE = 1.35f;            // 想更大可調
            float bw = boardW * BOARD_SCALE;            // 放大後寬
            float bh = boardH * BOARD_SCALE * 0.85f;    // 高度縮小 15%

            // 以「球框中心」對齊放大的籃板中心
            float boardX = hoopCX - bw * 0.5f;
            float boardY = hoopCY - bh * 0.5f;

            RectF boardRect = new RectF(boardX, boardY, boardX + bw, boardY + bh);
            c.drawRoundRect(boardRect, 12f, 12f, boardPaint);
            c.drawRoundRect(boardRect, 12f, 12f, boardLine);

            // 射框（上下扁、左右寬）
            float innerW = boardW * 0.50f;  // 原 0.35f → 加寬
            float innerH = boardH * 0.35f;  // 原 0.50f → 變扁
            c.drawRect(
                    boardX + bw * 0.5f - innerW / 2f,
                    boardY + bh * 0.48f - innerH / 2f,
                    boardX + bw * 0.5f + innerW / 2f,
                    boardY + bh * 0.48f + innerH / 2f,
                    boardLine
            );

            float rimOffsetY = H * 0.045f;   // 控制紅線往下距離
            float rimThinH   = rimH * 0.6f;  // 保持細線厚度
            rimRect.set(rimX, rimY + rimOffsetY, rimX + rimW, rimY + rimThinH + rimOffsetY);
            c.drawRoundRect(rimRect, rimThinH / 2f, rimThinH / 2f, rimPaint);

            // 命中判定線同步紅線下移
            scoreLineY = rimY + rimThinH * 0.9f + rimOffsetY;

            // 地板
            Paint floor = new Paint(Paint.ANTI_ALIAS_FLAG);
            floor.setColor(Color.parseColor("#0B0D12"));
            c.drawRect(0, floorY + ballR, W, H, floor);

            // 籃球
            c.drawCircle(ballX, ballY, ballR, ballPaint);
            drawBasketballLines(c);

            // 左上 HUD（分數/最佳連續/命中率）
            c.drawText("分數：" + score, 24, 120, textPaint);
            c.drawText("最佳連續進球：" + Math.max(bestCombo, combo), 24, 180, textPaint);
            String fgZh = "命中率：" + String.format(Locale.getDefault(), "%.0f", getAccuracyPercent()) + "%  （" +
                    score + "/" + Math.max(0, attempts) + "）";
            c.drawText(fgZh, 24, 240, textPaint);

            // 右上時間（避免與暫停按鈕重疊）
            if (phase == Phase.PLAYING || phase == Phase.PAUSED) {
                String timeStr = String.format(Locale.getDefault(), "TIME %02d",
                        Math.max(0, (int)Math.ceil(remainMs / 1000f)));
                float tw = hudPaint.measureText(timeStr);

                float safeRight = W - 24f;
                if (phase == Phase.PLAYING) {
                    // 預留與暫停鍵的安全間距（可調整 12f~20f）
                    safeRight = Math.min(safeRight, pauseBtnRect.left - 16f);
                }

                float tx = Math.max(24f, safeRight - tw);
                c.drawText(timeStr, tx, 88, hudPaint);
            }


            // ★★ PLAYING 時顯示暫停按鈕（右上） ★★
            if (phase == Phase.PLAYING) {
                drawPauseHudButton(c);
            }

            if (combo >= 2 && comboFlash > 0 && phase == Phase.PLAYING) {
                String s = "COMBO x" + combo + " 🔥";
                float cw = hudPaint.measureText(s);
                hudPaint.setAlpha((int)(255 * (comboFlash / COMBO_FLASH_MAX)));
                c.drawText(s, (W - cw) / 2f, rimY - 24, hudPaint);
                hudPaint.setAlpha(255);
            }

            // 彩帶
            for (Confetti cf : confettis) {
                confettiPaint.setColor(cf.color);
                c.save(); c.translate(cf.x, cf.y); c.rotate(cf.rot);
                c.drawRect(-cf.w/2, -cf.h/2, cf.w/2, cf.h/2, confettiPaint);
                c.restore();
            }

            // 覆蓋層
            if (phase == Phase.WAITING_START) {
                drawStartOverlay(c, "開始");
            } else if (phase == Phase.COUNTDOWN) {
                long passed = (now - countdownStartNs) / 1_000_000;
                long left = Math.max(0, COUNTDOWN_MILLIS - passed);
                drawCountdownOverlay(c, left);
            } else if (phase == Phase.PAUSED) {
                drawPauseOverlay(c);
            } else if (phase == Phase.GAME_OVER) {
                drawGameOverOverlay(c);
            }

            postInvalidateOnAnimation();
        }

        // HUD 右上角暫停圖示
        private void drawPauseHudButton(Canvas c) {
            Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
            bg.setColor(Color.argb(170, 0, 0, 0));
            float r = pauseBtnRect.height() / 3f;
            c.drawRoundRect(pauseBtnRect, r, r, bg);

            Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
            bar.setColor(Color.WHITE);
            float bw = pauseBtnRect.width() * 0.18f;
            float gap = pauseBtnRect.width() * 0.12f;
            float top = pauseBtnRect.top + pauseBtnRect.height() * 0.22f;
            float bottom = pauseBtnRect.bottom - pauseBtnRect.height() * 0.22f;
            float cx = pauseBtnRect.centerX();
            c.drawRect(cx - gap / 2f - bw, top, cx - gap / 2f, bottom, bar);
            c.drawRect(cx + gap / 2f, top, cx + gap / 2f + bw, bottom, bar);
        }

        // ===== 背景繪製 =====
        private void drawBackground(Canvas c) {
            // 天空
            c.drawRect(0, 0, W, H, skyPaint);

            // 雲
            drawCloud(c, W * 0.18f, H * 0.12f, ballR * 1.3f);
            drawCloud(c, W * 0.35f, H * 0.09f, ballR * 1.1f);
            drawCloud(c, W * 0.62f, H * 0.13f, ballR * 1.5f);
            drawCloud(c, W * 0.80f, H * 0.10f, ballR * 1.0f);

            // 地平線
            Paint horizon = new Paint(Paint.ANTI_ALIAS_FLAG);
            horizon.setShader(new LinearGradient(
                    0, H * 0.50f, 0, H * 0.62f,
                    Color.parseColor("#EAF6FF"),
                    Color.parseColor("#D6E0EA"),
                    Shader.TileMode.CLAMP
            ));
            c.drawRect(0, H * 0.50f, W, H * 0.62f, horizon);

            // 看台與觀眾
            if (standBottom > standTop) {
                c.drawRect(0, standTop, W, standBottom, standPaint);

                int seatRows = 4;
                for (int i = 0; i < seatRows; i++) {
                    float y = standTop + (standBottom - standTop) * (i+1) / (seatRows+2f);
                    c.drawRect(0, y, W, y + ballR * 0.35f, seatPaint);
                }

                drawCrowd(c);

                if (cheerTimer > 0f) {
                    int a = (int)(90 * (cheerTimer / CHEER_DURATION));
                    crowdFlashPaint.setColor(Color.argb(a, 255, 255, 255));
                    c.drawRect(0, standTop, W, standBottom, crowdFlashPaint);
                }

                // 廣告板
                Paint ad = new Paint(Paint.ANTI_ALIAS_FLAG);
                ad.setColor(Color.parseColor("#E1E4E8"));
                c.drawRect(0, standBottom - ballR * 0.6f, W, standBottom - ballR * 0.25f, ad);
            }
        }

        private void drawCrowd(Canvas c) {
            for (Person p : crowd) {
                float bob = (float)Math.sin(timeSec * p.bobFreq + p.phase) * p.bobAmp;
                float headCx = p.x;
                float headCy = p.baseY + bob;

                audiencePaint.setColor(p.shirtColor);
                RectF shoulders = new RectF(
                        headCx - p.shoulderW/2f,
                        headCy + p.headR * 0.2f,
                        headCx + p.shoulderW/2f,
                        headCy + p.headR * 0.2f + p.shoulderH
                );
                c.drawRoundRect(shoulders, p.headR * 0.3f, p.headR * 0.3f, audiencePaint);

                audiencePaint.setColor(p.skinColor);
                c.drawCircle(headCx, headCy, p.headR, audiencePaint);

                // 臉
                facePaint.setStrokeWidth(Math.max(1.2f, p.headR * 0.12f));
                facePaint.setStyle(Paint.Style.FILL);
                c.drawCircle(headCx - p.eyeOffsetX, headCy + p.eyeOffsetY, p.eyeR, facePaint);
                c.drawCircle(headCx + p.eyeOffsetX, headCy + p.eyeOffsetY, p.eyeR, facePaint);
                facePaint.setStyle(Paint.Style.STROKE);
                RectF mouth = new RectF(
                        headCx - p.mouthW/2f,
                        headCy + p.mouthYOffset - p.mouthH/2f,
                        headCx + p.mouthW/2f,
                        headCy + p.mouthYOffset + p.mouthH/2f
                );
                c.drawArc(mouth, 20, 140, false, facePaint);

                // 手機亮光
                if (p.hasPhone) {
                    float flicker = 0.7f + 0.3f * (float)Math.sin(timeSec * (2.0 + p.bobFreq) + p.phase*1.7f);
                    float boost = (cheerTimer > 0f) ? (1f + 0.8f * (cheerTimer / CHEER_DURATION)) : 1f;
                    int alpha = (int)(170 * flicker * boost);
                    phonePaint.setColor(Color.argb(alpha, 235, 245, 255));
                    float px = shoulders.right - p.headR * 0.25f;
                    float py = shoulders.top + p.headR * 0.15f - bob * 0.2f;
                    RectF phone = new RectF(px - p.headR * 0.18f, py - p.headR * 0.28f,
                            px + p.headR * 0.02f,  py + p.headR * 0.12f);
                    c.drawRoundRect(phone, p.headR * 0.08f, p.headR * 0.08f, phonePaint);
                }

                // 揮手
                boolean waveNow = p.naturalWave && ((int)(timeSec * (0.6f + p.bobFreq*0.2f) + p.phase) % 6 == 0);
                if (cheerTimer > 0f) waveNow |= rnd.nextFloat() < 0.25f;
                if (waveNow) {
                    audiencePaint.setColor(p.shirtColor);
                    float armLen = p.headR * 1.4f;
                    float armW = p.headR * 0.28f;
                    float ax = shoulders.left + p.headR * 0.25f;
                    float ay = shoulders.top + p.headR * 0.1f;
                    c.save();
                    c.translate(ax, ay);
                    c.rotate(-60f);
                    c.drawRoundRect(-armW/2f, -armLen, armW/2f, 0, armW*0.4f, armW*0.4f, audiencePaint);
                    c.restore();
                }
            }
        }

        private void drawCloud(Canvas c, float cx, float cy, float r) {
            cloudPaint.setAlpha(230);
            c.drawCircle(cx - r * 0.8f, cy, r * 0.9f, cloudPaint);
            c.drawCircle(cx, cy - r * 0.3f, r * 1.1f, cloudPaint);
            c.drawCircle(cx + r * 0.9f, cy, r, cloudPaint);
            cloudPaint.setAlpha(210);
            c.drawCircle(cx + r * 0.2f, cy + r * 0.5f, r * 0.8f, cloudPaint);
            cloudPaint.setAlpha(235);
        }

        // ===== 覆蓋層繪製 =====
        private void drawStartOverlay(Canvas c, String label) {
            Paint dim = new Paint(); dim.setColor(0x99000000);
            c.drawRect(0, 0, W, H, dim);

            float rx = 24f;
            c.drawRoundRect(startBtnRect, rx, rx, btnPaint);

            btnTextPaint.setTextSize(Math.min(72f, H * 0.05f));
            float tw = btnTextPaint.measureText(label);
            Paint.FontMetrics fm = btnTextPaint.getFontMetrics();
            float tx = startBtnRect.centerX() - tw / 2f;
            float ty = startBtnRect.centerY() - (fm.ascent + fm.descent) / 2f;
            c.drawText(label, tx, ty, btnTextPaint);
        }

        private void drawCountdownOverlay(Canvas c, long leftMs) {
            Paint dim = new Paint(); dim.setColor(0x88000000);
            c.drawRect(0, 0, W, H, dim);

            String show;
            if (leftMs <= 300) show = "GO!";
            else {
                int sec = (int)Math.ceil(leftMs / 1000.0);
                show = String.valueOf(sec);
            }

            Paint big = new Paint(hudPaint);
            big.setTextSize(Math.min(W, H) * 0.22f);
            float w = big.measureText(show);
            c.drawText(show, (W - w) / 2f, H * 0.45f, big);
        }

        // ========= 結算面板（歷史戰績模式不顯示 TIME UP 與統計） =========
        private void drawGameOverOverlay(Canvas c) {
            Paint dim = new Paint(); dim.setColor(0xAA000000);
            c.drawRect(0, 0, W, H, dim);

            float pw = W * 0.86f, ph = H * 0.54f;
            RectF panel = new RectF((W - pw)/2f, H*0.13f, (W + pw)/2f, H*0.13f + ph);

            Paint panelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            panelPaint.setColor(Color.parseColor("#1E2430"));
            c.drawRoundRect(panel, 28f, 28f, panelPaint);

            Paint big = new Paint(hudPaint);
            big.setColor(Color.WHITE);
            big.setTextSize(Math.min(86f, H*0.06f));
            String title = showHistory ? "歷史戰績" : "TIME UP!";
            float ow = big.measureText(title);
            c.drawText(title, (W - ow) / 2f, panel.top + H*0.08f, big);

            if (!showHistory) {
                Paint stat = new Paint(textPaint);
                stat.setColor(Color.WHITE);
                stat.setTextSize(Math.min(56f, H*0.04f));
                float lineH = (stat.getFontMetrics().bottom - stat.getFontMetrics().top) * 1.35f;
                float startY = panel.top + H*0.14f;

                String s1 = "進球：" + score + "  |  出手：" + attempts + "  |  命中率：" +
                        String.format(Locale.getDefault(),"%.0f", getAccuracyPercent()) + "%";
                String s2 = "最佳連擊：x" + Math.max(bestCombo, combo);
                String s3 = "最高分（歷史）： " + high;

                float w1 = stat.measureText(s1);
                float w2 = stat.measureText(s2);
                float w3 = stat.measureText(s3);

                c.drawText(s1, (W - w1)/2f, startY, stat);
                c.drawText(s2, (W - w2)/2f, startY + lineH, stat);
                c.drawText(s3, (W - w3)/2f, startY + lineH*2f, stat);
            } else {
                float colPad = W * 0.02f;
                RectF listRect = new RectF(
                        panel.left + colPad,
                        panel.top + H * 0.12f,
                        panel.right - colPad,
                        panel.bottom - H * 0.06f
                );
                drawHistoryList(c, listRect, /*useWhiteText=*/true);
            }


            float rx = 24f;
            // 再玩一次（計入歷史）
            c.drawRoundRect(replayBtnRect, rx, rx, btnPaint);
            btnTextPaint.setTextSize(Math.min(72f, H * 0.05f));
            drawCenterLabel(c, replayBtnRect, "再玩一次", btnTextPaint);

            // 歷史戰績切換
            c.drawRoundRect(historyBtnRect, rx, rx, btnPaint);
            drawCenterLabel(c, historyBtnRect, showHistory ? "返回成績" : "歷史戰績", btnTextPaint);

            // 離開遊戲（回主畫面）
            RectF exitBtnRect = new RectF(
                    (W - W * 0.86f) / 2f,
                    historyBtnRect.bottom + H * 0.007f,
                    (W + W * 0.86f) / 2f,
                    historyBtnRect.bottom + H * 0.007f + H * 0.10f
            );
            c.drawRoundRect(exitBtnRect, rx, rx, btnPaint);
            drawCenterLabel(c, exitBtnRect, "離開遊戲", btnTextPaint);

        }

        // ========= 暫停面板 =========
        private void drawPauseOverlay(Canvas c) {
            Paint dim = new Paint(); dim.setColor(0xAA000000);
            c.drawRect(0, 0, W, H, dim);

            float pw = W * 0.86f, ph = H * 0.54f;
            RectF panel = new RectF((W - pw)/2f, H*0.13f, (W + pw)/2f, H*0.13f + ph);

            Paint panelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            panelPaint.setColor(Color.argb(170, 38, 42, 52)); // 半透明灰
            c.drawRoundRect(panel, 28f, 28f, panelPaint);

            Paint big = new Paint(hudPaint);
            big.setColor(Color.WHITE);
            big.setTextSize(Math.min(86f, H*0.06f));
            String title = showHistory ? "歷史戰績" : "暫停";
            float w = big.measureText(title);
            c.drawText(title, (W - w) / 2f, panel.top + H*0.08f, big);

            if (showHistory) {
                // 清單可見區域：panel 內，底部避免碰到第一顆按鈕
                float colPad = W * 0.02f;
                RectF listRect = new RectF(
                        panel.left + colPad,
                        panel.top + H * 0.12f,
                        panel.right - colPad,
                        Math.max(panel.top + H * 0.20f, restartBtnRect.top - H * 0.02f) // 預留間距
                );
                drawHistoryList(c, listRect, /*useWhiteText=*/true);
            } else {
                // 原本的暫停統計行，保留
                Paint stat = new Paint(textPaint);
                stat.setColor(Color.WHITE);
                stat.setTextSize(Math.min(56f, H*0.04f));
                String s1 = "目前分數：" + score + "    時間：" +
                        String.format(Locale.getDefault(), "%02d",
                                Math.max(0, (int)Math.ceil(pauseRemainMsCached/1000f)));
                float s1w = stat.measureText(s1);
                c.drawText(s1, (W - s1w)/2f, panel.top + H*0.18f, stat);
            }


            float rx = 24f;
            // 由上往下：重新開始、繼續遊戲、歷史戰績（不重疊）
            c.drawRoundRect(restartBtnRect, rx, rx, btnPaint);
            drawCenterLabel(c, restartBtnRect, "重新開始", btnTextPaint);

            c.drawRoundRect(resumeBtnRect, rx, rx, btnPaint);
            drawCenterLabel(c, resumeBtnRect, "繼續遊戲", btnTextPaint);

            c.drawRoundRect(pauseHistoryBtnRect, rx, rx, btnPaint);
            drawCenterLabel(c, pauseHistoryBtnRect, showHistory ? "返回成績" : "歷史戰績", btnTextPaint);

            // 離開遊戲（回主畫面）
            RectF exitPauseBtnRect = new RectF(
                    (W - W * 0.86f) / 2f,
                    pauseHistoryBtnRect.bottom + H * 0.02f,
                    (W + W * 0.86f) / 2f,
                    pauseHistoryBtnRect.bottom + H * 0.02f + H * 0.10f
            );
            c.drawRoundRect(exitPauseBtnRect, rx, rx, btnPaint);
            drawCenterLabel(c, exitPauseBtnRect, "離開遊戲", btnTextPaint);

        }

        // 歷史清單：只顯示【時間、分數、FG(命中/出手)】
        // 歷史清單（可捲動）：只顯示【時間、分數、FG(命中/出手)】
        // listRect 為實際可見區域（會做 clip），內容超出就用 histScroll 捲動
        private void drawHistoryList(Canvas c, RectF listRect, boolean useWhiteText) {
            int textColor = useWhiteText ? Color.WHITE : Color.BLACK;

            Paint hdr = new Paint(textPaint);
            hdr.setColor(textColor);
            hdr.setTextSize(Math.min(48f, H*0.035f));

            Paint row = new Paint(textPaint);
            row.setColor(textColor);
            row.setTextSize(Math.min(44f, H*0.033f));

            float colPad = W * 0.04f;
            float left  = listRect.left + colPad;
            float right = listRect.right - colPad;

            // 量測行高
            float hdrLineH = (hdr.getFontMetrics().bottom - hdr.getFontMetrics().top) * 1.4f;
            float rowLineH = (row.getFontMetrics().bottom - row.getFontMetrics().top) * 1.25f;

            // 計算內容總高度，用來限制最大捲動量
            int n = Math.max(1, history.size()); // 至少有標題列
            float contentH = hdrLineH + n * rowLineH;
            histMaxScroll = Math.max(0f, contentH - (listRect.height()));
            histScroll = clamp(histScroll, 0f, histMaxScroll);

            // 開始繪製
            c.save();
            c.clipRect(listRect);

            float y = listRect.top + hdrLineH - histScroll; // 從頂部開始往下畫，套用捲動位移

            // 標題行
            String header = "時間               分數    FG(命中/出手)";
            String htxt = header;
            if (hdr.measureText(htxt) > (right - left)) {
                // 簡單截斷
                while (htxt.length() > 0 && hdr.measureText(htxt + "…") > (right - left)) {
                    htxt = htxt.substring(0, htxt.length() - 1);
                }
                htxt += "…";
            }
            c.drawText(htxt, left, y - (hdrLineH - (hdr.getFontMetrics().bottom - hdr.getFontMetrics().top)), hdr);

            // 列表內容
            SimpleDateFormat df = new SimpleDateFormat("MM/dd HH:mm", Locale.getDefault());
            float rowY = y + rowLineH; // 第一列起始
            for (int i = 0; i < history.size(); i++) {
                if (rowY > listRect.bottom + rowLineH) break;     // 超出下緣，停止
                if (rowY >= listRect.top - rowLineH) {            // 進入可視區才畫
                    RunRecord r = history.get(i);
                    String time = df.format(new Date(r.timeMs));
                    String line = String.format(Locale.getDefault(),
                            "%-12s   %3d     %2d/%-2d",
                            time, r.score, r.score, r.attempts);
                    // 截斷防溢出
                    String s = line;
                    while (s.length() > 0 && row.measureText(s) > (right - left)) {
                        s = s.substring(0, s.length() - 1);
                    }
                    c.drawText(s, left, rowY - (rowLineH - (row.getFontMetrics().bottom - row.getFontMetrics().top)), row);
                }
                rowY += rowLineH;
            }

            if (history.isEmpty()) {
                String empty = "還沒有歷史紀錄，先玩一局吧！";
                float ew = row.measureText(empty);
                c.drawText(empty, (left + right - ew)/2f, listRect.centerY(), row);
            }

            c.restore();
        }

        private void drawCenterLabel(Canvas c, RectF rect, String label, Paint p) {
            float tw = p.measureText(label);
            Paint.FontMetrics fm = p.getFontMetrics();
            float tx = rect.centerX() - tw / 2f;
            float ty = rect.centerY() - (fm.ascent + fm.descent) / 2f;
            c.drawText(label, tx, ty, p);
        }

        private void truncateDrawText(Canvas c, String s, float x, float y, float maxWidth, Paint p) {
            if (p.measureText(s) <= maxWidth) { c.drawText(s, x, y, p); return; }
            String ell = "…";
            float ellW = p.measureText(ell);
            int end = s.length();
            while (end > 0 && p.measureText(s, 0, end) + ellW > maxWidth) end--;
            c.drawText(s.substring(0, Math.max(0, end)) + ell, x, y, p);
        }

        // 籃球黑線
        private void drawBasketballLines(Canvas c) {
            float cx = ballX, cy = ballY, r = ballR;
            c.drawLine(cx - r, cy, cx + r, cy, linePaint);
            c.drawLine(cx, cy - r, cx, cy + r, linePaint);
            RectF oval = new RectF(cx - r, cy - r * 0.85f, cx + r, cy + r * 0.85f);
            c.drawArc(oval, 25, 110, false, linePaint);
            c.drawArc(oval, 205, 110, false, linePaint);
        }

        private void updateRim(float dt) {
            if (dt <= 0) return;
            float speed = Math.min(500f, 160f + score * 6f);
            rimX += rimDir * speed * dt;
            if (rimX < W * 0.05f) { rimX = W * 0.05f; rimDir = 1; }
            if (rimX + rimW > W * 0.95f) { rimX = W * 0.95f - rimW; rimDir = -1; }
            rimLeftX  = rimX;
            rimRightX = rimX + rimW;
        }

        private void updateBall(float dt) {
            prevBallX = ballX; prevBallY = ballY;
            if (state != State.FLYING) return;

            vy += gravity * dt;
            vx *= Math.pow(airFriction, dt * 60);
            vy *= Math.pow(airFriction, dt * 60);
            ballX += vx * dt; ballY += vy * dt;

            // 邊界
            if (ballX - ballR < 0) { ballX = ballR; vx = Math.abs(vx) * 0.7f; }
            if (ballX + ballR > W) { ballX = W - ballR; vx = -Math.abs(vx) * 0.7f; }

            // 地面
            if (ballY + ballR > floorY) {
                ballY = floorY - ballR;
                vy = -Math.abs(vy) * 0.35f;   // 原 0.55f → 0.35f，彈性更小
                if (Math.abs(vy) < 300f) {    // 原 220f → 300f，更快視為靜止
                    if (!attemptScored) combo = 0;
                    resetBall();
                    state = State.IDLE;
                }
            }

            // 進球判定
            if (!attemptScored && vy > 0) {
                boolean crossed = (prevBallY <= scoreLineY && ballY > scoreLineY);
                boolean insideX = (ballX >= rimLeftX && ballX <= rimRightX);
                if (crossed && insideX) onScored();
            }
        }

        private void onScored() {
            attemptScored = true;
            score++;
            combo++;
            if (combo > bestCombo) {
                bestCombo = combo;
                saveHighAndBest(); // 立即保存最佳連擊
            }
            comboFlash = COMBO_FLASH_MAX;
            performHapticFeedback(HapticFeedbackConstants.CONFIRM);
            spawnConfetti((rimLeftX + rimRightX) / 2f, rimY + rimH);

            cheerTimer = CHEER_DURATION;
            for (Person p : crowd) p.naturalWave = p.naturalWave || (rnd.nextFloat() < 0.10f);

            resetBall();
            state = State.IDLE;
            attemptScored = false;
        }

        private float getAccuracyPercent() {
            return (attempts > 0) ? (score * 100f / attempts) : 0f;
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            int act = e.getActionMasked();
            long now = System.nanoTime();

            // WAITING_START：只處理點擊開始鈕
            if (phase == Phase.WAITING_START && act == MotionEvent.ACTION_DOWN) {
                if (startBtnRect.contains(e.getX(), e.getY())) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    startCountdown();
                }
                return true;
            }

            // COUNTDOWN：禁止操作
            if (phase == Phase.COUNTDOWN) return true;

            // GAME_OVER：結算畫面（歷史清單可捲動 + 三顆按鈕）
            if (phase == Phase.GAME_OVER) {
                float colPad = W * 0.02f;
                RectF panel = new RectF((W - W*0.86f)/2f, H*0.13f, (W + W*0.86f)/2f, H*0.13f + H*0.54f);
                RectF listRectOver = new RectF(
                        panel.left + colPad,
                        panel.top + H * 0.12f,
                        panel.right - colPad,
                        panel.bottom - H * 0.06f
                );

                // 先處理歷史清單捲動（避免被按鈕吃掉事件）
                if (showHistory) {
                    if (act == MotionEvent.ACTION_DOWN && listRectOver.contains(e.getX(), e.getY())) {
                        histDragging = true;
                        histTouchY = e.getY();
                        return true;
                    } else if (act == MotionEvent.ACTION_MOVE && histDragging) {
                        float dy = e.getY() - histTouchY;
                        histTouchY = e.getY();
                        histScroll = clamp(histScroll - dy, 0f, histMaxScroll);
                        invalidate();
                        return true;
                    } else if ((act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) && histDragging) {
                        histDragging = false;
                        return true;
                    }
                }

                // 再處理按鈕點擊（僅在 ACTION_DOWN）
                if (act == MotionEvent.ACTION_DOWN) {
                    if (replayBtnRect.contains(e.getX(), e.getY())) {
                        // 再玩一次：把本局「計入」歷史與最高分
                        if (pendingRecord != null) {
                            history.add(0, pendingRecord);
                            while (history.size() > HISTORY_MAX) history.remove(history.size() - 1);
                            if (pendingRecord.score > high) {
                                high = pendingRecord.score;
                                saveHighAndBest();
                            }
                            saveHistory();
                            pendingRecord = null;
                        }
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                        resetForNewSession();

                    } else if (historyBtnRect.contains(e.getX(), e.getY())) {
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                        showHistory = !showHistory;

                    } else {
                        // 離開遊戲按鈕（在歷史戰績按鈕下方）
                        RectF exitBtnRect = new RectF(
                                (W - W * 0.86f) / 2f,
                                historyBtnRect.bottom + H * 0.02f,
                                (W + W * 0.86f) / 2f,
                                historyBtnRect.bottom + H * 0.02f + H * 0.10f
                        );
                        if (exitBtnRect.contains(e.getX(), e.getY())) {
                            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                            ((AppCompatActivity) getContext()).finish();  // 回主畫面
                        }
                    }
                    return true;
                }
            }

            // PAUSED：暫停畫面（歷史清單可捲動 + 四顆按鈕）
            if (phase == Phase.PAUSED) {
                float colPad = W * 0.02f;
                RectF panel = new RectF((W - W*0.86f)/2f, H*0.13f, (W + W*0.86f)/2f, H*0.13f + H*0.54f);
                // 清單區域：避免吃到第一顆按鈕
                RectF listRectPaused = new RectF(
                        panel.left + colPad,
                        panel.top + H * 0.12f,
                        panel.right - colPad,
                        Math.max(panel.top + H * 0.20f, restartBtnRect.top - H * 0.02f)
                );

                // 先處理歷史清單捲動
                if (showHistory) {
                    if (act == MotionEvent.ACTION_DOWN && listRectPaused.contains(e.getX(), e.getY())) {
                        histDragging = true;
                        histTouchY = e.getY();
                        return true;
                    } else if (act == MotionEvent.ACTION_MOVE && histDragging) {
                        float dy = e.getY() - histTouchY;
                        histTouchY = e.getY();
                        histScroll = clamp(histScroll - dy, 0f, histMaxScroll);
                        invalidate();
                        return true;
                    } else if ((act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) && histDragging) {
                        histDragging = false;
                        return true;
                    }
                }

                // 再處理按鈕點擊（僅在 ACTION_DOWN）
                if (act == MotionEvent.ACTION_DOWN) {
                    if (restartBtnRect.contains(e.getX(), e.getY())) {
                        pendingRecord = null;
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                        resetForNewSession();

                    } else if (resumeBtnRect.contains(e.getX(), e.getY())) {
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                        exitPause(now);

                    } else if (pauseHistoryBtnRect.contains(e.getX(), e.getY())) {
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                        showHistory = !showHistory;

                    } else {
                        // 離開遊戲按鈕（暫停畫面最下方）
                        RectF exitPauseBtnRect = new RectF(
                                (W - W * 0.86f) / 2f,
                                pauseHistoryBtnRect.bottom + H * 0.02f,
                                (W + W * 0.86f) / 2f,
                                pauseHistoryBtnRect.bottom + H * 0.02f + H * 0.10f
                        );
                        if (exitPauseBtnRect.contains(e.getX(), e.getY())) {
                            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                            ((AppCompatActivity) getContext()).finish();  // 回主畫面
                        }
                    }
                    return true;
                }
            }

            // 以下僅 PLAYING 可投籃與可按暫停
            if (phase != Phase.PLAYING) return true;

            if (act == MotionEvent.ACTION_DOWN) {
                // 右上暫停按鈕
                if (pauseBtnRect.contains(e.getX(), e.getY())) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    enterPause(now);
                    return true;
                }
                // 點到球：開始瞄準
                if (!gameOver && state == State.IDLE && hitBall(e.getX(), e.getY())) {
                    state = State.AIMING;
                    touchDownX = e.getX(); touchDownY = e.getY();
                    touchDownT = now;
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    return true;
                }
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                if (!gameOver && state == State.AIMING) {
                    long tNs = now - touchDownT;
                    float dt = Math.max(1e-6f, tNs / 1_000_000_000f);
                    float dx = e.getX() - touchDownX, dy = e.getY() - touchDownY;

                    float speedScale = 1.6f;
                    vx = dx / dt * speedScale;
                    vy = dy / dt * speedScale;

                    float vMax = 2600f;
                    float v = (float)Math.hypot(vx, vy);
                    if (v > vMax) { float s = vMax / v; vx *= s; vy *= s; }

                    vy = Math.min(vy, -950f);
                    state = State.FLYING;
                    attemptScored = false;

                    // 出手 +1
                    attempts++;
                    return true;
                }
            }
            return super.onTouchEvent(e);
        }

        private void spawnConfetti(float cx, float cy) {
            for (int i = 0; i < 25; i++) {
                Confetti cf = new Confetti();
                float a = (float)(rnd.nextFloat() * Math.PI + Math.PI);
                float sp = 260 + rnd.nextFloat() * 340;
                cf.x = cx + (rnd.nextFloat() - 0.5f) * 40;
                cf.y = cy + (rnd.nextFloat() - 0.5f) * 20;
                cf.vx = (float)(Math.cos(a) * sp);
                cf.vy = (float)(Math.sin(a) * sp);
                cf.w = 6 + rnd.nextFloat() * 8;
                cf.h = 4 + rnd.nextFloat() * 6;
                cf.rot = rnd.nextFloat() * 360f;
                cf.vrot = -240 + rnd.nextFloat() * 480;
                cf.life = 1.2f + rnd.nextFloat() * 0.6f;
                cf.color = Color.HSVToColor(255, new float[]{rnd.nextFloat() * 360f, 0.7f, 1f});
                confettis.add(cf);
            }
        }

        private void updateConfetti(float dt) {
            Iterator<Confetti> it = confettis.iterator();
            while (it.hasNext()) {
                Confetti cf = it.next();
                cf.life -= dt;
                if (cf.life <= 0) { it.remove(); continue; }
                cf.vy += gravity * 0.35f * dt;
                cf.x += cf.vx * dt;
                cf.y += cf.vy * dt;
                cf.rot += cf.vrot * dt;
                if (cf.y > H + 100) it.remove();
            }
        }

        private boolean hitBall(float x, float y) {
            return Math.hypot(x - ballX, y - ballY) <= ballR * 1.2f;
        }

        // ===== SharedPreferences：載入/儲存 =====
        private void loadStatsFromPrefs() {
            high = prefs.getInt(KEY_HIGH, 0);
            bestCombo = prefs.getInt(KEY_BEST_COMBO, 0);

            history.clear();
            String json = prefs.getString(KEY_HISTORY, null);
            if (json != null) {
                try {
                    JSONArray arr = new JSONArray(json);
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.getJSONObject(i);
                        RunRecord r = new RunRecord();
                        r.timeMs = o.optLong("t", 0L);
                        r.score = o.optInt("s", 0);
                        r.attempts = o.optInt("a", 0);
                        r.acc = (r.attempts > 0) ? (r.score * 100f / r.attempts) : 0f;
                        r.bestCombo = o.optInt("bc", 0);
                        history.add(r);
                    }
                } catch (JSONException ignore) {}
            }
        }

        private void saveHighAndBest() {
            prefs.edit()
                    .putInt(KEY_HIGH, high)
                    .putInt(KEY_BEST_COMBO, bestCombo)
                    .apply();
        }

        private void saveHistory() {
            try {
                JSONArray arr = new JSONArray();
                int limit = Math.min(HISTORY_MAX, history.size());
                for (int i = 0; i < limit; i++) {
                    RunRecord r = history.get(i);
                    JSONObject o = new JSONObject();
                    o.put("t", r.timeMs);
                    o.put("s", r.score);
                    o.put("a", r.attempts);
                    o.put("bc", r.bestCombo);
                    arr.put(o);
                }
                prefs.edit().putString(KEY_HISTORY, arr.toString()).apply();
            } catch (Exception ignored) {}
        }

        // ===== 資料結構 =====
        static class Confetti { float x,y,vx,vy,rot,vrot,w,h,life; int color; }
        static class Person {
            float x, baseY;
            float headR;
            float shoulderW, shoulderH;
            int shirtColor, skinColor;
            float phase, bobAmp, bobFreq;
            boolean hasPhone, naturalWave;
            int rowIndex;
            float eyeOffsetX, eyeOffsetY, eyeR;
            float mouthW, mouthH, mouthYOffset;
        }
        static class RunRecord {
            long timeMs;
            int score;
            int attempts;
            float acc;
            int bestCombo;
        }
    }
}
