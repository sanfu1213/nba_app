package com.example.myapplication;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PointF;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * Clean version:
 * - 手繪/橡皮擦
 * - 自動畫箭頭(autoArrows) + 折線(autoPolylines)
 * - 支援箭頭與折線拖曳（含 clampInside / snapGrid）
 * - setArrowScale() 供外部暫時調整箭頭頭大小（相容你的 tactics_board 呼叫）
 */
public class PaintView extends View {

    // ===== 手繪相關 =====
    private Path currentPath;
    private Paint currentPaint;
    private final List<PathPaintPair> paths = new ArrayList<>();
    private boolean drawingEnabled = false;
    private boolean eraserMode = false;

    // ===== 自動畫線/箭頭 =====
    private final List<ArrowSpec> autoArrows = new ArrayList<>();
    private final List<PolylineSpec> autoPolylines = new ArrayList<>();
    private float arrowScale = 1.0f; // 允許外部臨時改動箭頭頭大小

    // ===== 拖曳設定 =====
    private boolean arrowDragEnabled = true;
    private boolean polylineDragEnabled = true;
    private boolean clampInside = true;
    private boolean snapGrid = false;
    private float gridSizePx = 0f;

    // ===== 拖曳狀態 =====
    private boolean isDraggingArrow = false;
    private int draggingArrowIndex = -1;
    private boolean isDraggingPolyline = false;
    private int draggingPolylineIndex = -1;
    private float lastTouchX = 0f, lastTouchY = 0f;

    // ===== 刪除模式（新增） =====
    private boolean deleteMode = false;   // true 時，ACTION_DOWN 命中物件即刪除

    public PaintView(Context context) {
        super(context);
        init();
    }

    public PaintView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public PaintView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        // 啟用 software layer 以支援 CLEAR 橡皮擦
        setLayerType(LAYER_TYPE_SOFTWARE, null);

