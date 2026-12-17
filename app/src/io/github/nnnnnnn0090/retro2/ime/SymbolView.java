package io.github.nnnnnnn0090.retro2.ime;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;

/** 記号・顔文字・絵文字の一覧。タップでも、十字キーと決定キーでも選べる。 */
final class SymbolView extends View {
    interface Listener {
        void onSymbol(String s);

        void onSymbolClose();
    }

    private static final String[] TABS = {"記号", "顔文字", "絵文字", "閉じる"};
    private static final String SYMBOLS =
            "、。，．・：；？！ー～…‥「」『』（）［］【】〔〕｛｝〈〉《》“”‘’＋－±×÷＝≠＜＞≦≧∞∴∵"
                    + "♂♀°′″℃￥＄¢£％＃＆＊＠§☆★○●◎◇◆□■△▲▽▼※〒→←↑↓⇒⇔∀∃∈∋⊆⊇⊂⊃∪∩∧∨¬"
                    + "√∂∇≡≒≪≫∫∬Å‰♯♭♪†‡¶♡♥♤♠♧♣♢♦〃々〆〇／＼｜＿＾￣"
                    + "!\"#$%&'()*+,-./:;<=>?@[\\]^_`{|}~";
    private static final String[] KAOMOJI = {
            "(^_^)", "(^o^)", "(*^_^*)", "(^_^;)", "(T_T)", "(>_<)", "(-_-)", "(・∀・)", "(´・ω・`)", "(^^)",
            "(^^;", "m(_ _)m", "(*´▽`*)", "(￣▽￣)", "(≧▽≦)", "(￣ー￣)", "(;_;)", "(ToT)", "(゜o゜)", "(・_・;)",
            "(-.-)zzZ", "(^-^)/", "ヽ(^o^)丿", "(*_*)", "(=_=)", "(｀・ω・´)", "(｡>﹏<｡)", "(*ﾟ▽ﾟ*)", "＼(^o^)／", "(^_-)-☆",
            "(￣□￣;)", "(・o・)", "(^_^)v", "orz", "(；´Д｀)", "(´；ω；`)", "( ´ ▽ ` )ﾉ", "(￣∇￣)", "(-_-;)", "(°ー°)",
    };

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private Theme theme;
    private Listener listener;
    private final ArrayList<ArrayList<String>> lists = new ArrayList<>();
    private int tab, sel, height;
    private float scroll;
    private float downX, downY, lastY;
    private boolean dragging;

    SymbolView(Context c, Theme theme) {
        super(c);
        this.theme = theme;
        dp = c.getResources().getDisplayMetrics().density;
        paint.setTextAlign(Paint.Align.CENTER);
        ArrayList<String> sym = new ArrayList<>();
        for (int i = 0; i < SYMBOLS.length(); i++) sym.add(String.valueOf(SYMBOLS.charAt(i)));
        ArrayList<String> kao = new ArrayList<>();
        java.util.Collections.addAll(kao, KAOMOJI);
        lists.add(sym);
        lists.add(kao);
        lists.add(null); // 絵文字は最初に開いたときに作る（字があるか調べるのに時間がかかるため）
    }

    private ArrayList<String> list(int t) {
        if (lists.get(t) == null) lists.set(t, emoji());
        return lists.get(t);
    }

    private ArrayList<String> emoji() {
        ArrayList<String> out = new ArrayList<>();
        int[][] ranges = {{0x1F600, 0x1F64F}, {0x1F90C, 0x1F9FF}, {0x1F493, 0x1F49F}, {0x2764, 0x2764},
                {0x1F300, 0x1F320}, {0x1F330, 0x1F393}, {0x1F3A0, 0x1F3FA}, {0x1F400, 0x1F4FC},
                {0x1F500, 0x1F53D}, {0x1F680, 0x1F6C5}, {0x2600, 0x2604}, {0x2614, 0x2615}, {0x26A1, 0x26A1},
                {0x26BD, 0x26BE}, {0x26C4, 0x26C5}, {0x2705, 0x2705}, {0x270A, 0x270B}, {0x2728, 0x2728},
                {0x274C, 0x274C}, {0x2753, 0x2755}, {0x2795, 0x2797}, {0x27B0, 0x27B0}, {0x2B50, 0x2B50}};
        for (int[] r : ranges) {
            for (int cp = r[0]; cp <= r[1]; cp++) {
                String s = new String(Character.toChars(cp));
                if (!out.contains(s) && paint.hasGlyph(s)) out.add(s);
            }
        }
        return out;
    }

