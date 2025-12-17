package com.example.myapplication;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PointF;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ImageButton;
import android.graphics.Typeface;
import android.view.Gravity;

import androidx.annotation.DrawableRes;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;
import android.util.Log;

public class tactics_board extends AppCompatActivity {

    private FrameLayout fieldContainer;
    private PaintView paintView;
    private boolean isDrawingEnabled = false;
    private boolean isEraserMode = false;
    private boolean isPickingTextColor = false;
    // 刪除模式狀態：給場上球員/球用（外部 View）
    private boolean isVectorDeleteMode = false;

    private LinearLayout drawToolsLayout;
    private Spinner colorSpinner;
    private Spinner textColorSpinner;
    private SeekBar strokeSeekBar;
    private SeekBar eraserSeekBar;

    private ImageView penBtn, eraserBtn, textBtn;
    TextView clearButton, tacticCommonButton;
    private EditText inputText;

    // 運球波浪終點與方向（給虛線起點用）
    private PointF lastDribbleTipPx = null;
    private float lastDribbleDirX = 0f, lastDribbleDirY = 0f;

    private int currentTextColor = Color.BLACK;

    private ImageView btnSettings, back, home;

    private static class BoardSettings {
        boolean snapGrid = false;
        int gridSizeDp = 24;
        int iconSizeDp = 50;
        boolean clampInside = true;
    }

    private final BoardSettings settings = new BoardSettings();
    private static final String PREFS = "tactics_board_prefs";
    private static final String KEY_SNAP = "snap";
    private static final String KEY_GRID = "grid";
    private static final String KEY_ICON = "icon";
    private static final String KEY_CLAMP = "clamp";

    private static final int PLAYER_ICON_SIZE_DP = 32;
    private static final int BALL_ICON_SIZE_DP = 36;

    private static final int START_SEARCH_STEP_DP = 8;
    private static final int START_SEARCH_MAX_DP = 72;
    private static final int START_SEARCH_RINGS = 6;

    private final List<View> playerIcons = new ArrayList<>();
    private final List<View> ballIcons = new ArrayList<>();

