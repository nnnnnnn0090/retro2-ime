package io.github.nnnnnnn0090.retro2.ime;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.graphics.Insets;
import android.net.ConnectivityManager;
import android.net.Uri;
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
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;
import java.util.Locale;

/** 設定画面。キーボードを有効にする手順、辞書のダウンロード、いくつかの設定。 */
public final class SettingsActivity extends Activity implements DictDownloader.Listener {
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
    private TextView dictState, dictProgressText;
    private RadioGroup dictChoice;
    private Button dictDownload, dictCancel, dictRemove;
    private ProgressBar dictProgress;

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

        // ---- 辞書
        box.addView(header("辞書"));
        dictState = text("");
        box.addView(dictState);
        dictChoice = new RadioGroup(this);
        DictPackages.Pkg installed = DictStore.installedPackage(this);
        for (int i = 0; i < DictPackages.ALL.length; i++) {
            DictPackages.Pkg p = DictPackages.ALL[i];
            RadioButton rb = new RadioButton(this);
            rb.setId(1000 + i);
            rb.setText(p.label + "\n" + p.description + "\nダウンロード " + mb(p.zipSize) + "・端末で " + mb(p.installedSize));
            rb.setPadding(0, pad / 3, 0, pad / 3);
            dictChoice.addView(rb);
        }
        int sel = 0;
        if (installed != null) {
            for (int i = 0; i < DictPackages.ALL.length; i++) {
                if (DictPackages.ALL[i].label.equals(installed.label)) sel = i;
            }
        }
        dictChoice.check(1000 + sel);
        box.addView(dictChoice);
        dictDownload = button("ダウンロードして入れる", v -> confirmDownload());
        box.addView(dictDownload);
        dictProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        dictProgress.setMax(1000);
        box.addView(dictProgress);
        dictProgressText = text("");
        box.addView(dictProgressText);
        dictCancel = button("キャンセル", v -> DictDownloader.cancel());
        box.addView(dictCancel);
        dictRemove = button("辞書を消す", v -> new AlertDialog.Builder(this)
                .setMessage("辞書を消します。消すと、漢字に変換できなくなります（ひらがな・カタカナだけ）。")
                .setPositiveButton("消す", (d, w) -> {
                    DictStore.remove(this);
                    Ime.dictChanged(this);
                    refreshDict();
                })
                .setNegativeButton("やめる", null)
                .show());
        box.addView(dictRemove);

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
                + "入力した文字をどこかに送ることはありません。インターネットにつなぐのは、辞書をダウンロードするときだけです。\n\n"
                + "かな漢字変換の辞書には、Mozc のオープンソース辞書（Google、IPAdic を含む）を使っています。"
                + "標準の辞書には、Mozc UT 辞書（utuhiro78、日本語版ウィキペディアの記事名・SudachiDict・人名・郵便番号データから作成）も入っています。"
                + "ライセンスの全文は、辞書と一緒に入れた README.txt と、上の GitHub のページにあります。"
                + "標準の辞書のデータは CC BY-SA 4.0 です。");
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

    private static String mb(long bytes) {
        return String.format(Locale.JAPAN, "約 %d MB", Math.round(bytes / 1048576.0));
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
        DictDownloader.setListener(this);
        refreshDict();
    }

    @Override
    protected void onPause() {
        super.onPause();
        DictDownloader.setListener(null);
    }

    private void refreshDict() {
        boolean running = DictDownloader.running();
        DictPackages.Pkg p = DictStore.installedPackage(this);
        if (running) {
            dictState.setText("辞書をダウンロードしています。この画面を閉じても続きます。");
        } else if (p != null) {
            dictState.setText("入っている辞書: " + p.label + "（" + mb(DictStore.sizeOnDisk(this)) + "）");
        } else if (DictStore.installed(this)) {
            dictState.setText("入っている辞書: 古い版（" + mb(DictStore.sizeOnDisk(this)) + "）\n新しい版をダウンロードしてください。");
        } else {
            dictState.setText("③ 辞書がまだ入っていません。漢字に変換するには、辞書をダウンロードしてください。"
                    + "入れるまでは、ひらがな・カタカナだけで入力できます。");
        }
        dictChoice.setEnabled(!running);
        for (int i = 0; i < dictChoice.getChildCount(); i++) dictChoice.getChildAt(i).setEnabled(!running);
        dictDownload.setVisibility(running ? View.GONE : View.VISIBLE);
        dictDownload.setText(DictStore.installed(this) ? "選んだ辞書をダウンロードして入れ替える" : "ダウンロードして入れる");
        dictProgress.setVisibility(running ? View.VISIBLE : View.GONE);
        dictProgressText.setVisibility(running ? View.VISIBLE : View.GONE);
        dictCancel.setVisibility(running ? View.VISIBLE : View.GONE);
        dictRemove.setVisibility(!running && DictStore.installed(this) ? View.VISIBLE : View.GONE);
    }

    private DictPackages.Pkg chosen() {
        int i = dictChoice.getCheckedRadioButtonId() - 1000;
        return i >= 0 && i < DictPackages.ALL.length ? DictPackages.ALL[i] : DictPackages.ALL[0];
    }

    private void confirmDownload() {
        DictPackages.Pkg p = chosen();
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        if (cm == null || cm.getActiveNetwork() == null) {
            showNoNetwork();
            return;
        }
        if (cm.isActiveNetworkMetered()) {
            new AlertDialog.Builder(this)
                    .setMessage("モバイルデータ通信で " + mb(p.zipSize) + " ダウンロードします。Wi-Fi につないでからのほうが安心です。続けますか？")
                    .setPositiveButton("ダウンロード", (d, w) -> startDownload(p))
                    .setNegativeButton("やめる", null)
                    .show();
            return;
        }
        startDownload(p);
    }

    private void startDownload(DictPackages.Pkg p) {
        DictDownloader.start(this, p);
        onProgress(0, p.zipSize);
        refreshDict();
    }

    @Override
    public void onProgress(long done, long total) {
        if (!DictDownloader.running()) return;
        refreshDict();
        boolean extracting = total > 0 && done >= total;
        dictProgress.setIndeterminate(total <= 0 || extracting);
        if (total > 0) dictProgress.setProgress((int) (done * 1000 / total));
        dictProgressText.setText(extracting ? "展開しています…"
                : String.format(Locale.JAPAN, "%.1f / %.1f MB", done / 1048576.0, Math.max(total, 0) / 1048576.0));
    }

    /**
     * インターネットにつながらないとき。Wi-Fi などにつながっていても、ROM によっては
     * 新しく入れたアプリのネットワークが止められている（crDroid など）ので、アプリ情報を開けるようにする。
     */
    private void showNoNetwork() {
        new AlertDialog.Builder(this)
                .setMessage("インターネットにつながりません。\n\n"
                        + "Wi-Fi などにつながっているのにこう出るときは、このアプリのネットワークの利用が止められています。"
                        + "「アプリ情報」で、ネットワーク（Wi-Fi・モバイルデータ）の利用を許可してください。")
                .setPositiveButton("アプリ情報を開く", (d, w) -> startActivity(
                        new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))))
                .setNegativeButton("閉じる", null)
                .show();
    }

    @Override
    public void onFinished(String error) {
        refreshDict();
        if (error != null && error.contains("Unable to resolve host")) {
            showNoNetwork();
            return;
        }
        new AlertDialog.Builder(this)
                .setMessage(error == null ? "辞書を入れました。漢字に変換できます。" : "辞書を入れられませんでした。\n" + error)
                .setPositiveButton("OK", null)
                .show();
    }

    private void showDictLicense() {
        File f = new File(DictStore.dir(this), "README.txt");
        if (!f.isFile()) {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(REPO_URL + "#ライセンス")));
            return;
        }
        String s;
        try {
            s = new String(java.nio.file.Files.readAllBytes(f.toPath()), java.nio.charset.StandardCharsets.UTF_8);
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
