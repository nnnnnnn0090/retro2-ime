package io.github.nnnnnnn0090.retro2.ime;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * 設定画面。キーボードを使えるようにする手順、試し打ち、配列・トグル・単語登録・学習の設定、本体キーの説明。
 * 色は端末の壁紙の色（Material You）に合わせる。
 */
public final class SettingsActivity extends Activity {
    static final String PREFS = "settings";
    /** 日本語（ひらがな）で QWERTY を使うか */
    static final String KEY_QWERTY = "qwerty";
    /** 英字で QWERTY を使うか */
    static final String KEY_QWERTY_EN = "qwerty_en";
    static final String KEY_TOGGLE_TIMEOUT = "toggle_timeout";
    static final String KEY_LEARN = "learn";
    static final String KEY_HISTORY_GEN = "history_gen";

    private static final String REPO_URL = "https://github.com/nnnnnnn0090/retro2-ime";
    private static final String SUPPORT_URL = "https://github.com/nnnnnnn0090/retro2-support";

    static boolean qwerty(SharedPreferences p, boolean english) {
        return p.getBoolean(english ? KEY_QWERTY_EN : KEY_QWERTY, false);
    }

    private SharedPreferences prefs;
    private UserDict udict;
    private float density;

    // 色（端末の配色から）
    private int cBg, cCard, cField, cText, cSub, cAccent, cOnAccent, cAccentBox, cOnAccentBox, cLine, cError, cRipple;

