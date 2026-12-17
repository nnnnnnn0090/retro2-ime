package io.github.nnnnnnn0090.retro2.ime;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * 下の帯。左に入力モード（あA1、今のモードを大きく）、右に候補を横に並べる。
 * 候補が無いときは、右端に「記号・設定（歯車）・▼」のボタンを出す。
 */
final class CandidateBar extends View {
    static final int ICON_SYMBOL = 0, ICON_SETTINGS = 1, ICON_HIDE = 2;
    private static final String[] ICONS = {"記号", "設定", "▼"};

    interface Listener {
        void onModeTap();

        void onCandidateTap(int index);

        void onIconTap(int icon);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private Theme theme;
    private Listener listener;

    private int mode;
    private final ArrayList<String> items = new ArrayList<>();
    private final ArrayList<RectF> rects = new ArrayList<>();
    private final RectF[] iconRects = new RectF[ICONS.length];
    private int selected = -1;
    private float scroll, contentW;
    private float modeW;

    private float downX, lastX;
    private boolean dragging;

    CandidateBar(Context c, Theme theme) {
        super(c);
        this.theme = theme;
        dp = c.getResources().getDisplayMetrics().density;
        modeW = 64 * dp;
        for (int i = 0; i < iconRects.length; i++) iconRects[i] = new RectF();
    }

    void setListener(Listener l) { listener = l; }

    void setTheme(Theme t) {
        theme = t;
        invalidate();
    }

    void setMode(int mode) {
        if (this.mode != mode) {
            this.mode = mode;
            invalidate();
        }
    }

    void setCandidates(List<Converter.Cand> cands) {
        items.clear();
        for (Converter.Cand c : cands) items.add(c.text);
        selected = -1;
        scroll = 0;
        measureItems();
        invalidate();
    }

    void setSelected(int idx) {
        selected = idx;
        if (idx >= 0 && idx < rects.size()) {
            RectF r = rects.get(idx);
            float view = getWidth() - modeW;
            if (r.left - scroll < 0) scroll = r.left;
            else if (r.right - scroll > view) scroll = r.right - view;
        }
        invalidate();
    }

    private void measureItems() {
        rects.clear();
        paint.setTextSize(19 * dp);
        float x = 0, h = getHeight() > 0 ? getHeight() : 44 * dp;
        for (String s : items) {
            float w = Math.max(paint.measureText(s) + 26 * dp, 44 * dp);
            rects.add(new RectF(x, 0, x + w, h));
            x += w;
        }
        contentW = x;
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        setMeasuredDimension(MeasureSpec.getSize(wSpec), (int) (44 * dp));
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        measureItems();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        // 外にはみ出して描けるようにしてあるので、背景は自分の範囲だけ塗る
        paint.setColor(theme.barBg);
        c.drawRect(0, 0, getWidth(), getHeight(), paint);
        drawMode(c, h);
        paint.setColor(theme.divider);
        c.drawRect(modeW, 8 * dp, modeW + 1 * dp, h - 8 * dp, paint);

        c.save();
        c.clipRect(modeW + 1 * dp, 0, w, h);
        if (items.isEmpty()) {
            drawIcons(c, w, h);
        } else {
            paint.setTextSize(19 * dp);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.DEFAULT);
            float base = h / 2 - (paint.ascent() + paint.descent()) / 2;
            for (int i = 0; i < items.size(); i++) {
                RectF r = rects.get(i);
                float l = modeW + r.left - scroll, rr = modeW + r.right - scroll;
                if (rr < modeW || l > w) continue;
                if (i == selected) {
                    paint.setColor(theme.candSel);
                    c.drawRoundRect(l + 2 * dp, 5 * dp, rr - 2 * dp, h - 5 * dp, 6 * dp, 6 * dp, paint);
                    paint.setColor(theme.candSelText);
                } else {
                    paint.setColor(theme.candText);
                }
                c.drawText(items.get(i), (l + rr) / 2, base, paint);
                if (i != selected && i + 1 != selected) {
                    paint.setColor(theme.divider);
                    c.drawRect(rr - 0.5f * dp, 12 * dp, rr + 0.5f * dp, h - 12 * dp, paint);
                }
            }
        }
        c.restore();
    }

