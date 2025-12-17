package com.example.myapplication.minigames.runner;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;

import com.example.myapplication.R;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/** 運球跑酷（NBA 三分線版）：不旋轉球、只上下彈；隨機封 1~2 道；完整球場標線。 */
public class RunnerGameView extends View {

    // ✅ 使用 NBA 規格（要 FIBA 改 true）
    private static final boolean USE_FIBA = false;

    /** 場地/三分線規格（單位：公尺，近似值） */
    private static class CourtSpec {
        final float courtWidthM, courtLengthM;
        final float hoopOffsetM;   // 籃圈中心到底線距
        final float threeRadiusM;  // 三分弧半徑（圓心到弧）
        final float cornerDistXM;  // 角落直線離邊線距
        CourtSpec(float w, float l, float hoopOff, float r, float cornerX) {
            courtWidthM = w; courtLengthM = l;
            hoopOffsetM = hoopOff; threeRadiusM = r; cornerDistXM = cornerX;
        }
    }
    private static final CourtSpec SPEC_FIBA = new CourtSpec(15.0f, 28.0f, 1.575f, 6.75f, 0.90f);
    private static final CourtSpec SPEC_NBA  = new CourtSpec(15.24f, 28.65f, 1.575f, 7.239f, 0.9144f);

    // ==== 對外回呼 ====
    public interface GameOverListener { void onGameOver(int score); }
    private GameOverListener listener;
    public void setGameOverListener(GameOverListener l){ this.listener = l; }
    public int getScore(){ return score; } // 提供 Activity 顯示分數用

    // ==== 畫筆/尺寸 ====
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int width, height;
    private float laneLeft, laneCenter, laneRight;
    private int currentLane = 1;

    // ==== 背景（做法A：優先用 drawable，保留原程式碼背景） ====
    private boolean useDrawableBg = true;                           // 預設啟用圖片背景
    private @DrawableRes int drawableBgResId = R.drawable.bg_court; // ←改成你的圖片資源
    private Bitmap bgBitmap;
    private final Rect bgSrcRect = new Rect();
    private final Rect bgDstRect = new Rect();

    // 縮放模式
    private enum BgMode { FIT_CENTER, CENTER_CROP, STRETCH }
    private BgMode bgMode = BgMode.CENTER_CROP; // 預設 CenterCrop 鋪滿（不留白）

    // ==== 玩家 / 防守者 ====
    private static class Player {
        float x, y, radius;
        Player(float x, float y, float r){ this.x = x; this.y = y; this.radius = r; }
        RectF getBounds(){
            float w = radius * 1.2f, h = radius * 3.6f;
            return new RectF(x - w, y - h, x + w, y + radius * 0.4f);
        }
    }
    private static class Defender {
        float y, radius; int lane;
        boolean sway; float swayPhase, swayAmpDp, swaySpeed;
        int jerseyColor = Color.parseColor("#C62828");
        int shortColor  = Color.parseColor("#8E0000");
        int headColor   = Color.parseColor("#FFD54F");
        int numberColor = Color.WHITE;
        String number   = "11";
        Defender(int lane, float y, float r, boolean sway, float phase, float ampDp, float speed){
            this.lane = lane; this.y = y; this.radius = r;
            this.sway = sway; this.swayPhase = phase; this.swayAmpDp = ampDp; this.swaySpeed = speed;
        }
        RectF getBounds(float laneX, float dp){
            float cx = laneX + (sway ? (float)Math.sin(swayPhase) * dp * swayAmpDp : 0f);
            float w = radius * 1.2f, h = radius * 3.6f;
            return new RectF(cx - w, y - h, cx + w, y + radius * 0.4f);
        }
    }

    private Player player;
    private final List<Defender> defenders = new ArrayList<>();

    // ==== 狀態 ====
    private boolean running = false, gameOver = false;
    private float baseSpeed = 520f, timeSinceStart = 0f, spawnTimer = 0f;
    private int score = 0; private float scoreTimer = 0f;

    // 手勢 / 時間
    private final GestureDetector gestureDetector;
    private long lastNs = 0L;
    private final Random rng = new Random();

    // === 防守者出生位置往下位移 ===
    private float defenderSpawnOffsetDp = 200f;   // 以 dp 設定（正值 = 往下）👉 預設 200dp
    private float defenderSpawnOffsetRatio = 0f;  // 以畫面高度比例（0.0~1.0），例如 0.08 = 高度的 8%