    private LinearLayout statusBox, wordList;
    private TextView wordCount, wordMsg;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        udict = UserDict.get(this);
        density = getResources().getDisplayMetrics().density;
        loadColors();

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), dp(32));

        box.addView(hero());
        statusBox = new LinearLayout(this);
        statusBox.setOrientation(LinearLayout.VERTICAL);
        box.addView(statusBox);

        // ---- 試し打ち
        box.addView(section("試し打ち"));
        LinearLayout tryCard = card();
        EditText test = field("ここをタップして打ってみる", false);
        test.setMinLines(3);
        test.setGravity(Gravity.TOP | Gravity.START);
        tryCard.addView(padded(test));
        box.addView(tryCard);

        // ---- 画面のキーボード
        box.addView(section("画面のキーボード"));
        LinearLayout kb = card();
        kb.addView(switchRow("日本語は QWERTY", "ローマ字で入力します。オフならテンキー（フリック・トグル）", KEY_QWERTY, false));
        kb.addView(line());
        kb.addView(switchRow("英字は QWERTY", "オフならテンキー（フリック・トグル）", KEY_QWERTY_EN, false));
        kb.addView(line());
        LinearLayout tg = new LinearLayout(this);
        tg.setOrientation(LinearLayout.VERTICAL);
        tg.setPadding(dp(20), dp(16), dp(20), dp(18));
        tg.addView(title("トグルの自動確定"));
        tg.addView(summary("同じキーを続けて押すとき、この時間が過ぎたら次の文字に進みます"));
        int[] values = {0, 700, 1000, 1500};
        String[] labels = {"しない", "0.7 秒", "1 秒", "1.5 秒"};
        tg.addView(segmented(labels, indexOf(values, prefs.getInt(KEY_TOGGLE_TIMEOUT, 1000)),
                i -> prefs.edit().putInt(KEY_TOGGLE_TIMEOUT, values[i]).apply()));
        kb.addView(tg);
        box.addView(kb);
        box.addView(hint("キーボードの「あ→A」キーを長押しすると、そのときの入力モードの配列（テンキー・QWERTY）を切り替えられます。"));

        // ---- 単語登録
        LinearLayout wordHead = section("単語登録");
        wordCount = new TextView(this);
        wordCount.setTextSize(12);
        wordCount.setTextColor(cOnAccentBox);
        wordCount.setPadding(dp(8), dp(1), dp(8), dp(1));
        wordCount.setBackground(round(cAccentBox, 10));
        LinearLayout.LayoutParams wcl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wcl.leftMargin = dp(8);
        wordHead.addView(wordCount, wcl);
        box.addView(wordHead);
        LinearLayout wc = card();
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(16), dp(16), dp(16), dp(12));
        EditText reading = field("読み（ひらがな）", true);
        EditText word = field("単語", true);
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fl.bottomMargin = dp(10);
        form.addView(reading, fl);
        form.addView(word, new LinearLayout.LayoutParams(fl));
        wordMsg = summary("");
        wordMsg.setVisibility(View.GONE);
        form.addView(wordMsg);
        Runnable register = () -> {
            String r = UserDict.normalizeReading(reading.getText().toString().trim());
            String w = word.getText().toString().trim();
            if (r == null) {
                wordMessage("読みは、ひらがなで " + UserDict.MAX_READING + " 文字までにしてください", true);
            } else if (w.isEmpty() || w.length() > UserDict.MAX_WORD || w.contains("\t")) {
                wordMessage("単語は " + UserDict.MAX_WORD + " 文字までにしてください", true);
            } else if (!udict.add(r, w)) {
                wordMessage("登録できませんでした（" + UserDict.MAX_COUNT + " 個まで）", true);
            } else {
                reading.setText("");
                word.setText("");
                reading.requestFocus();
                wordMessage("「" + w + "」（" + r + "）を登録しました", false);
                refreshWords();
            }
        };
        word.setImeOptions(EditorInfo.IME_ACTION_DONE);
        word.setOnEditorActionListener((v, a, e) -> {
            register.run();
            return true;
        });
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44));
        al.gravity = Gravity.END;
        al.topMargin = dp(4);
        form.addView(pill("＋ 登録する", v -> register.run()), al);
        wc.addView(form);
        wordList = new LinearLayout(this);
        wordList.setOrientation(LinearLayout.VERTICAL);
        wc.addView(wordList);
        box.addView(wc);
        box.addView(hint("登録した単語は、その読みを打ったときに候補の先頭のほうに出ます。文の途中でも変換に使います。"));
        refreshWords();

        // ---- 学習
        box.addView(section("学習"));
        LinearLayout lc = card();
        lc.addView(switchRow("変換を学習する", "確定した言葉と、その次に打った言葉を覚えて、次から先に出します", KEY_LEARN, true));
        lc.addView(line());
        lc.addView(actionRow("覚えた内容を消す", "学習した変換と次の言葉をすべて消します", cError, v -> new AlertDialog.Builder(this)
                .setTitle("覚えた内容を消す")
                .setMessage("学習した変換と次の言葉をすべて消します。元に戻せません。")
                .setPositiveButton("消す", (d, w) -> {
                    //noinspection ResultOfMethodCallIgnored
                    new File(getFilesDir(), "history.tsv").delete();
                    //noinspection ResultOfMethodCallIgnored
                    new File(getFilesDir(), "next.tsv").delete();
                    prefs.edit().putInt(KEY_HISTORY_GEN, prefs.getInt(KEY_HISTORY_GEN, 0) + 1).apply();
                    Toast.makeText(this, "消しました", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("やめる", null)
                .show()));
        box.addView(lc);
        box.addView(hint("覚えた内容はこの端末の中だけに保存します。パスワードの欄では覚えません。"));

        // ---- 本体キー
        box.addView(section("本体キーの使い方"));
        LinearLayout keys = card();
        keys.setPadding(0, dp(10), 0, dp(10));
        String[][] rows = {
                {"0〜9", "トグル入力（2 を 2 回で「き」）"},
                {"＊", "濁点・半濁点・小文字（英字は大文字・小文字）"},
                {"＃", "句読点"},
                {"通話", "トグルを 1 つ戻す"},
                {"↓", "候補を選び始める（確定したあとの次の言葉も）"},
                {"← →", "候補を移動"},
                {"OK", "確定"},
                {"クリア", "1 文字消す・候補の選択をやめる"},
                {"III", "あ / A / 1 の切り替え。長押しで入力方法の選択"},
                {"IV", "記号・顔文字・絵文字。↑↓←→ で選んで OK、III で種類、IV かクリアで閉じる"},
        };
        for (String[] r : rows) keys.addView(keyRow(r[0], r[1]));
        box.addView(keys);
        box.addView(hint("本体キーで打ち始めると、画面のキーボードは引っ込んで下の帯（入力モードと候補）だけになります。"
                + "入力欄をタップすると画面のキーボードに戻ります。III・IV キーを使うには RETRO II 対応パック v0.3 以降が必要です。"));

        // ---- このアプリについて
        box.addView(section("このアプリについて"));
        LinearLayout ab = card();
        ab.addView(infoRow("バージョン", versionName(), null));
        ab.addView(line());
        ab.addView(infoRow("プライバシー", "入力した文字はどこにも送りません。このアプリはインターネットを使いません", null));
        ab.addView(line());
        ab.addView(infoRow("ソースコード", "GitHub で見る", v -> open(REPO_URL)));
        ab.addView(line());
        ab.addView(infoRow("RETRO II 対応パック", "III・IV キーや蓋の連動など", v -> open(SUPPORT_URL)));
        ab.addView(line());
        ab.addView(infoRow("辞書のライセンス", "Mozc 辞書・Mozc UT 辞書（CC BY-SA 4.0 ほか）", v -> showDictLicense()));
        box.addView(ab);
        box.addView(hint("かな漢字変換の辞書には、Mozc のオープンソース辞書（Google、IPAdic を含む）と、"
                + "Mozc UT 辞書（utuhiro78、日本語版ウィキペディアの記事名・SudachiDict・人名・郵便番号データから作成）を使っています。"));

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(cBg);
        sv.addView(box);
        sv.setOnApplyWindowInsetsListener((v, ins) -> {
            Insets i = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return ins;
        });
        setContentView(sv);
        getWindow().getDecorView().setBackgroundColor(cBg);
        if (!isDark()) {
            int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            getWindow().getInsetsController().setSystemBarsAppearance(light, light);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        // 入力方法の選択（ダイアログ）を閉じたときにも、上のカードを更新する
        if (hasFocus) refreshStatus();
    }

    // ---------------------------------------------------------------- 色

    private boolean isDark() {
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    private void loadColors() {
        boolean d = isDark();
        cBg = getColor(d ? android.R.color.system_neutral1_900 : android.R.color.system_neutral2_50);
        cCard = getColor(d ? android.R.color.system_neutral2_800 : android.R.color.system_neutral1_0);
        cField = getColor(d ? android.R.color.system_neutral2_900 : android.R.color.system_neutral2_50);
        cText = getColor(d ? android.R.color.system_neutral1_50 : android.R.color.system_neutral1_900);
        cSub = getColor(d ? android.R.color.system_neutral2_300 : android.R.color.system_neutral2_600);
        cAccent = getColor(d ? android.R.color.system_accent1_200 : android.R.color.system_accent1_600);
        cOnAccent = getColor(d ? android.R.color.system_accent1_800 : android.R.color.system_accent1_0);
        cAccentBox = getColor(d ? android.R.color.system_accent1_700 : android.R.color.system_accent1_100);
        cOnAccentBox = getColor(d ? android.R.color.system_accent1_100 : android.R.color.system_accent1_900);
        cLine = getColor(d ? android.R.color.system_neutral2_700 : android.R.color.system_neutral2_100);
        cError = d ? 0xffffb4ab : 0xffba1a1a;
        cRipple = (cText & 0x00ffffff) | 0x22000000;
    }

    // ---------------------------------------------------------------- 部品

    private int dp(float v) {
        return Math.round(v * density);
    }

    private GradientDrawable round(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private GradientDrawable oval(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    /** 押したときの波紋。mask が null なら四角。 */
    private Drawable ripple(Drawable content, Drawable mask) {
        return new RippleDrawable(ColorStateList.valueOf(cRipple), content, mask != null ? mask : new ColorDrawable(Color.WHITE));
    }

    private View hero() {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(dp(4), dp(24), dp(4), dp(20));
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(this);
        name.setText("RETRO II キーボード");
        name.setTextSize(24);
        name.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        name.setTextColor(cText);
        t.addView(name);
        TextView sub = new TextView(this);
        sub.setText("ガラケーのための日本語入力　v" + versionName());
        sub.setTextSize(13);
        sub.setTextColor(cSub);
        t.addView(sub);
        h.addView(t);
        return h;
    }

    private LinearLayout section(String s) {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(dp(12), dp(26), dp(12), dp(10));
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(14);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        t.setTextColor(cAccent);
        h.addView(t);
        return h;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(cCard, 24));
        c.setClipToOutline(true);
        return c;
    }

    private View padded(View v) {
        LinearLayout w = new LinearLayout(this);
        w.setPadding(dp(16), dp(16), dp(16), dp(16));
        w.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return w;
    }

    private View line() {
        View v = new View(this);
        v.setBackgroundColor(cLine);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lp.leftMargin = dp(20);
        lp.rightMargin = dp(20);
        v.setLayoutParams(lp);
        return v;
    }

    private TextView title(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(16);
        t.setTextColor(cText);
        return t;
    }

    private TextView summary(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(13);
        t.setTextColor(cSub);
        t.setPadding(0, dp(2), 0, 0);
        t.setLineSpacing(dp(2), 1);
        return t;
    }

    private TextView hint(String s) {
        TextView t = summary(s);
        t.setPadding(dp(16), dp(10), dp(16), 0);
        t.setTextSize(12);
        return t;
    }

    private EditText field(String hint, boolean single) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextSize(16);
        e.setTextColor(cText);
        e.setHintTextColor(cSub);
        if (single) e.setSingleLine(true);
        else e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        GradientDrawable bg = round(cField, 14);
        e.setBackground(bg);
        e.setPadding(dp(16), dp(12), dp(16), dp(12));
        e.setOnFocusChangeListener((v, f) -> bg.setStroke(f ? dp(2) : 0, cAccent));
        return e;
    }

    private View pill(String s, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(15);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(22), 0, dp(22), 0);
        t.setTextColor(cOnAccent);
        t.setBackground(ripple(round(cAccent, 22), round(Color.WHITE, 22)));
        t.setOnClickListener(l);
        return t;
    }

    private LinearLayout rowBase(View.OnClickListener l) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(20), dp(16), dp(16), dp(16));
        r.setMinimumHeight(dp(64));
        if (l != null) {
            r.setBackground(ripple(null, null));
            r.setOnClickListener(l);
        }
        return r;
    }

    private LinearLayout texts(String t, String s, int titleColor, int subColor) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView tt = title(t);
        tt.setTextColor(titleColor);
        col.addView(tt);
        if (s != null && !s.isEmpty()) {
            TextView st = summary(s);
            st.setTextColor(subColor);
            col.addView(st);
        }
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return col;
    }

    private View switchRow(String t, String s, String key, boolean def) {
        Switch sw = new Switch(this);
        sw.setChecked(prefs.getBoolean(key, def));
        int[][] st = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new ColorStateList(st, new int[]{cAccent, cSub}));
        sw.setTrackTintList(new ColorStateList(st, new int[]{cAccentBox, cLine}));
        sw.setOnCheckedChangeListener((v, on) -> prefs.edit().putBoolean(key, on).apply());
        LinearLayout r = rowBase(v -> sw.toggle());
        r.addView(texts(t, s, cText, cSub));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(12);
        r.addView(sw, lp);
        return r;
    }

    private View actionRow(String t, String s, int color, View.OnClickListener l) {
        LinearLayout r = rowBase(l);
        r.addView(texts(t, s, color, cSub));
        return r;
    }

    private View infoRow(String t, String s, View.OnClickListener l) {
        LinearLayout r = rowBase(l);
        r.addView(texts(t, s, cText, cSub));
        if (l != null) {
            TextView arrow = new TextView(this);
            arrow.setText("›");
            arrow.setTextSize(26);
            arrow.setTextColor(cSub);
            arrow.setPadding(dp(12), 0, dp(4), dp(3));
            r.addView(arrow);
        }
        return r;
    }

    /** 本体キーの説明の 1 行。左にキーの形の印。 */
    private View keyRow(String key, String desc) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(16), dp(6), dp(20), dp(6));
        TextView cap = new TextView(this);
        cap.setText(key);
        cap.setTextSize(13);
        cap.setTypeface(Typeface.DEFAULT_BOLD);
        cap.setTextColor(cOnAccentBox);
        cap.setGravity(Gravity.CENTER);
        GradientDrawable g = round(cAccentBox, 10);
        g.setStroke(dp(1), cAccent & 0x66ffffff);
        cap.setBackground(g);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(dp(60), dp(36));
        cl.rightMargin = dp(14);
        r.addView(cap, cl);
        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextSize(14);
        d.setTextColor(cText);
        d.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        r.addView(d);
        return r;
    }

    private interface IntConsumer {
        void accept(int i);
    }

    /** 横に並んだ選択肢（1 つだけ選べる）。 */
    private View segmented(String[] labels, int selected, IntConsumer onPick) {
        LinearLayout g = new LinearLayout(this);
        g.setOrientation(LinearLayout.HORIZONTAL);
        GradientDrawable outer = round(Color.TRANSPARENT, 22);
        outer.setStroke(dp(1), cLine);
        g.setBackground(outer);
        g.setPadding(dp(4), dp(4), dp(4), dp(4));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        gl.topMargin = dp(14);
        g.setLayoutParams(gl);
        List<TextView> items = new ArrayList<>();
        for (int i = 0; i < labels.length; i++) {
            TextView t = new TextView(this);
            t.setText(labels[i]);
            t.setTextSize(14);
            t.setGravity(Gravity.CENTER);
            int idx = i;
            t.setOnClickListener(v -> {
                for (int j = 0; j < items.size(); j++) styleSegment(items.get(j), j == idx);
                onPick.accept(idx);
            });
            items.add(t);
            g.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        }
        for (int j = 0; j < items.size(); j++) styleSegment(items.get(j), j == selected);
        return g;
    }

    private void styleSegment(TextView t, boolean on) {
        t.setTextColor(on ? cOnAccentBox : cSub);
        t.setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        t.setBackground(ripple(on ? round(cAccentBox, 18) : null, round(Color.WHITE, 18)));
    }

    private static int indexOf(int[] a, int v) {
        for (int i = 0; i < a.length; i++) if (a[i] == v) return i;
        return 0;
    }

    // ---------------------------------------------------------------- 状態

    private InputMethodManager imm() {
        return (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
    }

    private String versionName() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            return pi.versionName;
        } catch (Exception e) {
            return "";
        }
    }

    private boolean isEnabled() {
        for (InputMethodInfo i : imm().getEnabledInputMethodList()) {
            if (i.getPackageName().equals(getPackageName())) return true;
        }
        return false;
    }

    /** 上のカード。使えるようになるまでは手順を、使っていれば「使用中」を出す。 */
    private void refreshStatus() {
        boolean enabled = isEnabled();
        String def = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        boolean current = def != null && def.startsWith(getPackageName() + "/");

        statusBox.removeAllViews();
        LinearLayout c = card();
        c.setBackground(round(current ? cCard : cAccentBox, 24));
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(18), dp(18), dp(18), dp(18));
        TextView badge = new TextView(this);
        badge.setText(current ? "✓" : !enabled ? "1" : "2");
        badge.setTextSize(18);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setGravity(Gravity.CENTER);
        badge.setTextColor(cOnAccent);
        badge.setBackground(oval(cAccent));
        r.addView(badge, new LinearLayout.LayoutParams(dp(40), dp(40)));
        int fg = current ? cText : cOnAccentBox;
        LinearLayout col = texts(current ? "使用中" : !enabled ? "キーボードを有効にしてください" : "このキーボードを選んでください",
                current ? "このキーボードで入力しています"
                        : !enabled ? "「RETRO II 日本語入力」をオンにします（1 / 2）"
                        : "入力方法の一覧から選びます（2 / 2）",
                fg, current ? cSub : cOnAccentBox);
        col.setPadding(dp(14), 0, 0, 0);
        r.addView(col);
        c.addView(r);
        if (!current) {
            View btn = pill(!enabled ? "設定を開く" : "キーボードを選ぶ", v -> {
                if (!isEnabled()) startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
                else imm().showInputMethodPicker();
            });
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44));
            bl.gravity = Gravity.END;
            bl.rightMargin = dp(16);
            bl.bottomMargin = dp(16);
            c.addView(btn, bl);
        }
        statusBox.addView(c);
    }

    private void wordMessage(String s, boolean error) {
        wordMsg.setText(s);
        wordMsg.setTextColor(error ? cError : cAccent);
        wordMsg.setVisibility(View.VISIBLE);
    }

    /** 登録した単語の一覧（新しい順）。✕ で削除。 */
    private void refreshWords() {
        wordList.removeAllViews();
        List<String[]> all = udict.all();
        wordCount.setText(String.valueOf(all.size()));
        wordCount.setVisibility(all.isEmpty() ? View.GONE : View.VISIBLE);
        if (all.isEmpty()) {
            TextView e = summary("まだ登録した単語はありません");
            e.setPadding(dp(20), dp(4), dp(20), dp(18));
            wordList.addView(e);
            return;
        }
        for (int i = all.size() - 1; i >= 0; i--) {
            String[] w = all.get(i);
            wordList.addView(line());
            LinearLayout r = rowBase(null);
            r.setPadding(dp(20), dp(8), dp(8), dp(8));
            r.setMinimumHeight(dp(56));
            r.addView(texts(w[1], w[0], cText, cSub));
            TextView del = new TextView(this);
            del.setText("✕");
            del.setTextSize(16);
            del.setTextColor(cSub);
            del.setGravity(Gravity.CENTER);
            del.setBackground(ripple(null, oval(Color.WHITE)));
            del.setContentDescription("「" + w[1] + "」を削除");
            del.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setMessage("「" + w[1] + "」（" + w[0] + "）を削除します。")
                    .setPositiveButton("削除", (d, x) -> {
                        udict.remove(w[0], w[1]);
                        refreshWords();
                    })
                    .setNegativeButton("やめる", null)
                    .show());
            r.addView(del, new LinearLayout.LayoutParams(dp(44), dp(44)));
            wordList.addView(r);
        }
    }

    private void open(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Toast.makeText(this, url, Toast.LENGTH_LONG).show();
        }
    }

    private void showDictLicense() {
        String s;
        try (java.io.InputStream in = getAssets().open("README.txt")) {
            s = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            s = e.toString();
        }
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(12);
        t.setTextIsSelectable(true);
        t.setPadding(dp(20), dp(16), dp(20), dp(16));
        ScrollView sv = new ScrollView(this);
        sv.addView(t);
        new AlertDialog.Builder(this).setTitle("辞書のライセンス").setView(sv).setPositiveButton("閉じる", null).show();
    }
}
