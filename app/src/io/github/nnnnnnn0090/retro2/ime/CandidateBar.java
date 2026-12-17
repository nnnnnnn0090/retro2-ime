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
 * 候補が無いときは、右端に「配列・記号・設定・▼」のボタンを出す。
 */
final class CandidateBar extends View {
    static final int ICON_LAYOUT = 0, ICON_SYMBOL = 1, ICON_SETTINGS = 2, ICON_HIDE = 3;
    private static final String[] ICONS = {"配列", "記号", "設定", "▼"};
    private static final String DICT_MISSING = "辞書を入れる";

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

    private boolean dictMissing;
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

    /** 辞書が入っていないときは「設定」の代わりに「辞書を入れる」を目立たせて出す。 */
    void setDictMissing(boolean m) {
        if (dictMissing != m) {
            dictMissing = m;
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
        c.drawColor(theme.barBg);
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
            iw[i] = Math.max(52 * dp, paint.measureText(label(i)) + 20 * dp);
            total += iw[i];
        }
        float x = w - total;
        for (int i = 0; i < ICONS.length; i++) {
            iconRects[i].set(x, 0, x + iw[i], h);
            boolean warn = i == ICON_SETTINGS && dictMissing;
            paint.setColor(warn ? theme.accent : theme.keySub);
            c.drawText(label(i), x + iw[i] / 2, h / 2 - (paint.ascent() + paint.descent()) / 2, paint);
            x += iw[i];
        }
    }

    private String label(int i) {
        return i == ICON_SETTINGS && dictMissing ? DICT_MISSING : ICONS[i];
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