    private void drawMode(Canvas c, float h) {
        String[] labels = {"あ", "A", "1"};
        paint.setTextAlign(Paint.Align.LEFT);
        float[] widths = new float[3];
        float total = 0;
        for (int i = 0; i < 3; i++) {
            boolean on = i == mode;
            paint.setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            paint.setTextSize((on ? 21 : 13) * dp);
            widths[i] = paint.measureText(labels[i]) + 1 * dp;
            total += widths[i];
        }
        float x = (modeW - total) / 2;
        for (int i = 0; i < 3; i++) {
            boolean on = i == mode;
            paint.setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            paint.setTextSize((on ? 21 : 13) * dp);
            paint.setColor(on ? theme.modeOn : theme.modeOff);
            c.drawText(labels[i], x, h / 2 + 7 * dp, paint);
            x += widths[i];
        }
        paint.setTypeface(Typeface.DEFAULT);
    }

    private void drawIcons(Canvas c, float w, float h) {
        paint.setTextSize(14 * dp);
        paint.setTextAlign(Paint.Align.CENTER);
        float[] iw = new float[ICONS.length];
        float total = 0;
        for (int i = 0; i < ICONS.length; i++) {
            iw[i] = i == ICON_SETTINGS ? 48 * dp : Math.max(52 * dp, paint.measureText(ICONS[i]) + 20 * dp);
            total += iw[i];
        }
        float x = w - total;
        for (int i = 0; i < ICONS.length; i++) {
            iconRects[i].set(x, 0, x + iw[i], h);
            paint.setColor(theme.keySub);
            if (i == ICON_SETTINGS) {
                drawGear(c, x + iw[i] / 2, h / 2, 10 * dp);
            } else {
                c.drawText(ICONS[i], x + iw[i] / 2, h / 2 - (paint.ascent() + paint.descent()) / 2, paint);
            }
            x += iw[i];
        }
    }

    /** 設定の歯車。中心 (cx, cy)、外側の半径 r。 */
    private void drawGear(Canvas c, float cx, float cy, float r) {
        android.graphics.Path p = new android.graphics.Path();
        int teeth = 8;
        float inner = r * 0.74f;
        for (int t = 0; t < teeth * 4; t++) {
            // 歯 1 つを 4 つの点（谷・山・山・谷）で描く
            double a = Math.PI * 2 * (t + 0.5) / (teeth * 4);
            float rr = (t % 4 == 1 || t % 4 == 2) ? r : inner;
            float px = cx + (float) (Math.cos(a) * rr), py = cy + (float) (Math.sin(a) * rr);
            if (t == 0) p.moveTo(px, py); else p.lineTo(px, py);
        }
        p.close();
        p.addCircle(cx, cy, r * 0.34f, android.graphics.Path.Direction.CW);
        p.setFillType(android.graphics.Path.FillType.EVEN_ODD);
        paint.setStyle(Paint.Style.FILL);
        c.drawPath(p, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = x;
                dragging = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && Math.abs(x - downX) > 10 * dp) dragging = true;
                if (dragging && !items.isEmpty()) {
                    float max = Math.max(0, contentW - (getWidth() - modeW));
                    scroll = Math.max(0, Math.min(max, scroll - (x - lastX)));
                    invalidate();
                }
                lastX = x;
                return true;
            case MotionEvent.ACTION_UP:
                if (!dragging) tap(x, e.getY());
                return true;
        }
        return super.onTouchEvent(e);
    }

    private void tap(float x, float y) {
        if (listener == null) return;
        if (x < modeW) {
            listener.onModeTap();
            return;
        }
        if (items.isEmpty()) {
            for (int i = 0; i < iconRects.length; i++) {
                if (iconRects[i].contains(x, y)) {
                    listener.onIconTap(i);
                    return;
                }
            }
            return;
        }
        float cx = x - modeW + scroll;
        for (int i = 0; i < rects.size(); i++) {
            RectF r = rects.get(i);
            if (cx >= r.left && cx < r.right) {
                listener.onCandidateTap(i);
                return;
            }
        }
    }
}