    private static final String EXTRA_TACTIC_NAME = "EXTRA_TACTIC_NAME";
    private final List<View> tacticPlacedViews = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tactics_board);

        fieldContainer = findViewById(R.id.fieldContainer);
        paintView = findViewById(R.id.paintView);
        paintView.setArrowDragEnabled(true);
        paintView.setArrowDragOptions(
                settings.clampInside,
                settings.snapGrid,
                dpToPx(settings.gridSizeDp)
        );
        paintView.setPolylineDragEnabled(true);  // ✅ 讓 PnR 的波浪折線也能拖

        // ===== 刪除模式（垃圾桶按鈕） =====
        ImageButton deleteBtn = findViewById(R.id.btn_delete_vector);
        if (deleteBtn != null) {
            // 初始為關閉狀態：半透明一點，便於區分
            deleteBtn.setSelected(false);
            deleteBtn.setAlpha(0.6f);
            // 初始無障礙描述
            try {
                deleteBtn.setContentDescription(getString(R.string.delete_mode_off));
            } catch (Exception ignore) {
                // 若還沒建立 strings.xml，可先忽略；之後補上字串資源
            }

            deleteBtn.setOnClickListener(v -> {
                boolean next = !v.isSelected();   // 切換狀態
                v.setSelected(next);
                v.setAlpha(next ? 1.0f : 0.6f);   // 視覺回饋：開=不透明，關=半透明

                // 開/關 PaintView 的刪除模式（點物件即刪）
                paintView.setVectorDeleteMode(next);

                // 同步外部圖示刪除狀態
                isVectorDeleteMode = next;

                // 更新無障礙描述（讀屏友善）
                try {
                    deleteBtn.setContentDescription(
                            next ? getString(R.string.delete_mode_on) : getString(R.string.delete_mode_off)
                    );
                } catch (Exception ignore) {}

                Toast.makeText(
                        this,
                        next ? "刪除模式開啟：點物件即可刪除" : "刪除模式關閉",
                        Toast.LENGTH_SHORT
                ).show();
            });
        }

        penBtn = findViewById(R.id.pen);
        eraserBtn = findViewById(R.id.eraser);
        textBtn = findViewById(R.id.text);

        drawToolsLayout = findViewById(R.id.drawToolsLayout);
        colorSpinner = findViewById(R.id.colorSpinner);
        textColorSpinner = findViewById(R.id.textColorSpinner);
        strokeSeekBar = findViewById(R.id.strokeSeekBar);
        eraserSeekBar = findViewById(R.id.eraserSeekBar);
        clearButton = findViewById(R.id.clearButton);

        //back = findViewById(R.id.返回);
        home = findViewById(R.id.home);

        //back.setOnClickListener(v -> startActivity(new Intent(this, MainActivity2.class)));
        home.setOnClickListener(v -> startActivity(new Intent(this, MainActivity2.class)));

        loadSettings();

        tacticCommonButton = findViewById(R.id.tacticCommonButton);
        tacticCommonButton.setOnClickListener(v -> {
            Intent intent = new Intent(tactics_board.this, TacticsCategoryActivity.class);
            startActivity(intent);
        });

        penBtn.setOnClickListener(v -> {
            isPickingTextColor = false;
            toggleDrawing();
        });
        eraserBtn.setOnClickListener(v -> {
            isPickingTextColor = false;
            toggleEraser();
        });
        textBtn.setOnClickListener(v -> {
            isPickingTextColor = true;
            isDrawingEnabled = false;
            isEraserMode = false;
            updateDrawToolsVisibility();
            startTextInput();
        });

        clearButton.setOnClickListener(v -> {
            try {
                // 清畫筆
                if (paintView != null) {
                    paintView.clear();
                }

                // 清場上元件（球員、球、戰術）
                if (fieldContainer != null) {
                    for (int i = fieldContainer.getChildCount() - 1; i >= 0; i--) {
                        View child = fieldContainer.getChildAt(i);
                        if (child == null) continue;

                        // 保留畫布本身
                        if (child == paintView) continue;
                        // 保留場地背景
                        if (child.getId() == R.id.courtBackground) continue;

                        fieldContainer.removeViewAt(i);
                    }
                }

                // 清除記錄用的 List
                if (tacticPlacedViews != null) {
                    tacticPlacedViews.clear();
                }
                if (playerIcons != null) {
                    playerIcons.clear();
                }
                if (ballIcons != null) {
                    ballIcons.clear();
                }

                Toast.makeText(this, "已清除所有元件與筆跡", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Log.e("TacticsBoard", "清除時發生錯誤", e);
                Toast.makeText(this,
                        "清除時發生錯誤：" + e.getClass().getSimpleName(),
                        Toast.LENGTH_SHORT
                ).show();
            }
        });

        setupPenColorSpinner();
        setupTextColorSpinner();
        setupStrokeSeekBar();
        setupEraserSeekBar();
        updateDrawToolsVisibility();

        setDraggableFromPool(findViewById(R.id.sample_atk), R.drawable.atkplayer);
        setDraggableFromPool(findViewById(R.id.sample_def), R.drawable.defplayer);
        setDraggableFromPool(findViewById(R.id.sample_ball), R.drawable.basketball);

        String preset = getIntent().getStringExtra(EXTRA_TACTIC_NAME);
        if (preset != null && !preset.isEmpty()) {
            fieldContainer.post(() -> applyPreset(preset));
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String preset = intent.getStringExtra(EXTRA_TACTIC_NAME);
        if (preset != null && !preset.isEmpty()) {
            fieldContainer.post(() -> applyPreset(preset));
        }
    }

    private float[] edgePoint(float cx, float cy, float tx, float ty, float radiusPx) {
        // 向量方向
        float dx = tx - cx;
        float dy = ty - cy;

        float len = (float) Math.hypot(dx, dy);
        if (len < 1f) len = 1f;

        // 從中心沿著方向推出 radiusPx
        float ex = cx + dx / len * radiusPx;
        float ey = cy + dy / len * radiusPx;

        return new float[]{ex, ey};
    }

    private void openSettingsDialog() {
        View view = getLayoutInflater().inflate(R.layout.dialog_board_settings, null);
        CheckBox cbSnap = view.findViewById(R.id.cbSnapGrid);
        EditText etGrid = view.findViewById(R.id.etGridSize);
        EditText etIcon = view.findViewById(R.id.etIconSize);
        CheckBox cbClamp = view.findViewById(R.id.cbClampInside);

        cbSnap.setChecked(settings.snapGrid);
        etGrid.setText(String.valueOf(settings.gridSizeDp));
        etIcon.setText(String.valueOf(settings.iconSizeDp));
        cbClamp.setChecked(settings.clampInside);

        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("戰術板設定")
                .setView(view)
                .setPositiveButton("確定", (d, w) -> {
                    settings.snapGrid = cbSnap.isChecked();
                    try { settings.gridSizeDp = Integer.parseInt(etGrid.getText().toString()); } catch (Exception ignored) {}
                    try { settings.iconSizeDp = Integer.parseInt(etIcon.getText().toString()); } catch (Exception ignored) {}
                    settings.clampInside = cbClamp.isChecked();
                    saveSettings();
                    Toast.makeText(this, "設定已儲存", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void saveSettings() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putBoolean(KEY_SNAP, settings.snapGrid)
                .putInt(KEY_GRID, settings.gridSizeDp)
                .putInt(KEY_ICON, settings.iconSizeDp)
                .putBoolean(KEY_CLAMP, settings.clampInside)
                .apply();
    }

    private void loadSettings() {
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        settings.snapGrid = sp.getBoolean(KEY_SNAP, false);
        settings.gridSizeDp = sp.getInt(KEY_GRID, 24);
        settings.iconSizeDp = sp.getInt(KEY_ICON, 50);
        settings.clampInside = sp.getBoolean(KEY_CLAMP, true);
    }

    // --- 畫筆 / 橡皮擦 ---
    private void toggleDrawing() {
        isDrawingEnabled = !(isDrawingEnabled && !isEraserMode);
        isEraserMode = false;
        paintView.setDrawingEnabled(isDrawingEnabled);
        paintView.setEraserMode(false);
        updateDrawToolsVisibility();
    }

    private void toggleEraser() {
        if (isDrawingEnabled && isEraserMode) {
            isDrawingEnabled = false;
            isEraserMode = false;
        } else {
            isDrawingEnabled = true;
            isEraserMode = true;
        }
        paintView.setDrawingEnabled(isDrawingEnabled);
        paintView.setEraserMode(isEraserMode);
        updateDrawToolsVisibility();
    }

    private void updateDrawToolsVisibility() {
        boolean showTools = isDrawingEnabled || isPickingTextColor;
        drawToolsLayout.setVisibility(showTools ? View.VISIBLE : View.GONE);

        colorSpinner.setVisibility(View.GONE);
        textColorSpinner.setVisibility(View.GONE);
        strokeSeekBar.setVisibility(View.GONE);
        eraserSeekBar.setVisibility(View.GONE);

        if (isPickingTextColor) {
            textColorSpinner.setVisibility(View.VISIBLE);
            return;
        }
        if (isDrawingEnabled && !isEraserMode) {
            colorSpinner.setVisibility(View.VISIBLE);
            strokeSeekBar.setVisibility(View.VISIBLE);
        } else if (isDrawingEnabled) {
            eraserSeekBar.setVisibility(View.VISIBLE);
        }
    }

    private void setupPenColorSpinner() {
        ArrayAdapter<CharSequence> adapter = ArrayAdapter.createFromResource(
                this, R.array.colors, android.R.layout.simple_spinner_item);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        colorSpinner.setAdapter(adapter);

        colorSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (!isEraserMode) {
                    String color = parent.getItemAtPosition(position).toString();
                    paintView.setColor(colorToInt(color));
                }
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
    }

    private View addNumberedPlayerIcon(int drawableRes, int number, float xPercent, float yPercent, String tag) {
        FrameLayout wrapper = new FrameLayout(this);

        int sizePx = dpToPx(PLAYER_ICON_SIZE_DP);
        FrameLayout.LayoutParams wrapperParams =
                new FrameLayout.LayoutParams(sizePx, sizePx);
        wrapper.setLayoutParams(wrapperParams);

        ImageView icon = new ImageView(this);
        icon.setImageResource(drawableRes);
        FrameLayout.LayoutParams iconParams =
                new FrameLayout.LayoutParams(sizePx, sizePx);
        icon.setLayoutParams(iconParams);
        wrapper.addView(icon);

        TextView tv = new TextView(this);
        tv.setText(String.valueOf(number));
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(14);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setLayoutParams(new FrameLayout.LayoutParams(sizePx, sizePx));
        wrapper.addView(tv);

        // 只加一次，不要重複
        fieldContainer.addView(wrapper);

        wrapper.post(() -> placeInPercent(wrapper, xPercent, yPercent));

        enableDragNoRestriction(wrapper);

        return wrapper;
    }

    private void placeInPercent(View v, float xPercent, float yPercent) {
        int cx = (int)(xPercent * fieldContainer.getWidth());
        int cy = (int)(yPercent * fieldContainer.getHeight());

        v.setX(cx - v.getWidth() / 2f);
        v.setY(cy - v.getHeight() / 2f);
    }

    private void setupTextColorSpinner() {
        ArrayAdapter<CharSequence> adapter = ArrayAdapter.createFromResource(
                this, R.array.colors, android.R.layout.simple_spinner_item);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        textColorSpinner.setAdapter(adapter);

        textColorSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (isPickingTextColor) {
                    currentTextColor = colorToInt(parent.getItemAtPosition(position).toString());
                }
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
    }

    private int colorToInt(String colorName) {
        switch (colorName) {
            case "Red": return Color.RED;
            case "Blue": return Color.BLUE;
            case "Green": return Color.GREEN;
            default: return Color.BLACK;
        }
    }

    private void setupStrokeSeekBar() {
        strokeSeekBar.setProgress(10);
        strokeSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                paintView.setStrokeWidth(progress);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
    }

    private void setupEraserSeekBar() {
        eraserSeekBar.setProgress(30);
        eraserSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (isEraserMode) paintView.setEraserWidth(progress);

            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
    }

    // --- 文字輸入 & 編輯 ---
    private void startTextInput() {
        inputText = new EditText(this);
        inputText.setHint("輸入文字...");
        inputText.setTextColor(currentTextColor);
        inputText.setTextSize(16);
        inputText.setBackgroundColor(Color.TRANSPARENT);
        inputText.setSingleLine(true);
        inputText.setImeOptions(EditorInfo.IME_ACTION_DONE);

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT);
        params.leftMargin = 100;
        params.topMargin = 100;
        inputText.setLayoutParams(params);

        fieldContainer.addView(inputText);
        inputText.requestFocus();

        inputText.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE ||
                    (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                String text = inputText.getText().toString().trim();
                if (!text.isEmpty()) {
                    TextView tv = new TextView(this);
                    tv.setText(text);
                    tv.setTextColor(currentTextColor);
                    tv.setTextSize(16);
                    tv.setBackgroundColor(Color.TRANSPARENT);
                    tv.setX(inputText.getX());
                    tv.setY(inputText.getY());

                    FrameLayout.LayoutParams tvParams = new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            FrameLayout.LayoutParams.WRAP_CONTENT);
                    tv.setLayoutParams(tvParams);

                    setDoubleClickToEdit(tv);
                    fieldContainer.addView(tv);
                }
                fieldContainer.removeView(inputText);
                inputText = null;
                isPickingTextColor = false;
                updateDrawToolsVisibility();
                return true;
            }
            return false;
        });
    }

    private void setDoubleClickToEdit(TextView textView) {
        GestureDetector gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDoubleTap(MotionEvent e) {
                EditText edit = new EditText(tactics_board.this);
                edit.setText(textView.getText());
                edit.setTextColor(textView.getCurrentTextColor());
                edit.setTextSize(16);
                edit.setBackgroundColor(Color.TRANSPARENT);
                edit.setSingleLine(true);
                edit.setImeOptions(EditorInfo.IME_ACTION_DONE);

                FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT);
                params.leftMargin = (int) textView.getX();
                params.topMargin = (int) textView.getY();
                edit.setLayoutParams(params);

                fieldContainer.removeView(textView);
                fieldContainer.addView(edit);
                edit.requestFocus();

                edit.setOnEditorActionListener((v1, actionId, event) -> {
                    if (actionId == EditorInfo.IME_ACTION_DONE ||
                            (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                        String newText = edit.getText().toString().trim();
                        if (!newText.isEmpty()) {
                            TextView newTextView = new TextView(tactics_board.this);
                            newTextView.setText(newText);
                            newTextView.setTextColor(edit.getCurrentTextColor());
                            newTextView.setTextSize(16);
                            newTextView.setBackgroundColor(Color.TRANSPARENT);
                            newTextView.setX(edit.getX());
                            newTextView.setY(edit.getY());

                            FrameLayout.LayoutParams tvParams = new FrameLayout.LayoutParams(
                                    FrameLayout.LayoutParams.WRAP_CONTENT,
                                    FrameLayout.LayoutParams.WRAP_CONTENT);
                            newTextView.setLayoutParams(tvParams);

                            setDoubleClickToEdit(newTextView);
                            fieldContainer.addView(newTextView);
                        }
                        fieldContainer.removeView(edit);
                        return true;
                    }
                    return false;
                });
                return true;
            }
        });

        textView.setOnTouchListener(new View.OnTouchListener() {
            float dX, dY;
            @Override public boolean onTouch(View v, MotionEvent event) {
                boolean gestureHandled = gestureDetector.onTouchEvent(event);
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:

                        // ✅ 刪除模式：點一下場上的球員/球就移除（文字也一併支援）
                        if (isVectorDeleteMode) {
                            fieldContainer.removeView(v);
                            tacticPlacedViews.remove(v);
                            playerIcons.remove(v);
                            ballIcons.remove(v);
                            // v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                            return true;
                        }
                        dX = v.getX() - event.getRawX();
                        dY = v.getY() - event.getRawY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        v.setX(event.getRawX() + dX);
                        v.setY(event.getRawY() + dY);
                        return true;
                }
                return gestureHandled;
            }
        });
    }

    // --- 圖示拖曳與產生 ---
    @SuppressLint("ClickableViewAccessibility")
    private void setDraggableFromPool(ImageView sourceButton, int drawableRes) {
        sourceButton.setOnTouchListener((v, event) -> {
            if (isDrawingEnabled) return false;

            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                boolean isBall = (drawableRes == R.drawable.basketball);
                int sizePx = dpToPx(isBall ? BALL_ICON_SIZE_DP : PLAYER_ICON_SIZE_DP);

                int w = fieldContainer.getWidth();
                int h = fieldContainer.getHeight();

                float localX = w / 2f - sizePx / 2f;
                float localY = h / 2f - sizePx / 2f;


                float[] p = clampAndSnap(localX, localY, sizePx, sizePx);
                PointF safe = findNonOverlappingStart(p[0], p[1], sizePx, sizePx);

                // === 用 FrameLayout 包一個 icon + 號碼（球就只有 icon） ===
                FrameLayout wrapper = new FrameLayout(this);
                FrameLayout.LayoutParams wrapperLp =
                        new FrameLayout.LayoutParams(sizePx, sizePx);
                wrapper.setLayoutParams(wrapperLp);
                wrapper.setX(safe.x);
                wrapper.setY(safe.y);

                ImageView icon = new ImageView(this);
                icon.setImageResource(drawableRes);
                FrameLayout.LayoutParams iconLp =
                        new FrameLayout.LayoutParams(sizePx, sizePx);
                icon.setLayoutParams(iconLp);
                wrapper.addView(icon);

                TextView numberTv = null;
                if (!isBall) {
                    numberTv = new TextView(this);
                    numberTv.setText(""); // 等等用 Dialog 設定
                    numberTv.setTextColor(Color.WHITE);
                    numberTv.setTextSize(14);
                    numberTv.setTypeface(Typeface.DEFAULT_BOLD);
                    numberTv.setGravity(Gravity.CENTER);
                    numberTv.setLayoutParams(
                            new FrameLayout.LayoutParams(sizePx, sizePx)
                    );
                    wrapper.addView(numberTv);
                }

                wrapper.setTag(isBall ? "ball" : "player");
                wrapper.setTag(R.id.tag_drawable_res, drawableRes);

                fieldContainer.addView(wrapper);
                tacticPlacedViews.add(wrapper);
                if (isBall) {
                    ballIcons.add(wrapper);
                } else {
                    playerIcons.add(wrapper);
                }

                // 之後拖曳都只動 wrapper，不會再跳號碼
                enableDragNoRestriction(wrapper);
                enableLongPressDelete(wrapper);

                // 第一次從池子拉出「球員」才跳號碼 Dialog，球不會
                if (!isBall && numberTv != null) {
                    showJerseyNumberDialog(numberTv);
                }

                return true;
            }
            return false;
        });
    }

    // 第一次拉出球員時選 1~5 號，白色粗體顯示在圖示上
    private void showJerseyNumberDialog(TextView target) {
        final String[] nums = {"1", "2", "3", "4", "5"};

        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("選擇球員號碼")
                .setItems(nums, (dialog, which) -> {
                    if (which >= 0 && which < nums.length) {
                        target.setText(nums[which]);
                    }
                })
                .setCancelable(true)
                .show();
    }

    private void enableDragNoRestriction(View view) {
        final int w = view.getLayoutParams().width;
        final int h = view.getLayoutParams().height;

        view.setOnTouchListener(new View.OnTouchListener() {
            float dX, dY;
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (isDrawingEnabled) return false;
                int[] loc = new int[2];
                fieldContainer.getLocationOnScreen(loc);
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        // ✅ 刪除模式：點一下場上的球員/球就移除
                        if (isVectorDeleteMode) {
                            fieldContainer.removeView(v);
                            tacticPlacedViews.remove(v);
                            playerIcons.remove(v);
                            ballIcons.remove(v);
                            // v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                            return true;
                        }

                        v.bringToFront();
                        fieldContainer.invalidate();
                        float localX = e.getRawX() - loc[0];
                        float localY = e.getRawY() - loc[1];
                        dX = v.getX() - localX;
                        dY = v.getY() - localY;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float nx = (e.getRawX() - loc[0]) + dX;
                        float ny = (e.getRawY() - loc[1]) + dY;
                        float[] p = clampAndSnap(nx, ny, w, h);
                        v.setX(p[0]);
                        v.setY(p[1]);
                        return true;
                    case MotionEvent.ACTION_UP:
                        return true;
                }
                return false;
            }
        });
    }

    private void enableLongPressDelete(View v) {
        v.setOnLongClickListener(view -> {
            fieldContainer.removeView(view);
            tacticPlacedViews.remove(view);
            playerIcons.remove(view);
            ballIcons.remove(view);
            return true;
        });
    }

    // 用二次貝茲曲線取樣，最後用既有的 drawPolylinePercent 畫出平滑圓弧
    private void drawSmoothArcPercent(int color, float strokeDp, boolean arrowAtEnd,
                                      float sx, float sy,  // 起點
                                      float cx, float cy,  // 控制點（決定弧線最低點/方向）
                                      float ex, float ey)  // 終點
    {
        final int N = 16; // 取樣越多越平滑
        float[] pts = new float[(N + 1) * 2];
        for (int i = 0; i <= N; i++) {
            float t = i / (float) N;
            float u = 1f - t;
            float x = u * u * sx + 2f * u * t * cx + t * t * ex;
            float y = u * u * sy + 2f * u * t * cy + t * t * ey;
            pts[i * 2] = x;
            pts[i * 2 + 1] = y;
        }
        // 起點不畫箭頭，尾端是否畫箭頭由參數決定
        drawPolylinePercent(color, strokeDp, false, arrowAtEnd, pts);
    }

    private float[] clampAndSnap(float x, float y, int w, int h) {
        if (settings.snapGrid) {
            int g = dpToPx(settings.gridSizeDp);
            if (g > 0) {
                x = Math.round(x / g) * g;
                y = Math.round(y / g) * g;
            }
        }
        if (settings.clampInside) {
            float maxX = fieldContainer.getWidth() - w;
            float maxY = fieldContainer.getHeight() - h;
            x = Math.max(0, Math.min(x, maxX));
            y = Math.max(0, Math.min(y, maxY));
        }
        return new float[]{x, y};
    }

    private int dpToPx(float dp) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, getResources().getDisplayMetrics());
    }

    private PointF findNonOverlappingStart(float x, float y, int w, int h) {
        if (!willOverlap(x, y, w, h)) return new PointF(x, y);
        int step = dpToPx(START_SEARCH_STEP_DP);
        int maxR = dpToPx(START_SEARCH_MAX_DP);

        int rings = 0;
        float cx = x, cy = y;
        int len = step;

        while (rings < START_SEARCH_RINGS && len <= maxR) {
            for (int i = 0; i < len; i += step) { cx += step; float[] p = clampAndSnap(cx, cy, w, h); if (!willOverlap(p[0], p[1], w, h)) return new PointF(p[0], p[1]); }
            for (int i = 0; i < len; i += step) { cy += step; float[] p = clampAndSnap(cx, cy, w, h); if (!willOverlap(p[0], p[1], w, h)) return new PointF(p[0], p[1]); }
            len += step;
            for (int i = 0; i < len; i += step) { cx -= step; float[] p = clampAndSnap(cx, cy, w, h); if (!willOverlap(p[0], p[1], w, h)) return new PointF(p[0], p[1]); }
            for (int i = 0; i < len; i += step) { cy -= step; float[] p = clampAndSnap(cx, cy, w, h); if (!willOverlap(p[0], p[1], w, h)) return new PointF(p[0], p[1]); }
            len += step;
            rings++;
        }
        return new PointF(x, y);
    }

    private boolean willOverlap(float x, float y, int w, int h) {
        RectF rect = new RectF(x, y, x + w, y + h);
        for (View pv : playerIcons) if (intersects(rect, pv)) return true;
        for (View bv : ballIcons) if (intersects(rect, bv)) return true;
        return false;
    }

    private boolean intersects(RectF rect, View v) {
        if (v.getParent() == null) return false;
        RectF vr = new RectF(v.getX(), v.getY(), v.getX() + v.getWidth(), v.getY() + v.getHeight());
        return RectF.intersects(rect, vr);
    }

    // ====== 基本畫線工具（修正版） ======
    // 單向箭頭（支援虛線）
    private void drawArrowPercent(int color, float strokeDp, boolean dashed,
                                  float sxP, float syP, float exP, float eyP) {
        int w = paintView.getWidth(), h = paintView.getHeight();
        if (w == 0 || h == 0) {
            paintView.post(() -> drawArrowPercent(color, strokeDp, dashed, sxP, syP, exP, eyP));
            return;
        }
        float sx = w * sxP, sy = h * syP, ex = w * exP, ey = h * eyP;

        // 用支援虛線與箭頭端點的 API
        // headAtStart = false, headAtEnd = true（只在終點畫箭頭）
        paintView.addAutoArrow(sx, sy, ex, ey, color, dpToPx(strokeDp), dashed, false, true);
    }

    private void drawDoubleArrowPercent(int color, float strokeDp, boolean dashed,
                                        float sxP, float syP, float exP, float eyP) {
        int w = paintView.getWidth(), h = paintView.getHeight();
        if (w == 0 || h == 0) {
            paintView.post(() -> drawDoubleArrowPercent(color, strokeDp, dashed, sxP, syP, exP, eyP));
            return;
        }
        float sx = w * sxP, sy = h * syP, ex = w * exP, ey = h * eyP;
        paintView.addAutoArrow(sx, sy, ex, ey, color, dpToPx(strokeDp), dashed, true, true);
    }

    // ====== 運球波浪線：起點/終點固定；均勻波長；中段沿法向下垂；箭頭交給 PaintView ======
    private void drawDribbleWavePercent(int color, float strokeDp, boolean dashed,
                                        float sxP, float syP, float exP, float eyP,
                                        int cycles, float amplitudeDp) {

        final float cycleMul = 1.2f;
        final float ampMul = 0.85f;
        final float CENTER_SAG_DP = 44f;   // 中段下垂量（沿法向）
        final float RETRACT_END_PX = 0f;   // 終點不縮回

        int w = paintView.getWidth(), h = paintView.getHeight();
        if (w == 0 || h == 0) {
            paintView.post(() -> drawDribbleWavePercent(color, strokeDp, dashed,
                    sxP, syP, exP, eyP, cycles, amplitudeDp));
            return;
        }

        // 固定起訖點
        float sx = w * sxP, sy = h * syP;
        float ex = w * exP, ey = h * eyP;

        float dx = ex - sx, dy = ey - sy;
        float len = (float) Math.hypot(dx, dy);
        if (len < 1f) return;

        // 主/法向
        float ux = dx / len,  uy = dy / len;
        float nx = -uy,       ny =  ux;

        float exDraw = ex - ux * RETRACT_END_PX;
        float eyDraw = ey - uy * RETRACT_END_PX;
        float tEnd   = 1f - (RETRACT_END_PX / Math.max(1f, len));

        // 均勻鋪滿 0..1，確保每段波長一致
        float ampPx          = dpToPx(Math.max(1f, amplitudeDp * ampMul));
        int   cyclesEff      = Math.max(1, Math.round(cycles * cycleMul));
        int   pointsPerCycle = 20;
        int   totalPoints    = Math.max(2, cyclesEff * pointsPerCycle);
        float sagPx          = dpToPx(CENTER_SAG_DP);

        List<PointF> pts = new ArrayList<>(totalPoints + 1);
        for (int i = 0; i <= totalPoints; i++) {
            float u = i / (float) totalPoints;   // 0..1（可見區段）
            float t = u * tEnd;                  // 映回直線參數

            // 中心線（加法向下垂）
            float baseX = sx + dx * t;
            float baseY = sy + dy * t;

            float bell = 4f * u * (1f - u);      // 兩端 0，中段最大
            float centerSag = bell * sagPx;      // 沿法向的下垂

            // 正弦波沿法向繞著下垂中心線擺動
            double angle = 2.0 * Math.PI * cyclesEff * u;
            float wave = (float) Math.sin(angle) * ampPx;

            float offset = centerSag + wave;
            float px = baseX + nx * offset;
            float py = baseY + ny * offset;

            pts.add(new PointF(px, py));
        }

        // 錨定兩端
        pts.set(0, new PointF(sx, sy));
        pts.set(pts.size() - 1, new PointF(exDraw, eyDraw));

        float strokePx = dpToPx(strokeDp);

        // 讓 PaintView 自動畫箭頭（拖曳時會保持對準）
        paintView.addAutoPolyline(pts, color, strokePx, dashed, /*withArrow=*/true);

        // 更新「最後尖端與方向」給後續虛線使用（用 (n-3)->(n-1) 比較穩定）
        if (pts.size() > 3) {
            int n = pts.size();
            PointF tip  = pts.get(n - 1);
            PointF base = pts.get(n - 3);
            float vx = tip.x - base.x, vy = tip.y - base.y;
            float vlen = (float) Math.hypot(vx, vy);
            if (vlen > 1f) {
                lastDribbleTipPx = new PointF(tip.x, tip.y);
                lastDribbleDirX = vx / vlen;
                lastDribbleDirY = vy / vlen;
            }
        }
    }

    // 兩端留空隙 + 雙向箭頭
    private void drawDoubleArrowPercentGap(int color, float strokeDp, boolean dashed,
                                           float sxP, float syP, float exP, float eyP,
                                           float gapStartDp, float gapEndDp) {
        int w = paintView.getWidth(), h = paintView.getHeight();
        if (w == 0 || h == 0) {
            paintView.post(() -> drawDoubleArrowPercentGap(
                    color, strokeDp, dashed, sxP, syP, exP, eyP, gapStartDp, gapEndDp));
            return;
        }
        float sx = w * sxP, sy = h * syP;
        float ex = w * exP, ey = h * eyP;

        float dx = ex - sx, dy = ey - sy;
        float len = (float) Math.hypot(dx, dy);
        if (len > 1f) {
            float ux = dx / len, uy = dy / len;
            float gs = dpToPx(gapStartDp);
            float ge = dpToPx(gapEndDp);
            sx += ux * gs; sy += uy * gs;
            ex -= ux * ge; ey -= uy * ge;
        }
        paintView.addAutoArrow(sx, sy, ex, ey, color, dpToPx(strokeDp), dashed, true, true);
    }

    // 無球者弧線（Quadratic/Cubic）仍保留方法，暫不呼叫
    private void drawOffballCurvePercent(int color, float strokeDp, boolean dashed,
                                         float sxP, float syP, float cxP, float cyP, float exP, float eyP) { /* ...未動，略 */ }

    private void drawOffballCubicPercent(int color, float strokeDp, boolean dashed,
                                         float sxP, float syP, float c1xP, float c1yP, float c2xP, float c2yP, float exP, float eyP) { /* ...未動，略 */ }

    // ====== 虛線：起點＝波浪終點，留一點空隙；終點不延長 ======
    private void drawDashedArrowFromLastTipToPercent(int color, float strokeDp, float exP, float eyP) {
        if (lastDribbleTipPx == null) return;

        final float gapPx = dpToPx(5);     // 空隙大小
        final float strokePx = dpToPx(strokeDp);

        float sx = lastDribbleTipPx.x + lastDribbleDirX * gapPx;
        float sy = lastDribbleTipPx.y + lastDribbleDirY * gapPx;

        int w = paintView.getWidth(), h = paintView.getHeight();
        if (w == 0 || h == 0) return;
        float ex = w * exP, ey = h * eyP;

        List<PointF> seg = java.util.Arrays.asList(new PointF(sx, sy), new PointF(ex, ey));
        paintView.addAutoPolyline(seg, color, strokePx, true, false);

        float vx = ex - sx, vy = ey - sy;
        float vlen = (float) Math.hypot(vx, vy);
        if (vlen < 1f) return;

        float dirX = vx / vlen, dirY = vy / vlen;
        float perpX = -dirY, perpY = dirX;
        final float headLen = dpToPx(18), headWidth = dpToPx(8);

        PointF left = new PointF(ex - dirX * headLen + perpX * (headWidth * 0.5f),
                ey - dirY * headLen + perpY * (headWidth * 0.5f));
        PointF right = new PointF(ex - dirX * headLen - perpX * (headWidth * 0.5f),
                ey - dirY * headLen - perpY * (headWidth * 0.5f));

        List<PointF> headL = java.util.Arrays.asList(new PointF(ex, ey), left);
        List<PointF> headR = java.util.Arrays.asList(new PointF(ex, ey), right);
        paintView.addAutoPolyline(headL, color, strokePx, false, false);
        paintView.addAutoPolyline(headR, color, strokePx, false, false);
    }

    private void drawPolylinePercent(int color, float strokeDp, boolean dashed, boolean arrowAtEnd,
                                     float... xyP) {
        int w = paintView.getWidth(), h = paintView.getHeight();
        if (w == 0 || h == 0) {
            paintView.post(() -> drawPolylinePercent(color, strokeDp, dashed, arrowAtEnd, xyP));
            return;
        }
        List<PointF> pts = new ArrayList<>();
        for (int i = 0; i + 1 < xyP.length; i += 2) {
            pts.add(new PointF(w * xyP[i], h * xyP[i + 1]));
        }
        paintView.addAutoPolyline(pts, color, dpToPx(strokeDp), dashed, arrowAtEnd);
    }

    // 用二次貝茲曲線取樣，並可臨時放大箭頭頭
    private void drawSmoothArcPercentWithArrowScale(
            int color, float strokeDp, float arrowScale,
            float sx, float sy,   // 起點
            float cx, float cy,   // 控制點（弧線最低點/外點）
            float ex, float ey    // 終點
    ) {
        final int N = 20; // 取樣越多越平滑
        float[] pts = new float[(N + 1) * 2];
        for (int i = 0; i <= N; i++) {
            float t = i / (float) N;
            float u = 1f - t;
            float x = u * u * sx + 2f * u * t * cx + t * t * ex;
            float y = u * u * sy + 2f * u * t * cy + t * t * ey;
            pts[i * 2]     = x;
            pts[i * 2 + 1] = y;
        }

        // 嘗試放大箭頭（若 PaintView 支援 setArrowScale）
        try { paintView.setArrowScale(arrowScale); } catch (Throwable ignored) {}

        // 起點不畫箭頭，終點畫箭頭（會套用上面的 arrowScale）
        drawPolylinePercent(color, strokeDp, false, true, pts);

        // 還原箭頭縮放
        try { paintView.setArrowScale(1.0f); } catch (Throwable ignored) {}
    }

    // 計算二次貝茲曲線在 t∈[0,1] 的點與切線
    private float[] quadBezierPoint(float t, float sx, float sy, float cx, float cy, float ex, float ey) {
        float u = 1f - t;
        float x = u*u*sx + 2f*u*t*cx + t*t*ex;
        float y = u*u*sy + 2f*u*t*cy + t*t*ey;
        return new float[]{x, y};
    }
    private float[] quadBezierTangent(float t, float sx, float sy, float cx, float cy, float ex, float ey) {
        float dx = 2f*(1f - t)*(cx - sx) + 2f*t*(ex - cx);
        float dy = 2f*(1f - t)*(cy - sy) + 2f*t*(ey - cy); // ← 修正
        return new float[]{dx, dy};
    }

    private void addDefenderFixed(@DrawableRes int resId, float xP, float yP) {
        int size = dpToPx(PLAYER_ICON_SIZE_DP);
        ImageView iv = new ImageView(this);
        iv.setImageResource(resId);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(size, size);
        fieldContainer.addView(iv, lp);

        fieldContainer.post(() -> {
            float x = xP * fieldContainer.getWidth() - size/2f;
            float y = yP * fieldContainer.getHeight() - size/2f;
            iv.setX(x);
            iv.setY(y);
        });

        enableDragNoRestriction(iv);
        tacticPlacedViews.add(iv);
        playerIcons.add(iv);
    }

    // ====== 擺圖示（初次擺位避免重疊） ======
    private void addIconPercent(@DrawableRes int resId, float xPercent, float yPercent, String tag) {
        // 修正：只看圖檔是否是 basketball
        boolean isBall = (resId == R.drawable.basketball);
        int size = dpToPx(isBall ? BALL_ICON_SIZE_DP : PLAYER_ICON_SIZE_DP);

        ImageView iv = new ImageView(this);
        iv.setImageResource(resId);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(size, size);

        int w = fieldContainer.getWidth();
        int h = fieldContainer.getHeight();
        if (w == 0 || h == 0) {
            new Handler(Looper.getMainLooper()).postDelayed(
                    () -> addIconPercent(resId, xPercent, yPercent, tag), 16);
            return;
        }

        float x = w * xPercent - size / 2f;
        float y = h * yPercent - size / 2f;

        float[] p = clampAndSnap(x, y, size, size);
        PointF safe = findNonOverlappingStart(p[0], p[1], size, size);

        iv.setX(safe.x);
        iv.setY(safe.y);
        iv.setTag(isBall ? "ball" : "player");

        fieldContainer.addView(iv, lp);
        enableDragNoRestriction(iv);
        enableLongPressDelete(iv);

        tacticPlacedViews.add(iv);
        if (isBall) ballIcons.add(iv); else playerIcons.add(iv);
    }

    // ====== 套用戰術 ======
    private void applyPreset(String rawName) {
        // 清除先前擺放的圖示
        for (View v : new ArrayList<>(tacticPlacedViews)) {
            fieldContainer.removeView(v);
            playerIcons.remove(v);
            ballIcons.remove(v);
        }
        tacticPlacedViews.clear();
        paintView.clearAutoGraphics();

        int w = fieldContainer.getWidth(), h = fieldContainer.getHeight();
        if (w == 0 || h == 0) {
            fieldContainer.post(() -> applyPreset(rawName));
            return;
        }

        // 原始名稱處理
        String name = (rawName == null ? "" : rawName).trim().toLowerCase();
        String key = name.replace(" ", "").replace("-", "").replace("–", "");

        // ====== 戰術名稱 → key 映射 ======

        if ((name.contains("pick") && name.contains("roll"))
                || (key.contains("pnr") && !key.contains("spain"))
                || (name.contains("擋拆") && !name.contains("西班牙"))) {

            key = "pickandroll";

        } else if ((name.contains("box") && (name.contains("one") || name.contains("1")))
                || name.contains("箱形")
                || name.contains("一盯")) {

            key = "boxandone";

        } else if (name.matches(".*2\\s*[-–]?\\s*3.*")
                || name.contains("2-3")
                || name.contains("區域")
                || name.contains("zone")) {

            key = "23zone";

        } else if ((name.contains("give") && name.contains("go"))
                || key.contains("give&go")
                || name.contains("傳切")) {

            key = "giveandgo";

        } else if (name.contains("triangle")
                || name.contains("三角進攻")
                || name.contains("triple-post")) {

            key = "triangle";

        } else if (name.equals("盯人防守")
                || name.contains("人盯人") && !name.contains("全場")
                || key.contains("man") && !key.contains("fullcourt")) {

            key = "mantoman";

        } else if (name.contains("horns")
                || name.contains("牛角")
                || name.contains("雙角")
                || name.contains("高位兩側")) {

            key = "horns";

        } else if (name.contains("spain")
                || name.contains("spanish")
                || name.contains("西班牙")
                || name.contains("spainpnr")) {

            key = "spainpnr";

        } else if (name.contains("電梯")
                || name.contains("elevator")
                || name.contains("電梯門")) {

            key = "elevator";

        } else if (name.contains("全場人盯人")
                || name.contains("full court man")
                || name.contains("fullcourtman")) {

            key = "fullcourtman";

        } else if (name.contains("1-2-1-1")
                || name.contains("菱形")
                || name.contains("diamond press")
                || name.contains("diamond")) {

            key = "diamondpress";

        } else if (name.contains("三角二人")
                || name.contains("triangle-and-two")
                || name.contains("triangle and two")
                || name.contains("triangle2")) {

            key = "triangleandtwo";
        }


        switch (key) {

            case "pickandroll": {

                // ── 統一下移量
                final float offset = 0.03f;

                // ⭐ 新增的微調量：2號球員往下
                final float screenerExtra = 0.02f;

                // ── 兩名球員與球位置（% 座標）★ PG 不動，2號球員加 screenerExtra
                final float pgx = 0.48f, pgy = 0.35f + offset;
                final float screenerX = 0.66f, screenerY = 0.10f + offset + screenerExtra;

                final float screenerIconX = screenerX + 0.02f;
                final float screenerIconY = screenerY - 0.015f;

                // 先放球員
                addNumberedPlayerIcon(R.drawable.atkplayer, 1, pgx, pgy, "PG(1)");
                addNumberedPlayerIcon(R.drawable.atkplayer, 2, screenerIconX, screenerIconY, "C(5)");

                // ⭐⭐⭐ 球的位置（跟著 PG 走，自然往下）
                fieldContainer.post(() -> {

                    float iconHalfPx = dpToPx(PLAYER_ICON_SIZE_DP) / 2f;

                    float atkCenterXPx = pgx * fieldContainer.getWidth();
                    float atkCenterYPx = pgy * fieldContainer.getHeight();

                    float offsetPx = iconHalfPx * 1.10f;
                    float ballXPx = atkCenterXPx + offsetPx;
                    float ballYPx = atkCenterYPx + offsetPx;

                    float ballX = ballXPx / fieldContainer.getWidth();
                    float ballY = ballYPx / fieldContainer.getHeight();

                    addIconPercent(R.drawable.basketball, ballX, ballY, "Ball");
                });

                // ====== 以下畫線（全部 Y 下移 offset）======

                final int lineColor = Color.BLACK;
                final float strokeDp = 4f;

                // ★ 波浪線起點（紅點右側）
                float playerPx = pgx * fieldContainer.getWidth();
                float iconHalfPx = dpToPx(PLAYER_ICON_SIZE_DP) / 2f;

                float waveStartXPx = playerPx + iconHalfPx;
                float waveStartX = waveStartXPx / fieldContainer.getWidth();
                float waveStartY = pgy;

                // 波浪線終點（跟著 screenerY 一起下移）
                final float driveEndX = screenerX + 0.05f;
                final float driveEndY = screenerY + 0.07f;

                try { paintView.setArrowScale(0.001f); } catch (Throwable ignored) {}
                final float waveStrokeDp = 2.7f;

                drawDribbleWavePercent(
                        lineColor,
                        waveStrokeDp,
                        false,
                        waveStartX, waveStartY,
                        driveEndX, driveEndY,
                        7, 10f
                );

                paintView.post(() -> {
                    try { paintView.setArrowScale(1.0f); } catch (Throwable ignored) {}
                });

                // 弧線（三個點全部 Y + offset，★起點跟著 screenerY + screenerExtra）
                final float cx = 0.52f, cy = 0.485f + offset;
                final float ex = 0.500f, ey = 0.105f + offset;

                try { paintView.setArrowScale(2.5f); } catch (Throwable ignored) {}
                drawSmoothArcPercent(
                        lineColor,
                        3.5f,
                        true,
                        screenerX, screenerY,   // ← ★ 這裡已隨 2 號球員下移
                        cx, cy,
                        ex, ey
                );
                paintView.post(() -> {
                    try { paintView.setArrowScale(1.0f); } catch (Throwable ignored) {}
                });

                // 擋拆線
                {
                    float t = 0.5f;
                    float[] p = quadBezierPoint(t, screenerX, screenerY, cx, cy, ex, ey);
                    float[] tg = quadBezierTangent(t, screenerX, screenerY, cx, cy, ex, ey);

                    float len = (float)Math.hypot(tg[0], tg[1]);
                    float nx = 0f, ny = 0f;
                    if (len > 1e-6f) { nx = -tg[1]/len; ny = tg[0]/len; }

                    float half = 0.02f;
                    float x1 = p[0] - nx * half, y1 = p[1] - ny * half;
                    float x2 = p[0] + nx * half, y2 = p[1] + ny * half;

                    drawPolylinePercent(lineColor, 3f, false, false, x1, y1, x2, y2);
                }

                // 虛線傳球（保持原樣）
                final float passEndX = 0.60f;
                final float passEndY = 0.10f + offset;

                if (lastDribbleTipPx != null) {

                    final float retreat = dpToPx(3f);

                    float sxPx = lastDribbleTipPx.x - lastDribbleDirX * retreat;
                    float syPx = lastDribbleTipPx.y - lastDribbleDirY * retreat;

                    sxPx -= lastDribbleDirX * dpToPx(0.5f);
                    syPx -= lastDribbleDirY * dpToPx(0.5f);

                    float sxP = sxPx / Math.max(1f, (float) paintView.getWidth());
                    float syP = syPx / Math.max(1f, (float) paintView.getHeight());

                    drawArrowPercent(Color.BLACK, 4f, true,
                            sxP, syP,
                            passEndX, passEndY);
                }

                break;
            }


            case "giveandgo": {

                // === 下移量 ===
                final float offset = 0.04f;

                // === 改良後擺位（全部 Y + offset）===
                final float p1x  = 0.49f;
                final float p1y  = 0.305f + offset;

                // 2 號不動（右側接球者）→ 加 offset
                final float p2x  = 0.80f;
                final float p2y  = 0.240f + offset;

                // 籃框位置（同樣下移）
                final float rimX = 0.50f;
                final float rimY = 0.085f + offset;

                // 先放兩名球員
                addNumberedPlayerIcon(R.drawable.atkplayer, 1, p1x, p1y, "BallHandler");
                addNumberedPlayerIcon(R.drawable.atkplayer, 2, p2x, p2y, "WingStrong");

                // === 球：右下角，跟著 P1 新位置 ===
                fieldContainer.post(() -> {

                    float iconHalfPx = dpToPx(PLAYER_ICON_SIZE_DP) / 2f;

                    // 球員 1 中心 (px)
                    float c1x = p1x * fieldContainer.getWidth();
                    float c1y = p1y * fieldContainer.getHeight();

                    // 球偏移（右下）
                    float offsetPx = iconHalfPx * 1.20f;
                    float ballXPx = c1x + offsetPx;
                    float ballYPx = c1y + offsetPx;

                    float ballX = ballXPx / fieldContainer.getWidth();
                    float ballY = ballYPx / fieldContainer.getHeight();

                    addIconPercent(R.drawable.basketball, ballX, ballY, "Ball");
                });

                final int C = Color.BLACK;

                // 1 → 2 傳球（虛線）★ Y + offset 已在上面套用
                drawArrowPercent(C, 3f, true,
                        p1x, p1y,
                        p2x - 0.015f, p2y + 0.010f);

                // 1 → 籃框 切入（實線）
                drawArrowPercent(C, 4f, false,
                        p1x, p1y,
                        rimX, rimY);

                // 2 → 籃框 回傳（虛線）
                drawArrowPercent(C, 3f, true,
                        p2x, p2y,
                        rimX + 0.010f, rimY + 0.005f);

                break;
            }

            case "triangle": {

                // === 下移量 ===
                final float offset = 0.02f;

                // === 球員定位（1、3 不動；2、4、5 下移 offset）===
                final float p1x = 0.16f, p1y = 0.35f;
                final float p3x = 0.30f, p3y = 0.18f;
                final float p4x = 0.41f, p4y = 0.34f + offset;   // ★下移
                final float p2x = 0.64f, p2y = 0.21f + offset;   // ★下移
                final float p5x = 0.72f, p5y = 0.30f + offset;   // ★下移

                // 球員 (帶編號)
                addNumberedPlayerIcon(R.drawable.atkplayer, 1, p1x, p1y, "P1");
                addNumberedPlayerIcon(R.drawable.atkplayer, 3, p3x, p3y, "P3");
                addNumberedPlayerIcon(R.drawable.atkplayer, 4, p4x, p4y, "P4"); // ★下移後
                addNumberedPlayerIcon(R.drawable.atkplayer, 2, p2x, p2y, "P2"); // ★下移後
                addNumberedPlayerIcon(R.drawable.atkplayer, 5, p5x, p5y, "P5"); // ★下移後

                // 球位置：放 3 號右側（P3 不動 → 球位置不需要改）
                fieldContainer.post(() -> {
                    float r = dpToPx(PLAYER_ICON_SIZE_DP) / 2f;
                    float px = p3x * fieldContainer.getWidth();
                    float py = p3y * fieldContainer.getHeight();

                    float ballXP = (px + r * 1.25f) / fieldContainer.getWidth();
                    float ballYP = (py + r * 0.35f) / fieldContainer.getHeight();

                    addIconPercent(R.drawable.basketball, ballXP, ballYP, "Ball");
                });

                final int C = Color.BLACK;
                float r = dpToPx(PLAYER_ICON_SIZE_DP) / 2f;

                // 便利工具：將百分比轉 px（重新計算 → 自動用最新的 p2/p4/p5）
                float cx1 = p1x * fieldContainer.getWidth(), cy1 = p1y * fieldContainer.getHeight();
                float cx3 = p3x * fieldContainer.getWidth(), cy3 = p3y * fieldContainer.getHeight();
                float cx4 = p4x * fieldContainer.getWidth(), cy4 = p4y * fieldContainer.getHeight();

                // === (3→1) ===
                float[] e31 = edgePoint(cx3, cy3, cx1, cy1, r);
                float sx31 = e31[0] / fieldContainer.getWidth();
                float sy31 = e31[1] / fieldContainer.getHeight();

                float[] e13 = edgePoint(cx1, cy1, cx3, cy3, r);
                float ex31 = e13[0] / fieldContainer.getWidth();
                float ey31 = e13[1] / fieldContainer.getHeight();

                drawArrowPercent(C, 4f, false, sx31, sy31, ex31, ey31);

                // === (1→4) ===
                float[] e14s = edgePoint(cx1, cy1, cx4, cy4, r);
                float[] e14e = edgePoint(cx4, cy4, cx1, cy1, r);

                drawArrowPercent(C, 4f, false,
                        e14s[0] / fieldContainer.getWidth(),
                        e14s[1] / fieldContainer.getHeight(),
                        e14e[0] / fieldContainer.getWidth(),
                        e14e[1] / fieldContainer.getHeight());

                // === (3→4) ===
                float[] e34s = edgePoint(cx3, cy3, cx4, cy4, r);
                float[] e34e = edgePoint(cx4, cy4, cx3, cy3, r);

                drawArrowPercent(C, 4f, false,
                        e34s[0] / fieldContainer.getWidth(),
                        e34s[1] / fieldContainer.getHeight(),
                        e34e[0] / fieldContainer.getWidth(),
                        e34e[1] / fieldContainer.getHeight());

                break;
            }

            case "horns": {

                // ★ 整體往下量
                final float offset = 0.03f;

                // ★ 只給 2、3 額外往下
                final float wingExtra = 0.015f;

                // === 球員：2 和 3 再往下 ===
                final float x2 = 0.10f, y2 = 0.05f + offset + wingExtra;   // WingL
                final float x3 = 0.90f, y3 = 0.05f + offset + wingExtra;   // WingR

                final float x4 = 0.38f, y4 = 0.26f + offset;
                final float x5 = 0.62f, y5 = 0.26f + offset;
                final float x1 = 0.50f, y1 = 0.36f + offset;

                // === 放球員 ===
                addNumberedPlayerIcon(R.drawable.atkplayer, 2, x2, y2, "WingL");
                addNumberedPlayerIcon(R.drawable.atkplayer, 3, x3, y3, "WingR");

                addNumberedPlayerIcon(R.drawable.atkplayer, 4, x4, y4, "HornsL");
                addNumberedPlayerIcon(R.drawable.atkplayer, 5, x5, y5, "HornsR");

                addNumberedPlayerIcon(R.drawable.atkplayer, 1, x1, y1, "PG");

                // ★ 球：跟著 PG 新位置
                addIconPercent(
                        R.drawable.basketball,
                        x1 + 0.025f,
                        y1 + 0.022f,
                        "Ball"
                );

                float dx = 0.015f;
                float dy = 0.02f;
                float shift = 0.012f;
                float tilt = 0.012f;

                // ===== 4 的直線 =====
                drawPolylinePercent(
                        Color.BLACK, 4f, false, false,
                        x4, y4 + shift,
                        x4 + dx, y4 + dy + shift
                );

                // ===== 4 的斜橫線 =====
                drawPolylinePercent(
                        Color.BLACK, 4f, false, false,
                        (x4 + dx) - 0.03f, y4 + dy + shift + tilt,
                        (x4 + dx) + 0.03f, y4 + dy + shift - tilt
                );

                // ===== 5 的直線 =====
                drawPolylinePercent(
                        Color.BLACK, 4f, false, false,
                        x5, y5 + shift,
                        x5 - dx, y5 + dy + shift
                );

                // ===== 5 的斜橫線 =====
                drawPolylinePercent(
                        Color.BLACK, 4f, false, false,
                        (x5 - dx) - 0.03f, y5 + dy + shift - tilt,
                        (x5 - dx) + 0.03f, y5 + dy + shift + tilt
                );

                break;
            }

            case "spainpnr": {

                // ===== 全體上移量 =====
                final float up = -0.10f;      // 全體往上
                final float upBlue = -0.03f;  // 藍色再往上

                // ===== 進攻方（紅色）3 人 =====
                final float r1x = 0.30f, r1y = 0.50f + up;
                final float r2x = 0.46f, r2y = 0.44f + up - 0.03f;
                final float r3x = 0.58f, r3y = 0.30f + up;

                // ===== 防守方（藍色）3 人 =====
                final float b1x = r1x - 0.02f;
                final float b1y = r1y - 0.06f + upBlue;

                final float b2x = r2x;
                final float b2y = r2y - 0.05f + upBlue;

                final float b3x = r3x - 0.03f;
                final float b3y = r3y - 0.05f + upBlue;

                // ===== 放球員 =====
                addNumberedPlayerIcon(R.drawable.atkplayer, 1, r1x, r1y, "R1");
                addNumberedPlayerIcon(R.drawable.atkplayer, 2, r2x, r2y, "R2");
                addNumberedPlayerIcon(R.drawable.atkplayer, 3, r3x, r3y, "R3");

                addIconPercent(R.drawable.defplayer, b1x, b1y, "B1");
                addIconPercent(R.drawable.defplayer, b2x, b2y, "B2");
                addIconPercent(R.drawable.defplayer, b3x, b3y, "B3");

                // ===== 球：放紅 1 號右下 =====
                fieldContainer.post(() -> {
                    float r = dpToPx(PLAYER_ICON_SIZE_DP) / 2f;
                    float cx = r1x * fieldContainer.getWidth();
                    float cy = r1y * fieldContainer.getHeight();

                    float bx = (cx + r * 1.1f) / fieldContainer.getWidth();
                    float by = (cy + r * 1.0f) / fieldContainer.getHeight();

                    addIconPercent(R.drawable.basketball, bx, by, "Ball");
                });

                // =========================================================
                //     弧線 A —— 起點：紅1 右下，終點：罰球線附近
                // =========================================================
                final float ftX = 0.53f;
                final float ftY = 0.26f;

                final float sX = r1x + 0.035f;
                final float sY = r1y + 0.010f;

                final float cx = (sX + ftX) / 2f + 0.12f;
                final float cy = (sY + ftY) / 2f + 0.010f;

                paintView.post(() -> {
                    drawSmoothArcPercent(
                            Color.BLACK,
                            4f,
                            true,
                            sX, sY,
                            cx, cy,
                            ftX, ftY
                    );
                });

                // =========================================================
                //  第一條 T 字擋拆：畫在紅 2 身旁（你原本那條）
                // =========================================================
                paintView.post(() -> {

                    float radius = dpToPx(32) / 2f;

                    float cxR2 = r2x * paintView.getWidth();
                    float cyR2 = r2y * paintView.getHeight();

                    float endXpx = cxR2 - radius;
                    float endYpx = cyR2;

                    float lineLenPx = paintView.getWidth() * 0.037f;

                    float startXpx = endXpx - lineLenPx;
                    float startYpx = endYpx;

                    float midXpx = (startXpx + endXpx) / 2f - paintView.getWidth() * 0.015f;
                    float midYpx = startYpx;

                    float screenHeightPx = paintView.getHeight() * 0.020f;

                    float upX = midXpx;
                    float upY = midYpx - screenHeightPx;

                    float dnX = midXpx;
                    float dnY = midYpx + screenHeightPx;

                    // 橫線
                    drawPolylinePercent(
                            Color.BLACK, 4f, false, false,
                            startXpx / paintView.getWidth(),
                            startYpx / paintView.getHeight(),
                            endXpx   / paintView.getWidth(),
                            endYpx   / paintView.getHeight()
                    );

                    // 直線
                    drawPolylinePercent(
                            Color.BLACK, 4f, false, false,
                            upX / paintView.getWidth(),
                            upY / paintView.getHeight(),
                            dnX / paintView.getWidth(),
                            dnY / paintView.getHeight()
                    );
                });

                // =========================================================
                //  第二條 T 字擋拆：畫在「紅 3 和 藍 2 的中間」
                //  ★ 左邊短一點、右邊長一點（精準微調版）
                // =========================================================
                paintView.post(() -> {

                    if (w == 0 || h == 0) return;

                    // 紅 3、藍 2 的實際像素座標
                    float r3cx = r3x * w;
                    float r3cy = r3y * h;

                    float b2cx = b2x * w;
                    float b2cy = b2y * h;

                    // 連線向量（紅3 → 藍2）
                    float vx = b2cx - r3cx;
                    float vy = b2cy - r3cy;
                    float len = (float) Math.hypot(vx, vy);
                    if (len < 1f) return;

                    float ux = vx / len;
                    float uy = vy / len;

                    // 垂直向量（用來畫 T 的直線）
                    float nx = -uy;
                    float ny = ux;

                    // 中點：紅3 和 藍2 的正中間
                    float mx = (r3cx + b2cx) / 2f;
                    float my = (r3cy + b2cy) / 2f;

                    // ====== ★ 調整橫線 ======
                    float leftLen  = w * 0.030f;   // 左邊變短
                    float rightLen = w * 0.003f;   // 右邊變長

                    float startHX = mx - ux * leftLen;   // 左端（短）
                    float startHY = my - uy * leftLen;

                    float endHX   = mx + ux * rightLen;  // 右端（長）
                    float endHY   = my + uy * rightLen;

                    // 直線高度（不變）
                    float halfV = h * 0.012f;

                    float upX   = mx + nx * halfV;
                    float upY   = my + ny * halfV;
                    float downX = mx - nx * halfV;
                    float downY = my - ny * halfV;

                    // 畫橫線
                    drawPolylinePercent(
                            Color.BLACK, 4f, false, false,
                            startHX / w, startHY / h,
                            endHX   / w, endHY   / h
                    );

                    // 畫直線
                    drawPolylinePercent(
                            Color.BLACK, 4f, false, false,
                            upX   / w, upY   / h,
                            downX / w, downY / h
                    );
                });

                break;
            }

            case "elevator": {

                // 2 左翼持球，1 往上跑，4、5 站高位，3 弱側角落
                final float p2x = 0.15f, p2y = 0.25f;   // 持球者
                final float p1x = 0.36f, p1y = 0.42f;   // 射手起跑點
                final float p4x = 0.40f, p4y = 0.27f;   // 門左
                final float p5x = 0.60f, p5y = 0.27f;   // 門右
                final float p3x = 0.89f, p3y = 0.10f;

                // 擺進攻球員（紅）
                addNumberedPlayerIcon(R.drawable.atkplayer, 2, p2x, p2y, "E2");
                addNumberedPlayerIcon(R.drawable.atkplayer, 1, p1x, p1y, "E1");
                addNumberedPlayerIcon(R.drawable.atkplayer, 4, p4x, p4y, "E4");
                addNumberedPlayerIcon(R.drawable.atkplayer, 5, p5x, p5y, "E5");
                addNumberedPlayerIcon(R.drawable.atkplayer, 3, p3x, p3y, "E3");

                // 球：放在 2 號右下
                fieldContainer.post(() -> {
                    float r = dpToPx(PLAYER_ICON_SIZE_DP) / 2f;
                    float cx = p2x * fieldContainer.getWidth();
                    float cy = p2y * fieldContainer.getHeight();

                    float bx = (cx + r * 1.1f) / fieldContainer.getWidth();
                    float by = (cy + r * 0.7f) / fieldContainer.getHeight();

                    addIconPercent(R.drawable.basketball, bx, by, "Ball");
                });

                final int C = Color.BLACK;

                // ============================
                //     1 — 跑位倒 U 弧線
                // ============================

                final float cutStartX = p1x;
                final float cutStartY = p1y;

                final float cutEndX   = 0.50f;
                final float cutEndY   = 0.22f;

                final float cutCtrlX = (cutStartX + cutEndX) / 2f;
                final float cutCtrlY = cutStartY + 0.13f;

                paintView.post(() -> {
                    drawSmoothArcPercent(
                            C,
                            4f,
                            true,
                            cutStartX, cutStartY,
                            cutCtrlX,  cutCtrlY,
                            cutEndX,   cutEndY
                    );
                });

                // ============================
                //     2 → 1 傳球虛線
                // ============================
                drawArrowPercent(
                        C,
                        3f,
                        true,
                        p2x, p2y,
                        cutEndX, cutEndY - 0.02f
                );


                // ============================
                //   4、5 的 T 字型擋拆線（往下放）
                // ============================

                paintView.post(() -> {

                    if (w == 0 || h == 0) return;

                    float halfH = w * 0.027f;
                    float halfV = h * 0.018f;
                    float offsetDown = h * 0.030f;

                    // ★ 直線上端往下移一點點
                    float shift = h * 0.006f;


                    // ======== 4 號 倒 T 字（⊥）========
                    float c4x = p4x * w;
                    float c4y = p4y * h + offsetDown;

                    drawPolylinePercent(
                            C, 4f, false, false,
                            c4x / w, (c4y - halfV + shift) / h,
                            c4x / w, c4y / h
                    );

                    drawPolylinePercent(
                            C, 4f, false, false,
                            (c4x - halfH) / w, c4y / h,
                            (c4x + halfH) / w, c4y / h
                    );


                    // ======== 5 號 倒 T 字（⊥）========
                    float c5x = p5x * w;
                    float c5y = p5y * h + offsetDown;

                    drawPolylinePercent(
                            C, 4f, false, false,
                            c5x / w, (c5y - halfV + shift) / h,
                            c5x / w, c5y / h
                    );

                    drawPolylinePercent(
                            C, 4f, false, false,
                            (c5x - halfH) / w, c5y / h,
                            (c5x + halfH) / w, c5y / h
                    );
                });

                break;
            }

            case "23zone": {
                // 上三（左、頂、中偏右）
                addNumberedPlayerIcon(R.drawable.defplayer, 4, 0.32f, 0.16f, "Top-L");
                addNumberedPlayerIcon(R.drawable.defplayer, 5, 0.50f, 0.16f, "Top-C");
                addNumberedPlayerIcon(R.drawable.defplayer, 3, 0.68f, 0.16f, "Top-R");

                // 下二（左右）
                addNumberedPlayerIcon(R.drawable.defplayer, 1, 0.36f, 0.26f, "Bottom-L");
                addNumberedPlayerIcon(R.drawable.defplayer, 2, 0.64f, 0.26f, "Bottom-R");
                break;
            }

            case "mantoman": {

                // === 攻擊方：使用你原本的 Y 座標 ===
                final float y1 = 0.30f;  // 原 atk1y
                final float y2 = 0.20f;  // 原 atk2y
                final float y3 = 0.35f;  // 原 atk3y
                final float y4 = 0.25f;  // 原 atk4y
                final float y5 = 0.30f;  // 原 atk5y

                // === 防守位移（保持原樣） ===
                final float offsetY = -0.10f;

                // === X 座標（保持原本，但依你指定重新排序） ===
                final float x1 = 0.20f;  // 原 atk1x
                final float x2 = 0.35f;  // 原 atk2x
                final float x3 = 0.50f;  // 原 atk3x
                final float x4 = 0.65f;  // 原 atk4x
                final float x5 = 0.80f;  // 原 atk5x

                // === 左到右順序：1, 4, 2, 5, 3 ===
                // 依序擺：紅 → 藍

                // 紅1、藍1
                addNumberedPlayerIcon(R.drawable.atkplayer, 1, x1, y1, "Atk1");
                addNumberedPlayerIcon(R.drawable.defplayer, 1, x1, y1 + offsetY, "Def1");

                // 紅4、藍4
                addNumberedPlayerIcon(R.drawable.atkplayer, 4, x4, y4, "Atk4");
                addNumberedPlayerIcon(R.drawable.defplayer, 4, x4, y4 + offsetY, "Def4");

                // 紅2、藍2
                addNumberedPlayerIcon(R.drawable.atkplayer, 2, x2, y2, "Atk2");
                addNumberedPlayerIcon(R.drawable.defplayer, 2, x2, y2 + offsetY, "Def2");

                // 紅5、藍5
                addNumberedPlayerIcon(R.drawable.atkplayer, 5, x5, y5, "Atk5");
                addNumberedPlayerIcon(R.drawable.defplayer, 5, x5, y5 + offsetY, "Def5");

                // 紅3、藍3
                addNumberedPlayerIcon(R.drawable.atkplayer, 3, x3, y3, "Atk3");
                addNumberedPlayerIcon(R.drawable.defplayer, 3, x3, y3 + offsetY, "Def3");

                break;
            }

            case "boxandone": {

                // ★ 全體下移量
                final float offset = 0.04f;

                // ── 防守方（藍色三角形）──
                // 調換後：
                // 高位左 = 4, 高位右 = 5
                // 低位左 = 1, 低位右 = 2

                final float xLT_x = 0.37f, xLT_y = 0.135f + offset;   // 高位左 → 4
                final float xRT_x = 0.60f, xRT_y = 0.135f + offset;   // 高位右 → 5
                final float xLB_x = 0.37f, xLB_y = 0.22f  + offset;   // 低位左 → 1
                final float xRB_x = 0.60f, xRB_y = 0.22f  + offset;   // 低位右 → 2

                addNumberedPlayerIcon(R.drawable.defplayer, 4, xLT_x, xLT_y, "X4");
                addNumberedPlayerIcon(R.drawable.defplayer, 5, xRT_x, xRT_y, "X5");
                addNumberedPlayerIcon(R.drawable.defplayer, 1, xLB_x, xLB_y, "X1");
                addNumberedPlayerIcon(R.drawable.defplayer, 2, xRB_x, xRB_y, "X2");

                // 右側追防 = 3（不變）
                final float xChaseX = 0.78f, xChaseY = 0.24f + offset;
                addNumberedPlayerIcon(R.drawable.defplayer, 3, xChaseX, xChaseY, "X3");

                // ── 進攻方（紅色圓形）──
                final float o1x = 0.50f, o1y = 0.36f + offset;        // 持球 → 1
                final float o3x = 0.16f, o3y = 0.25f + offset;        // 左外 → 2
                final float o2x = 0.89f, o2y = 0.24f + offset;        // 右外 → 3

                final float o4x = xLT_x - 0.02f, o4y = 0.052f + offset; // 上左 → 4
                final float o5x = xRT_x + 0.02f, o5y = 0.052f + offset; // 上右 → 5

                addNumberedPlayerIcon(R.drawable.atkplayer, 1, o1x, o1y, "O1");
                addNumberedPlayerIcon(R.drawable.atkplayer, 2, o3x, o3y, "O2");
                addNumberedPlayerIcon(R.drawable.atkplayer, 3, o2x, o2y, "O3");
                addNumberedPlayerIcon(R.drawable.atkplayer, 4, o4x, o4y, "O4");
                addNumberedPlayerIcon(R.drawable.atkplayer, 5, o5x, o5y, "O5");

                // ★ 籃球離持球者遠一點 → 往右偏 0.03f
                addIconPercent(R.drawable.basketball, o1x + 0.03f, o1y, "Ball");

                // === 縮小（保持原樣） ===
                for (View v : new ArrayList<>(tacticPlacedViews)) {
                    Object tag = v.getTag();
                    if ("player".equals(tag) || "ball".equals(tag)) {
                        v.setScaleX(0.80f);
                        v.setScaleY(0.80f);
                    }
                }

                break;
            }

            case "fullcourtman": {

                final float defOffsetY = -0.10f;   // 保持對位距離不變

                // === 再上移後的站位（比上版再往上 0.05f 左右） ===
                final float o1x = 0.15f, o1y = 0.83f;   // 後場左
                final float o2x = 0.68f, o2y = 0.80f;   // 後場右

                final float o3x = 0.20f, o3y = 0.60f;   // 中場左
                final float o4x = 0.74f, o4y = 0.50f;   // 中場右

                final float o5x = 0.45f, o5y = 0.35f;   // 前場偏中（也上移一些）

                // 進攻方（紅）
                addNumberedPlayerIcon(R.drawable.atkplayer, 1, o1x, o1y, "Atk1");
                addNumberedPlayerIcon(R.drawable.atkplayer, 2, o2x, o2y, "Atk2");
                addNumberedPlayerIcon(R.drawable.atkplayer, 3, o3x, o3y, "Atk3");
                addNumberedPlayerIcon(R.drawable.atkplayer, 4, o4x, o4y, "Atk4");
                addNumberedPlayerIcon(R.drawable.atkplayer, 5, o5x, o5y, "Atk5");

                // 球給 1 號
                addIconPercent(R.drawable.basketball, o1x, o1y - 0.03f, "Ball");

                // 防守方（藍）依然比紅方前面 0.10f
                addNumberedPlayerIcon(R.drawable.defplayer, 1, o1x, o1y + defOffsetY, "Def1");
                addNumberedPlayerIcon(R.drawable.defplayer, 2, o2x, o2y + defOffsetY, "Def2");
                addNumberedPlayerIcon(R.drawable.defplayer, 3, o3x, o3y + defOffsetY, "Def3");
                addNumberedPlayerIcon(R.drawable.defplayer, 4, o4x, o4y + defOffsetY, "Def4");
                addNumberedPlayerIcon(R.drawable.defplayer, 5, o5x, o5y + defOffsetY, "Def5");

                // 縮小
                for (View v : new ArrayList<>(tacticPlacedViews)) {
                    Object tag = v.getTag();
                    if ("player".equals(tag) || "ball".equals(tag)) {
                        v.setScaleX(0.80f);
                        v.setScaleY(0.80f);
                    }
                }

                break;
            }

            case "diamondpress": {

                // ===== 更精準的 Diamond 1-2-1-1 壓迫 =====

                // ------ 防守（藍）站位 ------
                float d1x = 0.50f, d1y = 0.885f;   // 前壓（往上移一點）
                float d2x = 0.25f, d2y = 0.72f;    // 左陷阱
                float d3x = 0.75f, d3y = 0.72f;    // 右陷阱
                float d4x = 0.50f, d4y = 0.52f;    // 中線攔截
                float d5x = 0.50f, d5y = 0.30f;    // 最後安全衛

                addNumberedPlayerIcon(R.drawable.defplayer, 1, d1x, d1y, "D1");
                addNumberedPlayerIcon(R.drawable.defplayer, 2, d2x, d2y, "D2");
                addNumberedPlayerIcon(R.drawable.defplayer, 3, d3x, d3y, "D3");
                addNumberedPlayerIcon(R.drawable.defplayer, 4, d4x, d4y, "D4");
                addNumberedPlayerIcon(R.drawable.defplayer, 5, d5x, d5y, "D5");

                // ------ 進攻（紅）站位 ------
                float o1x = 0.50f, o1y = 0.96f;   // 控球
                float o2x = 0.20f, o2y = 0.82f;
                float o3x = 0.80f, o3y = 0.82f;
                float o4x = 0.35f, o4y = 0.58f;
                float o5x = 0.65f, o5y = 0.58f;

                addNumberedPlayerIcon(R.drawable.atkplayer, 1, o1x, o1y, "A1");
                addNumberedPlayerIcon(R.drawable.atkplayer, 2, o2x, o2y, "A2");
                addNumberedPlayerIcon(R.drawable.atkplayer, 3, o3x, o3y, "A3");
                addNumberedPlayerIcon(R.drawable.atkplayer, 4, o4x, o4y, "A4");
                addNumberedPlayerIcon(R.drawable.atkplayer, 5, o5x, o5y, "A5");

                addIconPercent(R.drawable.basketball, o1x+0.03f, o1y - 0.035f, "Ball");

                int C = Color.BLACK;

                // ===== Diamond 壓迫：不歪的縮短箭頭 =====

                // 藍1 → 紅1（縮短更多：0.82f）
                float d2yAdj = d2y + 0.1f;
                {
                    float dx = o1x - d1x;
                    float dy = o1y - d1y;
                    float ex = d1x + dx * 0.82f;
                    float ey = d1y + dy * 0.82f;
                    drawArrowPercent(C, 4f, false, d1x, d1y, ex, ey);
                }

                // 藍2 → 紅1
                {
                    float startX = d2x;
                    float startY = d2y + 0.02f;       // ★ 起點往下移

                    float tx = o1x - 0.05f;
                    float ty = o1y - 0.08f;

                    float dx = tx - startX;
                    float dy = ty - startY;

                    float ex = startX + dx * 0.85f;
                    float ey = startY + dy * 0.85f;

                    drawArrowPercent(C, 4f, false, startX, startY, ex, ey);
                }


                // 藍3起點往下移
                float d3yAdj = d3y + 0.02f;

                // 藍3 → 紅1 右斜（縮短 15%）
                {
                    float tx = o1x + 0.05f;
                    float ty = o1y - 0.08f;
                    float dx = tx - d3x;
                    float dy = ty - d3yAdj;   // ← 用調整後的起點
                    float ex = d3x + dx * 0.85f;
                    float ey = d3yAdj + dy * 0.85f;
                    drawArrowPercent(C, 4f, false, d3x, d3yAdj, ex, ey);
                }
                // 藍4 → 紅4（縮短 18%）
                {
                    float dx = o4x - d4x;
                    float dy = o4y - d4y;
                    float ex = d4x + dx * 0.82f;
                    float ey = d4y + dy * 0.82f;
                    drawArrowPercent(C, 4f, false, d4x, d4y, ex, ey);
                }

                // 藍5 → 籃下（縮短 10%）
                {
                    float tx = 0.50f, ty = 0.18f;
                    float dx = tx - d5x;
                    float dy = ty - d5y;
                    float ex = d5x + dx * 0.90f;
                    float ey = d5y + dy * 0.90f;
                    drawArrowPercent(C, 4f, false, d5x, d5y, ex, ey);
                }

                break;
            }

            case "triangleandtwo": {

                int C = Color.BLACK;

                // ===========================
                // 進攻（紅色 atkplayer）
                // ===========================
                float o2x = 0.83f, o2y = 0.30f;
                float o4x = 0.17f, o4y = 0.30f;
                float o1x = 0.50f, o1y = 0.30f;
                float o3x = 0.37f, o3y = 0.22f;
                float o5x = 0.63f, o5y = 0.22f;

                addNumberedPlayerIcon(R.drawable.atkplayer, 2, o2x, o2y, "O2");
                addNumberedPlayerIcon(R.drawable.atkplayer, 4, o4x, o4y, "O4");
                addNumberedPlayerIcon(R.drawable.atkplayer, 1, o1x, o1y, "O1");
                addNumberedPlayerIcon(R.drawable.atkplayer, 3, o3x, o3y, "O3");
                addNumberedPlayerIcon(R.drawable.atkplayer, 5, o5x, o5y, "O5");

                addIconPercent(R.drawable.basketball, o2x + 0.03f, o2y - 0.01f, "Ball");

                // ===========================
                // 防守（藍色 defplayer）
                // ===========================
                float d1x = 0.50f, d1y = 0.20f;

                // ★★★ 加大調整：藍3 左上一點 ★★★
                float d3x = 0.44f - 0.03f;   // → 左移更多
                float d3y = 0.15f - 0.02f;   // → 上移更多

                // ★★★ 加大調整：藍5 右上一點 ★★★
                float d5x = 0.56f + 0.03f;   // → 右移更多
                float d5y = 0.15f - 0.02f;   // → 上移更多

                float d2x = 0.75f, d2y = 0.23f;
                float d4x = 0.25f, d4y = 0.23f;

                addNumberedPlayerIcon(R.drawable.defplayer, 1, d1x, d1y, "D1");
                addNumberedPlayerIcon(R.drawable.defplayer, 3, d3x, d3y, "D3");
                addNumberedPlayerIcon(R.drawable.defplayer, 5, d5x, d5y, "D5");
                addNumberedPlayerIcon(R.drawable.defplayer, 2, d2x, d2y, "D2");
                addNumberedPlayerIcon(R.drawable.defplayer, 4, d4x, d4y, "D4");

                // ===========================
                // 箭頭：顯示防守責任
                // ===========================

                // D1 → 籃框
                {
                    float tx = 0.50f, ty = 0.13f;
                    float dx = tx - d1x;
                    float dy = ty - d1y;
                    float ex = d1x + dx * 0.80f;
                    float ey = d1y + dy * 0.80f;
                    drawArrowPercent(C, 4f, false, d1x, d1y, ex, ey);
                }

                // D3 → 左側禁區（用新的 d3x / d3y）
                {
                    float tx = 0.46f, ty = 0.17f;
                    float dx = tx - d3x;
                    float dy = ty - d3y;
                    float ex = d3x + dx * 0.80f;
                    float ey = d3y + dy * 0.80f;
                    drawArrowPercent(C, 4f, false, d3x, d3y, ex, ey);
                }

                // D5 → 右側禁區（用新的 d5x / d5y）
                {
                    float tx = 0.54f, ty = 0.17f;
                    float dx = tx - d5x;
                    float dy = ty - d5y;
                    float ex = d5x + dx * 0.80f;
                    float ey = d5y + dy * 0.80f;
                    drawArrowPercent(C, 4f, false, d5x, d5y, ex, ey);
                }

                // D2 → O2
                {
                    float dx = o2x - d2x;
                    float dy = o2y - d2y;
                    float ex = d2x + dx * 0.82f;
                    float ey = d2y + dy * 0.80f;
                    drawArrowPercent(C, 4f, false, d2x, d2y, ex, ey);
                }

                // D4 → O4
                {
                    float dx = o4x - d4x;
                    float dy = o4y - d4y;
                    float ex = d4x + dx * 0.82f;
                    float ey = d4y + dy * 0.80f;
                    drawArrowPercent(C, 4f, false, d4x, d4y, ex, ey);
                }

                // 圖示縮小
                for (View v : new ArrayList<>(tacticPlacedViews)) {
                    Object tag = v.getTag();
                    if ("player".equals(tag) || "ball".equals(tag)) {
                        v.setScaleX(0.85f);
                        v.setScaleY(0.85f);
                    }
                }

                break;
            }

            default:
                Toast.makeText(this, "尚未定義此戰術站位：" + rawName, Toast.LENGTH_SHORT).show();
                break;
        }
    }
}