    void setListener(Listener l) { listener = l; }

    void setTheme(Theme t) {
        theme = t;
        invalidate();
    }

    void setPanelHeight(int h) {
        if (height != h) {
            height = h;
            requestLayout();
        }
    }

    void reset() {
        sel = 0;
        scroll = 0;
        invalidate();
    }

    private int cols() {
        return tab == 1 ? 3 : 8;
    }

    private float cellH() { return 44 * dp; }

    private float tabH() { return 40 * dp; }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        setMeasuredDimension(MeasureSpec.getSize(wSpec), height > 0 ? height : (int) (216 * dp));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        // 外にはみ出して描けるようにしてあるので、背景は自分の範囲だけ塗る
        paint.setColor(theme.bg);
        c.drawRect(0, 0, getWidth(), getHeight(), paint);
        float tw = w / TABS.length;
        for (int i = 0; i < TABS.length; i++) {
            paint.setColor(i == tab ? theme.keyBg : theme.keyFnBg);
            c.drawRect(i * tw, 0, (i + 1) * tw - 1 * dp, tabH(), paint);
            paint.setColor(i == tab ? theme.accent : theme.keyText);
            paint.setTextSize(14 * dp);
            c.drawText(TABS[i], i * tw + tw / 2, tabH() / 2 - (paint.ascent() + paint.descent()) / 2, paint);
        }
        ArrayList<String> list = list(tab);
        int cols = cols();
        float cw = w / cols, ch = cellH();
        c.save();
        c.clipRect(0, tabH(), w, h);
        paint.setTextSize((tab == 1 ? 15 : 21) * dp);
        for (int i = 0; i < list.size(); i++) {
            float x = (i % cols) * cw, y = tabH() + (i / cols) * ch - scroll;
            if (y + ch < tabH() || y > h) continue;
            if (i == sel) {
                paint.setColor(theme.candSel);
                c.drawRoundRect(x + 2 * dp, y + 2 * dp, x + cw - 2 * dp, y + ch - 2 * dp, 6 * dp, 6 * dp, paint);
                paint.setColor(theme.candSelText);
            } else {
                paint.setColor(theme.keyText);
            }
            c.drawText(list.get(i), x + cw / 2, y + ch / 2 - (paint.ascent() + paint.descent()) / 2, paint);
        }
        c.restore();
    }

    /** 十字キーで選択を動かす。 */
    void move(int dx, int dy) {
        ArrayList<String> list = list(tab);
        int cols = cols();
        int n = sel + dx + dy * cols;
        if (n < 0 || n >= list.size()) return;
        sel = n;
        float ch = cellH(), y = (sel / cols) * ch, view = getHeight() - tabH();
        if (y < scroll) scroll = y;
        else if (y + ch > scroll + view) scroll = y + ch - view;
        invalidate();
    }

    void nextTab() {
        tab = (tab + 1) % 3;
        reset();
    }

    String selected() {
        ArrayList<String> list = list(tab);
        return sel >= 0 && sel < list.size() ? list.get(sel) : null;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = x;
                downY = lastY = y;
                dragging = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && Math.abs(y - downY) > 10 * dp) dragging = true;
                if (dragging) {
                    int rowsN = (list(tab).size() + cols() - 1) / cols();
                    float max = Math.max(0, rowsN * cellH() - (getHeight() - tabH()));
                    scroll = Math.max(0, Math.min(max, scroll - (y - lastY)));
                    invalidate();
                }
                lastY = y;
                return true;
            case MotionEvent.ACTION_UP:
                if (!dragging) tap(x, y);
                return true;
        }
        return super.onTouchEvent(e);
    }

    private void tap(float x, float y) {
        if (listener == null) return;
        float w = getWidth();
        if (y < tabH()) {
            int t = (int) (x / (w / TABS.length));
            if (t == 3) listener.onSymbolClose();
            else if (t != tab) {
                tab = t;
                reset();
            }
            return;
        }
        int cols = cols();
        int i = (int) ((y - tabH() + scroll) / cellH()) * cols + (int) (x / (w / cols));
        ArrayList<String> list = list(tab);
        if (i >= 0 && i < list.size()) {
            sel = i;
            invalidate();
            listener.onSymbol(list.get(i));
        }
    }
}
