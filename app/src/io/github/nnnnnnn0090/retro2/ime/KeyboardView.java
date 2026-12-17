package io.github.nnnnnnn0090.retro2.ime;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;

/** 画面のキーボード（テンキーと QWERTY）。キーを描いて、タップとフリックを伝える。 */
final class KeyboardView extends View {
    static final int C_KANA = 1, C_CHAR = 2, C_DEL = 3, C_LEFT = 4, C_RIGHT = 5, C_SPACE = 6, C_ENTER = 7,
            C_MODE = 8, C_SYMBOL = 9, C_REVERSE = 10, C_SHIFT = 11, C_LAYOUT = 12;

    /** フリックの向き。 */
    static final int F_NONE = 0, F_LEFT = 1, F_UP = 2, F_RIGHT = 3, F_DOWN = 4;

    interface Listener {
        /** index はテンキーの 0〜11（10=*、11=#）、flick は向き、text は QWERTY の文字。 */
        void onKey(int code, int index, int flick, String text);
    }

    private static final class Key {
        int code, index = -1;
        String label, sub, text;
        float weight;
        boolean fn, repeat;
        final RectF r = new RectF();
    }

    private final ArrayList<ArrayList<Key>> rows = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final float dp;
    private Theme theme;
    private Listener listener;

    private boolean qwerty, shift, composing;
    private int mode;
    private String enterLabel = "改行";
    private float rowHeight;
    /** フリックの案内を、このビューの上（候補の帯の上）・下（ナビゲーションバーの分）にどれだけはみ出して描けるか。 */
    private float overTop, overBottom;

    private Key pressed;
    private float downX, downY;
    private int flick;
    private boolean longFired;
    private String[] flickChars;

    KeyboardView(Context c, Theme theme) {
        super(c);
        this.theme = theme;
        dp = c.getResources().getDisplayMetrics().density;
        paint.setTextAlign(Paint.Align.CENTER);
        build();
    }

    void setListener(Listener l) { listener = l; }

    void setTheme(Theme t) {
        theme = t;
        invalidate();
    }

    boolean isQwerty() { return qwerty; }

    void setOverflow(float top, float bottom) {
        overTop = top;
        overBottom = bottom;
    }

    /** 表示を変える。同じなら何もしない。 */
    void configure(boolean qwerty, int mode, boolean shift, boolean composing, String enterLabel) {
        if (this.qwerty == qwerty && this.mode == mode && this.shift == shift && this.composing == composing
                && this.enterLabel.equals(enterLabel)) return;
        boolean relayout = this.qwerty != qwerty || (this.mode == Ime.MODE_NUM) != (mode == Ime.MODE_NUM);
        this.qwerty = qwerty;
        this.mode = mode;
        this.shift = shift;
        this.composing = composing;
        this.enterLabel = enterLabel;
        build();
        if (relayout) requestLayout();
        layoutKeys();
        invalidate();
    }

    private boolean useQwerty() { return qwerty && mode != Ime.MODE_NUM; }

    private void build() {
        rows.clear();
        if (useQwerty()) buildQwerty(); else build12();
    }

    private Key key(ArrayList<Key> row, int code, String label, float w) {
        Key k = new Key();
        k.code = code;
        k.label = label;
        k.weight = w;
        k.fn = code != C_KANA && code != C_CHAR && code != C_SPACE;
        k.repeat = code == C_DEL || code == C_LEFT || code == C_RIGHT;
        row.add(k);
        return k;
    }

    private Key kana(ArrayList<Key> row, int idx) {
        String label, sub = null;
        if (mode == Ime.MODE_NUM) {
            label = idx == 10 ? "*" : idx == 11 ? "#" : String.valueOf(idx);
        } else if (mode == Ime.MODE_ALPHA) {
            String[] l = {"␣", "@/.", "ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ", "a/A", ".,?!"};
            label = l[idx];
            if (idx < 10) sub = String.valueOf(idx);
        } else {
            String[] l = {"わ", "あ", "か", "さ", "た", "な", "は", "ま", "や", "ら", "゛゜小", "、。?!"};
            label = l[idx];
        }
        Key k = key(row, C_KANA, label, 1);
        k.index = idx;
        k.sub = sub;
        return k;
    }

    private String modeLabel() {
        return mode == Ime.MODE_HIRA ? "あ→A" : mode == Ime.MODE_ALPHA ? "A→1" : "1→あ";
    }

