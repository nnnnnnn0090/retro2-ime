package io.github.nnnnnnn0090.retro2.ime;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.graphics.Insets;
import android.os.Bundle;
import android.provider.Settings;
import android.text.method.LinkMovementMethod;
import android.text.util.Linkify;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;

/** 設定画面。キーボードを有効にする手順と、いくつかの設定。 */
public final class SettingsActivity extends Activity {
    static final String PREFS = "settings";
    static final String KEY_QWERTY = "qwerty";
    static final String KEY_TOGGLE_TIMEOUT = "toggle_timeout";
    static final String KEY_LEARN = "learn";
    static final String KEY_HISTORY_GEN = "history_gen";

    private static final String REPO_URL = "https://github.com/nnnnnnn0090/retro2-ime";

    private SharedPreferences prefs;
    private int pad;
    private TextView status;
    private Button enable, pick;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        pad = (int) (16 * getResources().getDisplayMetrics().density);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, pad);

        // ---- 使えるようにする
        status = text("");
        box.addView(status);
        enable = button("キーボードを有効にする", v -> startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        box.addView(enable);
        pick = button("使うキーボードを選ぶ", v -> imm().showInputMethodPicker());
        box.addView(pick);

        // ---- 試し打ち
        box.addView(header("試し打ち"));
        EditText test = new EditText(this);
        test.setHint("ここで試し打ちできます");
        test.setMinLines(2);
        box.addView(test);

        // ---- 画面のキーボード
        box.addView(header("画面のキーボード"));
        Switch qwerty = new Switch(this);
        qwerty.setText("QWERTY（ローマ字入力）を使う");
        qwerty.setChecked(prefs.getBoolean(KEY_QWERTY, false));
        qwerty.setOnCheckedChangeListener((v, on) -> prefs.edit().putBoolean(KEY_QWERTY, on).apply());
        box.addView(qwerty);
        box.addView(note("オフのときはテンキー（フリックとトグル）。キーボードの「あ→A」キーの長押しや、帯の「配列」でも切り替えられます。"));

        // ---- トグル
        box.addView(header("トグル入力の自動確定"));
        box.addView(note("同じキーを続けて押したとき、この時間が過ぎたら次の文字に進みます。"));
        RadioGroup rg = new RadioGroup(this);
        int[] values = {0, 700, 1000, 1500};
        String[] labels = {"しない（→キーで進む）", "0.7 秒", "1 秒", "1.5 秒"};
        int cur = prefs.getInt(KEY_TOGGLE_TIMEOUT, 1000);
        for (int i = 0; i < values.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(2000 + i);
            rb.setText(labels[i]);
            int val = values[i];
            rb.setOnCheckedChangeListener((v, on) -> {
                if (on) prefs.edit().putInt(KEY_TOGGLE_TIMEOUT, val).apply();
            });
            rg.addView(rb);
            if (val == cur) rb.setChecked(true);
        }
        box.addView(rg);

        // ---- 学習
        box.addView(header("学習"));
        Switch learn = new Switch(this);
        learn.setText("確定した変換を覚えて、次から先に出す");
        learn.setChecked(prefs.getBoolean(KEY_LEARN, true));
        learn.setOnCheckedChangeListener((v, on) -> prefs.edit().putBoolean(KEY_LEARN, on).apply());
        box.addView(learn);
        box.addView(note("覚えた内容は、この端末の中だけに保存します。パスワードの欄では覚えません。"));
        box.addView(button("覚えた内容を消す", v -> new AlertDialog.Builder(this)
                .setMessage("覚えた変換をすべて消します。元に戻せません。")
                .setPositiveButton("消す", (d, w) -> {
                    //noinspection ResultOfMethodCallIgnored
                    new File(getFilesDir(), "history.tsv").delete();
                    prefs.edit().putInt(KEY_HISTORY_GEN, prefs.getInt(KEY_HISTORY_GEN, 0) + 1).apply();
                })
                .setNegativeButton("やめる", null)
                .show()));

        // ---- 本体キー
        box.addView(header("本体キーの使い方"));
        box.addView(note("0〜9: トグル入力（2 を 2 回で「き」）\n"
                + "＊: 濁点・半濁点・小文字（英字は大文字・小文字）\n"
                + "＃: 句読点\n"
                + "通話キー: トグルを 1 つ戻す\n"
                + "III（あ/A/1）: 入力モードの切り替え。長押しで入力方法の選択\n"
                + "IV（@記号）: 記号・顔文字・絵文字の一覧\n"
                + "↓: 候補を選び始める　←→: 候補を移動　OK: 確定\n"
                + "クリア: 1 文字消す\n\n"
                + "本体キーで打ち始めると、画面のキーボードは引っ込んで下の帯（入力モードと候補）だけになります。"
                + "入力欄をタップすると画面のキーボードに戻ります。\n\n"
                + "III・IV キーを使うには、RETRO II 対応パック（https://github.com/nnnnnnn0090/retro2-support）の v0.3 以降が必要です。"));

        // ---- このアプリについて
        box.addView(header("このアプリについて"));
        TextView about = note("RETRO II キーボード " + versionName() + "\n" + REPO_URL + "\n\n"
                + "入力した文字をどこかに送ることはありません（このアプリはインターネットを使いません）。\n\n"
                + "かな漢字変換の辞書には、Mozc のオープンソース辞書（Google、IPAdic を含む）を使っています。"
                + "新しい言葉・作品名・人名・地名は、Mozc UT 辞書（utuhiro78、日本語版ウィキペディアの記事名・SudachiDict・人名・郵便番号データから作成）から入れています。"
                + "辞書のデータは CC BY-SA 4.0 です。ライセンスの全文は下のボタンと、上の GitHub のページにあります。");
        Linkify.addLinks(about, Linkify.WEB_URLS);
        about.setMovementMethod(LinkMovementMethod.getInstance());
        box.addView(about);
        box.addView(button("辞書のライセンスを見る", v -> showDictLicense()));

        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        sv.setOnApplyWindowInsetsListener((v, ins) -> {
            Insets i = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return ins;
        });
        setContentView(sv);
    }

    // ---------------------------------------------------------------- 部品

    private TextView header(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(17);
        t.setPadding(0, pad * 3 / 2, 0, pad / 3);
        return t;
    }

    private TextView text(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(15);
        t.setPadding(0, pad / 3, 0, pad / 3);
        return t;
    }

    private TextView note(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        return t;
    }

    private Button button(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setOnClickListener(l);
        return b;
    }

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

    // ---------------------------------------------------------------- 状態

    @Override
    protected void onResume() {
        super.onResume();
        boolean enabled = false;
        for (InputMethodInfo i : imm().getEnabledInputMethodList()) {
            if (i.getPackageName().equals(getPackageName())) enabled = true;
        }
        String def = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        boolean current = def != null && def.startsWith(getPackageName() + "/");
        status.setText(!enabled ? "① まだ有効になっていません。「キーボードを有効にする」から、RETRO II 日本語入力をオンにしてください。"
                : !current ? "② 有効です。「使うキーボードを選ぶ」で、このキーボードを選んでください。"
                : "このキーボードを使っています。");
        enable.setVisibility(enabled ? View.GONE : View.VISIBLE);
        pick.setVisibility(enabled && !current ? View.VISIBLE : View.GONE);
    }

    private void showDictLicense() {
        String s;
        try (java.io.InputStream in = getAssets().open("README.txt")) {
            s = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            s = e.toString();
        }
        TextView t = note(s);
        t.setTextIsSelectable(true);
        t.setPadding(pad, pad, pad, pad);
        ScrollView sv = new ScrollView(this);
        sv.addView(t);
        new AlertDialog.Builder(this).setView(sv).setPositiveButton("閉じる", null).show();
    }
}