        currentPath = new Path();
        currentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        currentPaint.setStyle(Paint.Style.STROKE);
        currentPaint.setStrokeWidth(dp(3));
        currentPaint.setColor(Color.RED);
        currentPaint.setStrokeCap(Paint.Cap.ROUND);
        currentPaint.setStrokeJoin(Paint.Join.ROUND);
    }

    // ===== 對外 API（狀態） =====
    public void setDrawingEnabled(boolean enabled) {
        this.drawingEnabled = enabled;
        invalidate();
    }

    public void setEraserMode(boolean eraser) {
        this.eraserMode = eraser;
        if (eraser) {
            currentPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
            currentPaint.setStrokeWidth(dp(18));
        } else {
            currentPaint.setXfermode(null);
            if (currentPaint.getStrokeWidth() < dp(1)) currentPaint.setStrokeWidth(dp(3));
        }
    }

    public void setColor(int color) {
        if (!eraserMode) {
            currentPaint.setColor(color);
            invalidate();
        }
    }

    public void setStrokeWidth(float px) {
        currentPaint.setStrokeWidth(px);
        invalidate();
    }

    // 兼容 tactics_board：設定橡皮擦粗細（px）
    public void setEraserWidth(int px) { setEraserWidth((float) px); }
    public void setEraserWidth(float px) {
        if (px <= 0) px = dp(1);
        currentPaint.setStrokeWidth(px);
        invalidate();
    }

    public void clear() {
        // 清掉已經存好的路徑
        paths.clear();

        // currentPath 有可能在 ACTION_UP 之後被設成 null，所以這裡要先判斷
        if (currentPath != null) {
            currentPath.reset();
        } else {
            // 如果是 null，可以重新給一個 Path，避免之後再用到又是 null
            currentPath = new Path();
        }

        // 清掉自動畫（箭頭、路線等）
        clearAutoGraphics();

        // 重畫畫面
        invalidate();
    }

    public void clearAutoGraphics() {
        autoArrows.clear();
        autoPolylines.clear();
        invalidate();
    }

    public void setArrowDragEnabled(boolean enabled) {
        this.arrowDragEnabled = enabled;
    }

    public void setPolylineDragEnabled(boolean enabled) {
        this.polylineDragEnabled = enabled;
    }

    public void setArrowDragOptions(boolean clampInside, boolean snapGrid, float gridSizePx) {
        this.clampInside = clampInside;
        this.snapGrid = snapGrid;
        this.gridSizePx = gridSizePx <= 0 ? dp(16) : gridSizePx;
    }

    public void setArrowScale(float scale) {
        this.arrowScale = (scale <= 0f ? 1f : scale);
        invalidate();
    }

    /** （新增）切換刪除模式：true=點擊命中物件就刪除 */
    public void setVectorDeleteMode(boolean enabled) {
        this.deleteMode = enabled;
    }

    /** （新增）嘗試刪除命中物件：先箭頭，再折線；成功回傳 true */
    public boolean deleteAt(float x, float y) {
        float tol = dp(24); // 命中容忍半徑

        // 先試刪箭頭
        int a = hitTestArrow(x, y, tol);
        if (a >= 0) {
            autoArrows.remove(a);
            invalidate();
            return true;
        }

        // 再試刪折線（例如 PnR 的波浪線）
        int p = hitTestPolyline(x, y, tol);
        if (p >= 0) {
            autoPolylines.remove(p);
            invalidate();
            return true;
        }

        return false;
    }

    // ===== 繪製 =====
    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        // 先畫手繪
        for (PathPaintPair p : paths) {
            canvas.drawPath(p.path, p.paint);
        }
        if (currentPath != null) {
            canvas.drawPath(currentPath, currentPaint);
        }
        // 再畫自動畫
        drawAutoGraphics(canvas);
    }

    private void drawAutoGraphics(Canvas c) {

        // ========= 直線箭頭（AutoArrow） → 已縮短終點 =========
        for (ArrowSpec a : autoArrows) {

            float dx = a.ex - a.sx;
            float dy = a.ey - a.sy;
            float dist = (float) Math.hypot(dx, dy);

            if (dist > 0.001f) {
                float arrowLen = a.headSizePx * arrowScale;
                float ratio = (dist - arrowLen) / dist;
                if (ratio < 0f) ratio = 0f;

                float newEx = a.sx + dx * ratio;
                float newEy = a.sy + dy * ratio;

                // 縮短後線段
                c.drawPath(linePath(a.sx, a.sy, newEx, newEy), a.strokePaint);
            }

            // 箭頭頭依然畫在原本 ex,ey
            if (a.headAtEnd) {
                drawArrowHead(c, a.ex, a.ey, a.sx, a.sy, a.headPaint, a.headSizePx * arrowScale);
            }
            if (a.headAtStart) {
                drawArrowHead(c, a.sx, a.sy, a.ex, a.ey, a.headPaint, a.headSizePx * arrowScale);
            }
        }



        // ========= 多段折線（Polyline）縮短末端，防止線超出箭頭 =========
        for (PolylineSpec sp : autoPolylines) {

            if (sp.pts == null || sp.pts.size() < 2) continue;

            // 最後兩點：倒數第二點 p0 → 最後點 p1
            PointF p0 = sp.pts.get(sp.pts.size() - 2);
            PointF p1 = sp.pts.get(sp.pts.size() - 1);

            float dx = p1.x - p0.x;
            float dy = p1.y - p0.y;
            float dist = (float) Math.hypot(dx, dy);

            // 建立新的 path
            Path newPath = new Path();

            // 先從第一點開始
            newPath.moveTo(sp.pts.get(0).x, sp.pts.get(0).y);

            // 中間點正常畫
            for (int i = 1; i < sp.pts.size() - 1; i++) {
                PointF mid = sp.pts.get(i);
                newPath.lineTo(mid.x, mid.y);
            }

            if (sp.arrowAtEnd && dist > 0.001f) {

                float arrowLen = dp(10) * arrowScale;
                float ratio = (dist - arrowLen) / dist;
                if (ratio < 0f) ratio = 0f;

                float newEndX = p0.x + dx * ratio;
                float newEndY = p0.y + dy * ratio;

                // 加上縮短後的最後一段
                newPath.lineTo(newEndX, newEndY);

                // 更新 Path 與最後方向
                sp.path = newPath;
                sp.lastFromX = newEndX;
                sp.lastFromY = newEndY;
                sp.lastToX = p1.x;
                sp.lastToY = p1.y;

                // 畫整條折線
                c.drawPath(newPath, sp.strokePaint);

                // 箭頭頭依然畫在原本 p1 (末端)
                drawArrowHead(c, p1.x, p1.y, newEndX, newEndY, sp.headPaint, dp(10) * arrowScale);

            } else {
                // 沒箭頭就直接畫原版 path
                rebuildPolylinePath(sp);
                c.drawPath(sp.path, sp.strokePaint);
            }
        }
    }

    // ===== 觸控：手繪 or 拖曳／刪除 =====
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();

        // 1) 手繪/橡皮擦
        if (drawingEnabled) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    currentPath = new Path();
                    currentPath.moveTo(x, y);
                    PathPaintPair pair = new PathPaintPair();
                    pair.path = currentPath;
                    pair.paint = new Paint(currentPaint);
                    paths.add(pair);
                    invalidate();
                    return true;
                }
                case MotionEvent.ACTION_MOVE: {
                    if (currentPath != null) {
                        currentPath.lineTo(x, y);
                        invalidate();
                        return true;
                    }
                    return false;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    currentPath = null;
                    invalidate();
                    return true;
                }
            }
            return false;
        }

        // 2) （新增）刪除模式：優先處理，點一下就刪
        if (deleteMode) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                return deleteAt(x, y);
            }
            return false; // 刪除模式只處理按下即可
        }

        // 3) 非手繪模式 → 嘗試拖曳箭頭或折線
        if (!arrowDragEnabled && !polylineDragEnabled) return false;

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                float tol = dp(24); // 命中容忍半徑

                // 先試箭頭
                if (arrowDragEnabled) {
                    int hit = hitTestArrow(x, y, tol);
                    if (hit >= 0) {
                        isDraggingArrow = true;
                        draggingArrowIndex = hit;
                        lastTouchX = x; lastTouchY = y;
                        return true;
                    }
                }

                // 再試折線
                if (polylineDragEnabled) {
                    int hitPoly = hitTestPolyline(x, y, tol);
                    if (hitPoly >= 0) {
                        isDraggingPolyline = true;
                        draggingPolylineIndex = hitPoly;
                        lastTouchX = x; lastTouchY = y;
                        return true;
                    }
                }
                return false;
            }

            case MotionEvent.ACTION_MOVE: {
                // 拖曳箭頭
                if (isDraggingArrow && draggingArrowIndex >= 0 && draggingArrowIndex < autoArrows.size()) {
                    ArrowSpec a = autoArrows.get(draggingArrowIndex);
                    float dx = x - lastTouchX;
                    float dy = y - lastTouchY;

                    float nsx = a.sx + dx, nsy = a.sy + dy;
                    float nex = a.ex + dx, ney = a.ey + dy;

                    // 範圍限制
                    if (clampInside) {
                        float minX = Math.min(nsx, nex), maxX = Math.max(nsx, nex);
                        float minY = Math.min(nsy, ney), maxY = Math.max(nsy, ney);
                        float offX = 0f, offY = 0f;
                        if (minX < 0f) offX = -minX;
                        if (maxX > getWidth()) offX = getWidth() - maxX;
                        if (minY < 0f) offY = -minY;
                        if (maxY > getHeight()) offY = getHeight() - maxY;
                        nsx += offX; nex += offX;
                        nsy += offY; ney += offY;
                    }

                    // 吸附格線
                    if (snapGrid && gridSizePx > 0f) {
                        nsx = Math.round(nsx / gridSizePx) * gridSizePx;
                        nsy = Math.round(nsy / gridSizePx) * gridSizePx;
                        nex = Math.round(nex / gridSizePx) * gridSizePx;
                        ney = Math.round(ney / gridSizePx) * gridSizePx;
                    }

                    a.sx = nsx; a.sy = nsy; a.ex = nex; a.ey = ney;
                    lastTouchX = x; lastTouchY = y;
                    invalidate();
                    return true;
                }

                // 拖曳折線（PnR）
                if (isDraggingPolyline && draggingPolylineIndex >= 0 && draggingPolylineIndex < autoPolylines.size()) {
                    PolylineSpec sp = autoPolylines.get(draggingPolylineIndex);
                    float dx = x - lastTouchX;
                    float dy = y - lastTouchY;

                    // 範圍限制：檢查整體平移後的包圍盒
                    if (clampInside) {
                        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE;
                        float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
                        for (PointF pt : sp.pts) {
                            float nx = pt.x + dx;
                            float ny = pt.y + dy;
                            if (nx < minX) minX = nx;
                            if (ny < minY) minY = ny;
                            if (nx > maxX) maxX = nx;
                            if (ny > maxY) maxY = ny;
                        }
                        float offX = 0f, offY = 0f;
                        if (minX < 0f) offX = -minX;
                        if (maxX > getWidth())  offX = Math.min(offX, getWidth() - maxX);
                        if (minY < 0f) offY = -minY;
                        if (maxY > getHeight()) offY = Math.min(offY, getHeight() - maxY);
                        dx += offX; dy += offY;
                    }

                    // 平移所有點
                    for (PointF pt : sp.pts) {
                        pt.x += dx;
                        pt.y += dy;
                    }

                    // 吸附格線（每點）
                    if (snapGrid && gridSizePx > 0f) {
                        for (PointF pt : sp.pts) {
                            pt.x = Math.round(pt.x / gridSizePx) * gridSizePx;
                            pt.y = Math.round(pt.y / gridSizePx) * gridSizePx;
                        }
                    }

                    // 重建 Path 與末端方向
                    rebuildPolylinePath(sp);
                    if (sp.pts.size() >= 2) {
                        PointF q0 = sp.pts.get(sp.pts.size() - 2);
                        PointF q1 = sp.pts.get(sp.pts.size() - 1);
                        sp.lastFromX = q0.x; sp.lastFromY = q0.y;
                        sp.lastToX   = q1.x; sp.lastToY   = q1.y;
                    }

                    lastTouchX = x; lastTouchY = y;
                    invalidate();
                    return true;
                }

                return false;
            }

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                if (isDraggingArrow) {
                    isDraggingArrow = false;
                    draggingArrowIndex = -1;
                    return true;
                }
                if (isDraggingPolyline) {
                    isDraggingPolyline = false;
                    draggingPolylineIndex = -1;
                    return true;
                }
                return false;
            }
        }

        return false;
    }

    // ===== API：自動畫箭頭 / 折線 =====

    /** 兼容 tactics_board：單向直線箭頭（預設不虛線、只有末端有箭頭頭） */
    public void addTacticLine(float sx, float sy, float ex, float ey, int color, float strokeWidthPx) {
        addAutoArrow(sx, sy, ex, ey, color, strokeWidthPx, false, false, true);
    }

    /** 直線箭頭，可指定起點/終點是否各有箭頭頭（支援雙向箭頭） */
    public void addAutoArrow(float sx, float sy, float ex, float ey,
                             int color, float strokeWidthPx, boolean dashed,
                             boolean headAtStart, boolean headAtEnd) {
        ArrowSpec a = new ArrowSpec();
        a.sx = sx; a.sy = sy; a.ex = ex; a.ey = ey;
        a.strokePaint = makeStrokePaint(color, strokeWidthPx, dashed);
        a.headPaint   = makeFillPaint(color);
        float density = getResources().getDisplayMetrics().density;
        a.headSizePx  = 10f * density; // 基本箭頭大小（會再乘上 arrowScale）
        a.headAtStart = headAtStart;
        a.headAtEnd   = headAtEnd;

        autoArrows.add(a);
        invalidate();
    }

    /** 多段折線（可於末端畫箭頭頭） */
    public void addAutoPolyline(List<PointF> pts, int color, float strokeWidthPx, boolean dashed, boolean arrowAtEnd) {
        if (pts == null || pts.size() < 2) return;

        PolylineSpec spec = new PolylineSpec();
        spec.strokePaint = makeStrokePaint(color, strokeWidthPx, dashed);
        spec.headPaint   = makeFillPaint(color);
        spec.arrowAtEnd  = arrowAtEnd;

        // 深拷貝點位
        spec.pts = new ArrayList<>(pts.size());
        for (PointF p : pts) spec.pts.add(new PointF(p.x, p.y));

        // 建立 path + 末段方向
        rebuildPolylinePath(spec);
        PointF p0 = spec.pts.get(spec.pts.size() - 2);
        PointF p1 = spec.pts.get(spec.pts.size() - 1);
        spec.lastFromX = p0.x;  spec.lastFromY = p0.y;
        spec.lastToX   = p1.x;  spec.lastToY   = p1.y;

        autoPolylines.add(spec);
        invalidate();
    }

    // 重建折線 Path（依 pts）
    private void rebuildPolylinePath(PolylineSpec spec) {
        if (spec.path == null) spec.path = new Path();
        spec.path.reset();
        if (spec.pts == null || spec.pts.size() < 2) return;
        PointF s = spec.pts.get(0);
        spec.path.moveTo(s.x, s.y);
        for (int i = 1; i < spec.pts.size(); i++) {
            PointF pi = spec.pts.get(i);
            spec.path.lineTo(pi.x, pi.y);
        }
    }

    // ===== 命中測試 =====
    private int hitTestArrow(float x, float y, float tolPx) {
        // 從後往前找（視覺上在上層者優先）
        for (int i = autoArrows.size() - 1; i >= 0; i--) {
            ArrowSpec a = autoArrows.get(i);
            float d = pointToSegmentDistance(x, y, a.sx, a.sy, a.ex, a.ey);
            if (d <= tolPx) return i;
        }
        return -1;
    }

    private int hitTestPolyline(float x, float y, float tolPx) {
        for (int i = autoPolylines.size() - 1; i >= 0; i--) {
            PolylineSpec sp = autoPolylines.get(i);
            if (sp.pts == null || sp.pts.size() < 2) continue;
            for (int j = 0; j < sp.pts.size() - 1; j++) {
                PointF a = sp.pts.get(j);
                PointF b = sp.pts.get(j + 1);
                float d = pointToSegmentDistance(x, y, a.x, a.y, b.x, b.y);
                if (d <= tolPx) return i;
            }
        }
        return -1;
    }

    // 點到線段距離
    private float pointToSegmentDistance(float px, float py, float x1, float y1, float x2, float y2) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        if (dx == 0 && dy == 0) {
            dx = px - x1;
            dy = py - y1;
            return (float) Math.hypot(dx, dy);
        }
        float t = ((px - x1) * dx + (py - y1) * dy) / (dx * dx + dy * dy);
        t = Math.max(0, Math.min(1, t));
        float projX = x1 + t * dx;
        float projY = y1 + t * dy;
        float ddx = px - projX;
        float ddy = py - projY;
        return (float) Math.hypot(ddx, ddy);
    }

    // ===== 小工具 =====
    private Path linePath(float sx, float sy, float ex, float ey) {
        Path p = new Path();
        p.moveTo(sx, sy);
        p.lineTo(ex, ey);
        return p;
    }

    private Paint makeStrokePaint(int color, float strokeWidthPx, boolean dashed) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(strokeWidthPx);
        p.setColor(color);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        if (dashed) p.setPathEffect(new android.graphics.DashPathEffect(new float[]{dp(8), dp(8)}, 0));
        return p;
    }

    private Paint makeFillPaint(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        return p;
    }

    private void drawArrowHead(Canvas c, float ex, float ey, float fromX, float fromY, Paint fillPaint, float sizePx) {
        float dx = ex - fromX;
        float dy = ey - fromY;
        float len = (float) Math.hypot(dx, dy);
        if (len < 1e-3f) return;
        dx /= len; dy /= len;

        // 兩側點
        float rx = -dy, ry = dx;
        float hx1 = ex - dx * sizePx + rx * (sizePx * 0.6f);
        float hy1 = ey - dy * sizePx + ry * (sizePx * 0.6f);
        float hx2 = ex - dx * sizePx - rx * (sizePx * 0.6f);
        float hy2 = ey - dy * sizePx - ry * (sizePx * 0.6f);

        Path tri = new Path();
        tri.moveTo(ex, ey);
        tri.lineTo(hx1, hy1);
        tri.lineTo(hx2, hy2);
        tri.close();
        c.drawPath(tri, fillPaint);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    // ===== 內部結構 =====
    private static class PathPaintPair {
        Path path;
        Paint paint;
    }

    private static class ArrowSpec {
        float sx, sy, ex, ey;
        Paint strokePaint;
        Paint headPaint;
        float headSizePx;
        boolean headAtStart;
        boolean headAtEnd;
    }

    private static class PolylineSpec {
        Path path = new Path();
        Paint strokePaint;
        Paint headPaint;
        boolean arrowAtEnd;
        float lastFromX, lastFromY, lastToX, lastToY;
        List<PointF> pts = new ArrayList<>();
    }
}