    private void build12() {
        ArrayList<Key> r0 = new ArrayList<>(), r1 = new ArrayList<>(), r2 = new ArrayList<>(), r3 = new ArrayList<>();
        key(r0, C_REVERSE, "↶", 1);
        kana(r0, 1); kana(r0, 2); kana(r0, 3);
        key(r0, C_DEL, "⌫", 1);
        key(r1, C_LEFT, "◀", 1);
        kana(r1, 4); kana(r1, 5); kana(r1, 6);
        key(r1, C_RIGHT, "▶", 1);
        key(r2, C_SYMBOL, "記号", 1);
        kana(r2, 7); kana(r2, 8); kana(r2, 9);
        key(r2, C_SPACE, composing ? "変換" : "空白", 1);
        key(r3, C_MODE, modeLabel(), 1);
        kana(r3, 10); kana(r3, 0); kana(r3, 11);
        key(r3, C_ENTER, enterLabel, 1);
        rows.add(r0); rows.add(r1); rows.add(r2); rows.add(r3);
    }

    private void buildQwerty() {
        String[] lines = {"qwertyuiop", "asdfghjkl-", "zxcvbnm"};
        boolean kana = mode == Ime.MODE_HIRA;
        ArrayList<Key> r0 = new ArrayList<>(), r1 = new ArrayList<>(), r2 = new ArrayList<>(), r3 = new ArrayList<>();
        ArrayList<ArrayList<Key>> lr = new ArrayList<>();
        lr.add(r0); lr.add(r1); lr.add(r2);
        key(r2, C_SHIFT, shift ? "⇪" : "⇧", 1.5f);
        for (int i = 0; i < 3; i++) {
            for (char ch : lines[i].toCharArray()) {
                String t = String.valueOf(shift && !kana ? Character.toUpperCase(ch) : ch);
                String label = kana && ch == '-' ? "ー" : t;
                Key k = key(lr.get(i), C_CHAR, label, 1);
                k.text = t;
            }
        }
        key(r2, C_DEL, "⌫", 1.5f);
        key(r3, C_MODE, modeLabel(), 1.5f);
        key(r3, C_SYMBOL, "記号", 1);
        Key comma = key(r3, C_CHAR, kana ? "、" : ",", 1);
        comma.text = ",";
        key(r3, C_SPACE, composing ? "変換" : "空白", 4);
        Key period = key(r3, C_CHAR, kana ? "。" : ".", 1);
        period.text = ".";
        key(r3, C_ENTER, enterLabel, 1.5f);
        rows.add(r0); rows.add(r1); rows.add(r2); rows.add(r3);
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        rowHeight = (useQwerty() ? 50 : 54) * dp;
        int h = (int) (rows.size() * rowHeight + 6 * dp);
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        layoutKeys();
    }