    /** 以 dp 設定防守者出生向下偏移（正值=往下）。例如 160f。*/
    public void setDefenderSpawnOffsetDp(float dpValue){
        this.defenderSpawnOffsetDp = dpValue;
    }

    /** 以畫面高度比例設定防守者出生向下偏移（0~1）。例如 0.1 代表高度的 10%。*/
    public void setDefenderSpawnOffsetRatio(float ratio){
        this.defenderSpawnOffsetRatio = Math.max(0f, Math.min(1f, ratio));
    }

    // 拍球不旋轉
    private float dribbleT = 0f, dribbleSpeed = 6.2f, dribbleAmp = 22f, lastSin = 0f;

    // 震動
    private float shakeT = 0f;

    // 音效
    private SoundPool sp; private int sDribble1 = 0, sDribble2 = 0, sHitBam = 0;
    private boolean toggleDribble = false;

    // 球圖
    private Bitmap ballBmp, ballScaled; private final Matrix ballMatrix = new Matrix();

    public RunnerGameView(Context c){ this(c, null); }
    public RunnerGameView(Context c, @Nullable AttributeSet a){ this(c, a, 0); }
    public RunnerGameView(Context c, @Nullable AttributeSet a, int def){
        super(c, a, def);
        p.setStyle(Paint.Style.FILL);

        gestureDetector = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e){ return true; }
            @Override public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy){
                if (!running) return false;
                float dx = e2.getX() - e1.getX();
                if (Math.abs(dx) > 60){ if (dx > 0) moveRight(); else moveLeft(); return true; }
                return false;
            }
        });

        AudioAttributes aa = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        sp = new SoundPool.Builder().setAudioAttributes(aa).setMaxStreams(6).build();
        sDribble1 = sp.load(getContext(), R.raw.dribble_deep, 1);
        sDribble2 = sp.load(getContext(), R.raw.dribble_deep, 1);
        sHitBam   = sp.load(getContext(), R.raw.hit_bam, 1);

        ballBmp = BitmapFactory.decodeResource(getResources(), R.drawable.basketball_hd2);

        setFocusable(true); setClickable(true);
    }

    // ====== 背景：載入與排版（支援 FitCenter / CenterCrop / Stretch） ======
    private void prepareBackgroundIfNeeded(int w, int h){
        if (!useDrawableBg || drawableBgResId == 0 || w <= 0 || h <= 0) return;

        if (bgBitmap == null){
            try { bgBitmap = BitmapFactory.decodeResource(getResources(), drawableBgResId); }
            catch (Exception ignored) { bgBitmap = null; }
        }
        if (bgBitmap == null) return;

        int bw = bgBitmap.getWidth();
        int bh = bgBitmap.getHeight();
        float viewRatio = w / (float) h;
        float imgRatio  = bw / (float) bh;

        switch (bgMode) {
            case STRETCH:  // 直接拉伸鋪滿（可能變形）
                bgSrcRect.set(0, 0, bw, bh);
                bgDstRect.set(0, 0, w, h);
                break;

            case FIT_CENTER: // 等比完整顯示（可能留白）
                bgSrcRect.set(0, 0, bw, bh);
                if (imgRatio > viewRatio) {
                    int fitW = w;
                    int fitH = Math.round(w / imgRatio);
                    int top  = (h - fitH) / 2;
                    bgDstRect.set(0, top, w, top + fitH);
                } else {
                    int fitH = h;
                    int fitW = Math.round(h * imgRatio);
                    int left = (w - fitW) / 2;
                    bgDstRect.set(left, 0, left + fitW, h);
                }
                break;

            case CENTER_CROP: // 等比鋪滿（不留白），超出邊緣裁掉
            default:
                bgDstRect.set(0, 0, w, h);
                if (imgRatio > viewRatio) {
                    // 圖比較寬：以高度為基準，裁掉左右
                    int srcW = Math.round(bh * viewRatio);
                    int left = (bw - srcW) / 2;
                    bgSrcRect.set(left, 0, left + srcW, bh);
                } else {
                    // 圖比較窄：以寬度為基準，裁掉上下
                    int srcH = Math.round(bw / viewRatio);
                    int top  = (bh - srcH) / 2;
                    bgSrcRect.set(0, top, bw, top + srcH);
                }
                break;
        }
    }

    // ====== 對外 API ======
    public void startGame(){
        running = true; gameOver = false;
        score = 0; scoreTimer = 0f;
        timeSinceStart = 0f; baseSpeed = 520f;
        spawnTimer = 0f; dribbleT = 0f; lastSin = 0f; shakeT = 0f;
        defenders.clear(); currentLane = 1;
        lastNs = System.nanoTime();
        invalidate();
    }
    public void pause(){ running = false; }
    public void resume(){ if (!gameOver){ running = true; lastNs = System.nanoTime(); invalidate(); } }

    /** 以圖片為背景（true）或使用程式碼畫場地（false） */
    public void setUseDrawableBackground(boolean use){
        this.useDrawableBg = use;
        if (use) prepareBackgroundIfNeeded(getWidth(), getHeight());
        invalidate();
    }

    /** 指定背景圖資源，並套用 */
    public void setBackgroundImageRes(@DrawableRes int resId){
        this.drawableBgResId = resId;
        if (bgBitmap != null){ bgBitmap.recycle(); bgBitmap = null; }
        prepareBackgroundIfNeeded(getWidth(), getHeight());
        invalidate();
    }

    /** 切換縮放模式：CenterCrop / FitCenter / Stretch */
    public void setBackgroundScaleModeCenterCrop(){ bgMode = BgMode.CENTER_CROP; prepareBackgroundIfNeeded(getWidth(), getHeight()); invalidate(); }
    public void setBackgroundScaleModeFitCenter() { bgMode = BgMode.FIT_CENTER;  prepareBackgroundIfNeeded(getWidth(), getHeight()); invalidate(); }
    public void setBackgroundScaleModeStretch()   { bgMode = BgMode.STRETCH;     prepareBackgroundIfNeeded(getWidth(), getHeight()); invalidate(); }

    @Override protected void onDetachedFromWindow(){
        super.onDetachedFromWindow();
        if (sp != null){ sp.release(); sp = null; }
        if (ballScaled != null){ ballScaled.recycle(); ballScaled = null; }
        if (ballBmp != null){ ballBmp.recycle(); ballBmp = null; }
        if (bgBitmap != null){ bgBitmap.recycle(); bgBitmap = null; }
    }

    private void moveLeft(){ if (currentLane > 0) currentLane--; }
    private void moveRight(){ if (currentLane < 2) currentLane++; }

    // ====== 尺寸 ======
    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh){
        super.onSizeChanged(w, h, oldw, oldh);
        width = w; height = h;

        float pad = dp(24);
        float laneW = (width - pad * 2f) / 3f;
        laneLeft   = pad + laneW * 0.5f;
        laneCenter = pad + laneW * 1.5f;
        laneRight  = pad + laneW * 2.5f;

        float r = Math.min(width, height) * 0.04f;
        player = new Player(laneCenter, height - dp(40), r);

        if (ballBmp != null){
            float ballR = player.radius * 0.78f;
            int size = Math.max(8, (int)(ballR * 2f));
            ballScaled = Bitmap.createScaledBitmap(ballBmp, size, size, true);
        }

        // 重新計算背景鋪法
        prepareBackgroundIfNeeded(w, h);
    }

    @Override public boolean onTouchEvent(MotionEvent e){
        return gestureDetector.onTouchEvent(e) || super.onTouchEvent(e);
    }

    // ====== 迴圈 ======
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        long now = System.nanoTime();
        if (lastNs == 0L) lastNs = now;
        float dt = (now - lastNs) / 1_000_000_000f;
        lastNs = now;

        if (shakeT > 0f){
            float mag = dp(3f) * (shakeT / 0.25f);
            c.translate((float)(Math.random()*2-1)*mag, (float)(Math.random()*2-1)*mag);
            shakeT -= dt; if (shakeT < 0f) shakeT = 0f;
        }

        // 背景：先畫圖片；若未開啟或載入失敗 → 退回程式碼背景
        if (useDrawableBg && bgBitmap != null){
            c.drawBitmap(bgBitmap, bgSrcRect, bgDstRect, null);
        } else {
            drawCourtBackground(c);
        }

        if (running) update(dt);

        drawPlayerWithBall(c);
        drawDefenders(c);
        drawHUD(c);

        if (running) postInvalidateOnAnimation();
    }

    private void update(float dt){
        timeSinceStart += dt;
        baseSpeed = Math.min(1600f, 520f + 22f * timeSinceStart);

        spawnTimer += dt;
        float spawnInterval = Math.max(0.45f, 1.4f - Math.min(timeSinceStart, 60f) * 0.02f);
        if (spawnTimer >= spawnInterval){
            spawnTimer = 0f;
            spawnPattern();   // 隨機封 1~2 道
        }

        float dy = baseSpeed * dt;
        Iterator<Defender> it = defenders.iterator();
        while (it.hasNext()){
            Defender d = it.next();
            d.y += dy;
            if (d.sway) d.swayPhase += d.swaySpeed * dt;
            if (d.y - d.radius > height) it.remove();
        }

        player.x = laneX(currentLane);

        for (Defender d : defenders){
            if (RectF.intersects(player.getBounds(), d.getBounds(laneX(d.lane), dp(1)))){
                running = false; gameOver = true;
                if (sp != null && sHitBam != 0) sp.play(sHitBam, 1.0f, 1.0f, 1, 0, 0.88f);
                Vibrator vib = (Vibrator)getContext().getSystemService(Context.VIBRATOR_SERVICE);
                if (vib != null){
                    if (Build.VERSION.SDK_INT >= 26)
                        vib.vibrate(VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE));
                    else vib.vibrate(120);
                }
                shakeT = 0.25f;
                if (listener != null) listener.onGameOver(score);
                break;
            }
        }

        // 計分
        scoreTimer += dt;
        if (scoreTimer >= 0.2f){ score += 1; scoreTimer -= 0.2f; }

        // 拍球聲
        dribbleT += dt * dribbleSpeed;
        if (dribbleT > Math.PI * 2) dribbleT -= Math.PI * 2;
        float sin = (float)Math.sin(dribbleT);
        if (lastSin < 0 && sin >= 0){
            if (sp != null && running && (sDribble1 != 0 || sDribble2 != 0)){
                float tSpeed = Math.min(1.0f, baseSpeed / 1200f);
                float amp = Math.min(1.0f, dribbleAmp / 28f);
                float vol = 0.65f + 0.35f * Math.max(tSpeed, amp);
                float rate = 0.95f + 0.15f * (1f - amp);
                float lanePan = (currentLane - 1) * 0.12f;
                float left = clamp01(1f - lanePan), right = clamp01(1f + lanePan);
                int sample = (toggleDribble ? sDribble1 : sDribble2);
                toggleDribble = !toggleDribble;
                sp.play(sample, vol * left, vol * right, 1, 0, rate);
            }
        }
        lastSin = sin;
    }

    /** 隨機封「一到兩道」：50% 1 道、50% 2 道（2 道時必留一條安全道） */
    private void spawnPattern(){
        float rBase = Math.min(width, height) * 0.04f;
        float diff = Math.min(1f, timeSinceStart / 60f);
        float r = rBase * (1.0f + 0.10f * diff);

        // ⭐ 出生 y（往下偏移）：dp(defenderSpawnOffsetDp) + 高度比例 * height
        float topY = -r * 2.2f + dp(defenderSpawnOffsetDp) + height * defenderSpawnOffsetRatio;

        boolean sway = true;
        float ampDp = lerp(6f, 18f, diff);
        float swaySpeed = lerp(1.6f, 3.8f, diff);

        int[][] palettes = new int[][]{
                { Color.parseColor("#D32F2F"), Color.parseColor("#8E0000"), Color.parseColor("#FFD54F"), Color.WHITE }, // 紅
                { Color.parseColor("#2E7D32"), Color.parseColor("#1B5E20"), Color.parseColor("#FFE082"), Color.WHITE }, // 綠
                { Color.parseColor("#6A1B9A"), Color.parseColor("#4A148C"), Color.parseColor("#FFECB3"), Color.WHITE }  // 紫
        };

        boolean twoLanes = rng.nextBoolean();
        if (twoLanes){
            int safe = rng.nextInt(3);
            for (int lane=0; lane<3; lane++){
                if (lane == safe) continue;
                Defender d = new Defender(lane, topY, r, sway, rng.nextFloat()*6.28f, ampDp, swaySpeed);
                int[] pal = palettes[rng.nextInt(palettes.length)];
                d.jerseyColor = pal[0]; d.shortColor = pal[1]; d.headColor = pal[2]; d.numberColor = pal[3];
                d.number = String.valueOf(10 + rng.nextInt(89));
                defenders.add(d);
            }
        }else{
            int lane = rng.nextInt(3);
            Defender d = new Defender(lane, topY, r, sway, rng.nextFloat()*6.28f, ampDp, swaySpeed);
            int[] pal = palettes[rng.nextInt(palettes.length)];
            d.jerseyColor = pal[0]; d.shortColor = pal[1]; d.headColor = pal[2]; d.numberColor = pal[3];
            d.number = String.valueOf(10 + rng.nextInt(89));
            defenders.add(d);
        }
    }

    /** 完整籃球場（精準三分弧 + 角落直線）；籃球架不畫。 */
    private void drawCourtBackground(Canvas c){
        // 木地
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.parseColor("#8D6E63"));
        c.drawRect(0, 0, width, height, p);

        // 邊距與基準
        float sidPad = dp(24f), lineW = dp(3f);
        float left = sidPad, right = width - sidPad;
        float top = sidPad, bottom = height - sidPad;
        float cx = width * 0.5f, midY = (top + bottom) * 0.5f;

        p.setStyle(Paint.Style.STROKE);
        p.setColor(Color.WHITE);
        p.setStrokeWidth(lineW);

        // 外框 + 中線 + 中圈
        c.drawRect(new RectF(left, top, right, bottom), p);
        c.drawLine(left, midY, right, midY, p);
        float centerR = dp(60);
        c.drawOval(new RectF(cx-centerR, midY-centerR, cx+centerR, midY+centerR), p);

        CourtSpec spec = USE_FIBA ? SPEC_FIBA : SPEC_NBA;

        // 公尺 → 像素（用場寬對齊）
        float pxPerM = (right - left) / spec.courtWidthM;

        // ==== 上半場（籃框在上方；要畫下半弧）====
        float hoopTopX = cx;
        float hoopTopY = top + spec.hoopOffsetM * pxPerM;
        float threeRTop = spec.threeRadiusM * pxPerM;
        float cornerXTopL = left  + spec.cornerDistXM * pxPerM;
        float cornerXTopR = right - spec.cornerDistXM * pxPerM;

        float dxTop = Math.abs(cornerXTopR - hoopTopX);
        float thetaTop = (float)Math.acos(clamp01(dxTop / threeRTop));
        float degTop   = (float)Math.toDegrees(thetaTop);
        float yJoinTop = (float)(hoopTopY + threeRTop * Math.sin(thetaTop));

        c.drawLine(cornerXTopL, top,    cornerXTopL, Math.min(yJoinTop, midY), p);
        c.drawLine(cornerXTopR, top,    cornerXTopR, Math.min(yJoinTop, midY), p);

        RectF threeOvalTop = new RectF(hoopTopX - threeRTop, hoopTopY - threeRTop,
                hoopTopX + threeRTop, hoopTopY + threeRTop);
        c.drawArc(threeOvalTop, 180f + degTop, 180f - 2f*degTop, false, p);

        // 罰球區（視覺近似）
        float laneWpx = dp(160), laneDpx = dp(190), ftRpx = dp(60);
        float laneLeft = cx - laneWpx/2f, laneRight = cx + laneWpx/2f;
        float laneBottomTop = Math.min(top + laneDpx, midY);
        c.drawRect(laneLeft, top, laneRight, laneBottomTop, p);
        c.drawArc(new RectF(cx - ftRpx, laneBottomTop - ftRpx, cx + ftRpx, laneBottomTop + ftRpx),
                0, 180, false, p);

        // ==== 下半場（鏡像；要畫上半弧）====
        float hoopBotX = cx;
        float hoopBotY = bottom - spec.hoopOffsetM * pxPerM;
        float threeRBot = threeRTop;
        float dxBot = dxTop;
        float thetaBot = (float)Math.acos(clamp01(dxBot / threeRBot));
        float degBot   = (float)Math.toDegrees(thetaBot);
        float yJoinBot = (float)(hoopBotY - threeRBot * Math.sin(thetaBot));

        float cornerXBotL = cornerXTopL, cornerXBotR = cornerXTopR;
        c.drawLine(cornerXBotL, bottom, cornerXBotL, Math.max(yJoinBot, midY), p);
        c.drawLine(cornerXBotR, bottom, cornerXBotR, Math.max(yJoinBot, midY), p);

        RectF threeOvalBot = new RectF(hoopBotX - threeRBot, hoopBotY - threeRBot,
                hoopBotX + threeRBot, hoopBotY + threeRBot);
        c.drawArc(threeOvalBot, 0f + degBot, 180f - 2f*degBot, false, p);

        float laneTopBot = Math.max(bottom - laneDpx, midY);
        c.drawRect(laneLeft, laneTopBot, laneRight, bottom, p);
        c.drawArc(new RectF(cx - ftRpx, laneTopBot - ftRpx, cx + ftRpx, laneTopBot + ftRpx),
                180, 180, false, p);

        p.setStyle(Paint.Style.FILL);
    }

    /** 玩家 + 圖片球（不旋轉、上下彈） */
    private void drawPlayerWithBall(Canvas c){
        float headR = player.radius;
        float torsoH = headR * 2.0f;
        float legH   = headR * 1.7f;
        float bodyTopY = player.y - (torsoH + legH);
        float cx = player.x;

        float bob = (float)Math.sin(dribbleT * 0.8f) * dp(3);

        // 陰影
        p.setColor(Color.argb(80, 0,0,0));
        c.drawOval(new RectF(cx - headR*1.1f, player.y + dp(4), cx + headR*1.1f, player.y + dp(12)), p);

        // 頭
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.parseColor("#FDD835"));
        c.drawCircle(cx, bodyTopY + headR + bob, headR, p);
        p.setColor(Color.parseColor("#FF5252"));
        c.drawRect(cx - headR, bodyTopY + headR*0.8f + bob, cx + headR, bodyTopY + headR + bob, p);
        p.setColor(Color.BLACK);
        c.drawCircle(cx - headR*0.35f, bodyTopY + headR*1.2f + bob, dp(2.2f), p);
        c.drawCircle(cx + headR*0.35f, bodyTopY + headR*1.2f + bob, dp(2.2f), p);

        // 上衣
        p.setColor(Color.parseColor("#1976D2"));
        RectF torso = new RectF(cx - headR*0.95f, bodyTopY + headR*2 + bob,
                cx + headR*0.95f, bodyTopY + headR*2 + torsoH + bob);
        c.drawRoundRect(torso, dp(10), dp(10), p);
        p.setColor(Color.WHITE); p.setTextSize(sp(12));
        c.drawText("23", torso.centerX()-dp(9), torso.centerY()+dp(6), p);

        // 褲
        p.setColor(Color.parseColor("#0D47A1"));
        c.drawRect(torso.left, torso.bottom - dp(10), torso.right, torso.bottom + dp(6), p);

        // 腿
        p.setColor(Color.BLACK); p.setStrokeWidth(dp(4));
        float hipY = torso.bottom + dp(6);
        float legSwing = (float)Math.sin(dribbleT * 2.1f) * dp(10);
        c.drawLine(cx - headR*0.4f, hipY, cx - headR*0.6f, hipY + legH + legSwing, p);
        c.drawLine(cx + headR*0.4f, hipY, cx + headR*0.6f, hipY + legH - legSwing, p);
        p.setStrokeWidth(dp(6));
        c.drawLine(cx - headR*0.6f, hipY + legH + legSwing, cx - headR*0.8f, hipY + legH + legSwing, p);
        c.drawLine(cx + headR*0.6f, hipY + legH - legSwing, cx + headR*0.8f, hipY + legH - legSwing, p);
        p.setStrokeWidth(dp(4));

        // 手
        float armSwing = (float)Math.sin(dribbleT * 1.2f) * dp(8);
        c.drawLine(cx - headR*0.9f, torso.centerY(), cx - headR*1.4f, torso.centerY() + armSwing, p);

        float handX = cx + headR*1.45f;
        float handY = torso.centerY() + headR*0.2f + Math.abs((float)Math.sin(dribbleT)) * dp(18);
        c.drawLine(cx + headR*0.9f, torso.centerY(), handX, handY, p);

        // 球（不旋轉、上下彈 + 輕微壓縮）
        float ballBaseY = player.y - dp(28);
        float bounce = Math.abs((float)Math.sin(dribbleT)) * dribbleAmp;
        float ballR = player.radius * 0.78f;
        float ballX = handX + dp(2);
        float ballY = Math.min(handY + dp(10), ballBaseY - ballR) + bounce;

        float contact = Math.max(0f, 1f - (Math.abs((float)Math.sin(dribbleT))*1.2f));
        float squash = 1f + 0.06f * contact;
        float stretch = 1f - 0.06f * contact;

        if (ballScaled != null){
            float size = ballScaled.getWidth();
            ballMatrix.reset();
            ballMatrix.postTranslate(-size/2f, -size/2f);
            ballMatrix.postScale(squash, stretch);
            ballMatrix.postTranslate(ballX, ballY);
            c.drawBitmap(ballScaled, ballMatrix, null);
        }
    }

    /** 共用角色繪製：讓防守者外型與玩家一致，只換配色與擺動參數。 */
    private void drawCharacter(Canvas c,
                               float cx, float baseY, float radius,
                               float movePhase,
                               int jerseyColor, int shortColor, int headColor, int numberColor,
                               String numberText) {

        float headR = radius;
        float torsoH = headR * 2.0f;
        float legH   = headR * 1.7f;
        float bodyTopY = baseY - (torsoH + legH);

        // 陰影
        p.setColor(Color.argb(70, 0,0,0));
        c.drawOval(new RectF(cx - headR*1.0f, baseY + dp(4), cx + headR*1.0f, baseY + dp(10)), p);

        // 頭＋髮帶
        p.setStyle(Paint.Style.FILL);
        p.setColor(headColor);
        c.drawCircle(cx, bodyTopY + headR, headR, p);
        p.setColor(Color.BLACK);
        c.drawCircle(cx - headR*0.33f, bodyTopY + headR*1.15f, dp(2.1f), p);
        c.drawCircle(cx + headR*0.33f, bodyTopY + headR*1.15f, dp(2.1f), p);

        // 上衣
        p.setColor(jerseyColor);
        RectF torso = new RectF(cx - headR*0.95f, bodyTopY + headR*2,
                cx + headR*0.95f, bodyTopY + headR*2 + torsoH);
        c.drawRoundRect(torso, dp(10), dp(10), p);

        // 號碼
        p.setColor(numberColor); p.setTextSize(sp(12));
        c.drawText(numberText, torso.centerX()-dp(8), torso.centerY()+dp(5), p);

        // 褲
        p.setColor(shortColor);
        c.drawRect(torso.left, torso.bottom - dp(10), torso.right, torso.bottom + dp(6), p);

        // 腿（擺動）
        p.setColor(Color.BLACK); p.setStrokeWidth(dp(4));
        float hipY = torso.bottom + dp(6);
        float legSwing = (float)Math.sin(movePhase * 2.0f) * dp(8);
        c.drawLine(cx - headR*0.4f, hipY, cx - headR*0.6f, hipY + legH + legSwing, p);
        c.drawLine(cx + headR*0.4f, hipY, cx + headR*0.6f, hipY + legH - legSwing, p);
        p.setStrokeWidth(dp(6));
        c.drawLine(cx - headR*0.6f, hipY + legH + legSwing, cx - headR*0.8f, hipY + legH + legSwing, p);
        c.drawLine(cx + headR*0.6f, hipY + legH - legSwing, cx + headR*0.8f, hipY + legH - legSwing, p);
        p.setStrokeWidth(dp(4));

        // 手
        float armSwing = (float)Math.sin(movePhase * 1.3f) * dp(7);
        c.drawLine(cx - headR*0.9f, torso.centerY(), cx - headR*1.4f, torso.centerY() + armSwing, p);
        c.drawLine(cx + headR*0.9f, torso.centerY(), cx + headR*1.4f, torso.centerY() - armSwing, p);
    }

    private void drawDefenders(Canvas c){
        for (Defender d : defenders){
            float baseX = laneX(d.lane);
            float cx = baseX + (d.sway ? (float)Math.sin(d.swayPhase) * dp(d.swayAmpDp) : 0f);
            drawCharacter(
                    c,
                    cx,
                    d.y,
                    d.radius,
                    timeSinceStart + d.swayPhase,
                    d.jerseyColor, d.shortColor, d.headColor, d.numberColor,
                    d.number
            );
        }
    }

    private void drawHUD(Canvas c){
        p.setColor(Color.WHITE);
        p.setTextSize(sp(18));
        c.drawText("分數：" + score, dp(16), dp(48), p);
    }

    // ==== Util ====
    private float laneX(int i){ return i==0 ? laneLeft : (i==1 ? laneCenter : laneRight); }
    private float dp(float d){ return d * getResources().getDisplayMetrics().density; }
    private float sp(float s){ return s * getResources().getDisplayMetrics().scaledDensity; }
    private float lerp(float a, float b, float t){ return a + (b-a)*t; }
    private float clamp01(float v){ return v < 0f ? 0f : (v > 1f ? 1f : v); }
}