    private void layoutKeys() {
        float w = getWidth(), pad = 3 * dp;
        if (w == 0) return;
        rowHeight = (useQwerty() ? 50 : 54) * dp;
        float y = 3 * dp;
        for (ArrayList<Key> row : rows) {
            float total = 0;
            for (Key k : row) total += k.weight;
            float unit = w / (useQwerty() ? Math.max(total, 10f) : total);
            float rowW = unit * total, x = (w - rowW) / 2;
            for (Key k : row) {
                k.r.set(x + pad, y + pad, x + unit * k.weight - pad, y + rowHeight - pad);
                x += unit * k.weight;
            }
            y += rowHeight;
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        // 外にはみ出して描けるようにしてあるので、背景は自分の範囲だけ塗る
        paint.setColor(theme.bg);
        c.drawRect(0, 0, getWidth(), getHeight(), paint);
        float rad = 6 * dp;
        for (ArrayList<Key> row : rows) {
            for (Key k : row) {
                paint.setColor(k == pressed ? theme.keyPressed : k.fn ? theme.keyFnBg : theme.keyBg);
                c.drawRoundRect(k.r, rad, rad, paint);
                paint.setColor(theme.keyText);
                float size = k.code == C_KANA && mode == Ime.MODE_HIRA && k.index < 10 ? 22 : k.fn || k.label.length() > 2 ? 14 : 19;
                if (k.code == C_CHAR) size = 20;
                paint.setTextSize(size * dp);
                float cy = k.r.centerY() - (paint.ascent() + paint.descent()) / 2;
                if (k.sub != null) cy -= 5 * dp;
                c.drawText(k.label, k.r.centerX(), cy, paint);
                if (k.sub != null) {
                    paint.setColor(theme.keySub);
                    paint.setTextSize(10 * dp);
                    c.drawText(k.sub, k.r.centerX(), k.r.bottom - 5 * dp, paint);
                }
            }
        }
        if (pressed != null && flickChars != null) drawFlickGuide(c, pressed);
    }

    /** 押しているキーのまわりに、フリックで出る文字を描く。 */
    private void drawFlickGuide(Canvas c, Key k) {
        float cw = k.r.width(), ch = k.r.height();
        float[][] pos = {{0, 0}, {-cw, 0}, {0, -ch}, {cw, 0}, {0, ch}};
        for (int d = 0; d < 5; d++) {
            if (d >= flickChars.length) break;
            String s = flickChars[d];
            if (s == null || s.trim().isEmpty()) continue;
            if (d != 0 && flick != d && flick != F_NONE) continue;
            RectF r = new RectF(k.r);
            r.offset(pos[d][0], pos[d][1]);
            // 描ける範囲（候補の帯の上の端から、ナビゲーションバーの下の端まで）からはみ出さないように寄せる
            float top = -overTop, bottom = getHeight() + overBottom;
            if (r.top < top) r.offset(0, top - r.top);
            if (r.bottom > bottom) r.offset(0, bottom - r.bottom);
            if (r.left < 0) r.offset(-r.left, 0);
            if (r.right > getWidth()) r.offset(getWidth() - r.right, 0);
            paint.setColor(d == flick ? theme.accent : theme.keyPressed);
            c.drawRoundRect(r, 6 * dp, 6 * dp, paint);
            paint.setColor(d == flick ? 0xffffffff : theme.keyText);
            paint.setTextSize(22 * dp);
            c.drawText(s, r.centerX(), r.centerY() - (paint.ascent() + paint.descent()) / 2, paint);
        }
    }

    private Key keyAt(float x, float y) {
        Key best = null;
        float bd = Float.MAX_VALUE;
        for (ArrayList<Key> row : rows) {
            for (Key k : row) {
                if (k.r.contains(x, y)) return k;
                float dx = Math.max(Math.max(k.r.left - x, 0), x - k.r.right);
                float dy = Math.max(Math.max(k.r.top - y, 0), y - k.r.bottom);
                float d = dx * dx + dy * dy;
                if (d < bd) {
                    bd = d;
                    best = k;
                }
            }
        }
        return bd < 100 * dp * dp ? best : null;
    }

    private final Runnable repeat = new Runnable() {
        @Override
        public void run() {
            if (pressed == null) return;
            fire(pressed, F_NONE);
            handler.postDelayed(this, 60);
        }
    };

    private final Runnable longPress = new Runnable() {
        @Override
        public void run() {
            if (pressed == null) return;
            if (pressed.code == C_MODE) {
                longFired = true;
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                if (listener != null) listener.onKey(C_LAYOUT, -1, F_NONE, null);
                pressed = null;
                invalidate();
            }
        }
    };

    private void fire(Key k, int f) {
        if (listener != null) listener.onKey(k.code, k.index, f, k.text);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        int i = e.getActionIndex();
        switch (a) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN:
                if (pressed != null) release();
                press(e.getX(i), e.getY(i));
                return true;
            case MotionEvent.ACTION_MOVE:
                if (pressed != null && pressed.code == C_KANA && flickChars != null) {
                    int idx = e.getPointerCount() - 1;
                    int nf = flickDir(e.getX(idx) - downX, e.getY(idx) - downY);
                    if (nf != flick) {
                        flick = nf;
                        invalidate();
                    }
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
                if (pressed != null) release();
                return true;
            case MotionEvent.ACTION_CANCEL:
                cancel();
                return true;
        }
        return super.onTouchEvent(e);
    }

    private int flickDir(float dx, float dy) {
        float th = 22 * dp;
        if (dx * dx + dy * dy < th * th) return F_NONE;
        if (Math.abs(dx) > Math.abs(dy)) return dx < 0 ? F_LEFT : F_RIGHT;
        return dy < 0 ? F_UP : F_DOWN;
    }

    private void press(float x, float y) {
        Key k = keyAt(x, y);
        if (k == null) return;
        pressed = k;
        downX = x;
        downY = y;
        flick = F_NONE;
        longFired = false;
        flickChars = null;
        if (k.code == C_KANA && mode != Ime.MODE_NUM && k.index != 10) {
            String s = (mode == Ime.MODE_ALPHA ? Kana.FLICK_ALPHA : Kana.FLICK_HIRA)[k.index];
            if (s != null) {
                flickChars = new String[5];
                for (int d = 0; d < 5 && d < s.length(); d++) flickChars[d] = String.valueOf(s.charAt(d));
            }
        }
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        if (k.repeat) {
            fire(k, F_NONE);
            handler.postDelayed(repeat, 400);
        } else if (k.code == C_MODE) {
            handler.postDelayed(longPress, 500);
        }
        invalidate();
    }

    private void release() {
        Key k = pressed;
        handler.removeCallbacks(repeat);
        handler.removeCallbacks(longPress);
        pressed = null;
        if (k != null && !k.repeat && !longFired) fire(k, flick);
        flick = F_NONE;
        flickChars = null;
        invalidate();
    }

    private void cancel() {
        handler.removeCallbacks(repeat);
        handler.removeCallbacks(longPress);
        pressed = null;
        flickChars = null;
        invalidate();
    }
}
