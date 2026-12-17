package io.github.nnnnnnn0090.retro2.ime;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.StyleSpan;
import android.text.style.UnderlineSpan;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/**
 * RETRO II 用の日本語入力。
 * 入力欄をタップすると画面のキーボード（テンキーか QWERTY）を出す。
 * 本体のキーで打つと画面のキーボードを引っ込め、下の帯（入力モードと候補）だけにする。
 */
public final class Ime extends InputMethodService
        implements KeyboardView.Listener, CandidateBar.Listener, SymbolView.Listener {
    static final String TAG = "Retro2Ime";
    static final int MODE_HIRA = 0, MODE_ALPHA = 1, MODE_NUM = 2;

    // 辞書は大きいので、プロセスで 1 つだけ読み込む
    private static volatile Converter sConv;
    private static boolean sLoading;

    private SharedPreferences prefs;
    private History hist, nextHist;
    private UserDict udict;
    private int histGen = -1;
    private Theme theme;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private CandidateBar bar;
    private KeyboardView kbd;
    private SymbolView sym;

    // 入力の状態
    private int mode = MODE_HIRA;
    private boolean hardMode, symbolOpen, shift, caps, showFromHardKey;
    private final StringBuilder comp = new StringBuilder();
    private String roma = "";
    private int toggleKey = -1, toggleIdx;
    private boolean toggleActive;
    private List<Converter.Cand> cands = new ArrayList<>();
    private int sel = -1;
    private boolean candFocus;
    /** 帯に出しているのが、確定したあとの「次の言葉」の候補か。 */
    private boolean nextShown;
    /** 直前に確定した表記（次の言葉の学習に使う）。カーソルを動かしたり消したりしたら null。 */
    private String lastText;
    private final HashSet<Integer> eatenKeys = new HashSet<>();
    private long lastEdit;

    // 入力欄の性質
    private boolean noLearn, noPredict, multiLine;
    private int action;

    private final Runnable toggleTimeout = () -> batch(() -> {
        confirmToggle();
        updateComposing();
        return true;
    });

    // ---------------------------------------------------------------- 起動と画面

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences(SettingsActivity.PREFS, MODE_PRIVATE);
        udict = UserDict.get(this);
        loadHistory();
        loadDict(this);
    }

    private void loadHistory() {
        histGen = prefs.getInt(SettingsActivity.KEY_HISTORY_GEN, 0);
        hist = new History(new File(getFilesDir(), "history.tsv"));
        nextHist = new History(new File(getFilesDir(), "next.tsv"));
    }

    /** 辞書を（まだなら）読み込む。読み込むまでは、ひらがな・カタカナだけを候補に出す。 */
    private static synchronized void loadDict(Context c) {
        if (sConv != null || sLoading) return;
        sLoading = true;
        Context app = c.getApplicationContext();
        new Thread(() -> {
            try {
                Converter cv = new Converter(Dict.load(app.getAssets()));
                cv.candidates("てすと", null, null, true, 5); // 初回の読み込みを済ませておく
                sConv = cv;
            } catch (Throwable e) {
                Log.e(TAG, "辞書を読み込めません", e);
            } finally {
                synchronized (Ime.class) {
                    sLoading = false;
                }
            }
        }, "dict-load").start();
    }

    @Override
    public View onCreateInputView() {
        theme = Theme.of(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(theme.bg);
        bar = new CandidateBar(this, theme);
        bar.setListener(this);
        kbd = new KeyboardView(this, theme);
        kbd.setListener(this);
        sym = new SymbolView(this, theme);
        sym.setListener(this);
        FrameLayout panel = new FrameLayout(this);
        panel.addView(kbd);
        panel.addView(sym);
        root.addView(bar);
        root.addView(panel);
        // フリックの案内は、キーボードの外（上の候補の帯の上）にもはみ出して描く
        root.setClipChildren(false);
        root.setClipToPadding(false);
        panel.setClipChildren(false);
        panel.setClipToPadding(false);
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            // 下にはシステムのボタン（戻る・キーボード切り替え）が重なるので、その高さだけ空ける
            android.graphics.Insets nb = android.graphics.Insets.max(
                    ins.getInsets(WindowInsets.Type.navigationBars()),
                    ins.getInsets(WindowInsets.Type.tappableElement()));
            v.setPadding(nb.left, 0, nb.right, nb.bottom);
            kbd.setOverflow(44 * getResources().getDisplayMetrics().density, nb.bottom);
            return ins;
        });
        applyVisibility();
        refreshViews();
        return root;
    }

    @Override
    public boolean onEvaluateFullscreenMode() {
        return false;
    }

    @Override
    public boolean onEvaluateInputViewShown() {
        return true;
    }

    @Override
    public boolean onShowInputRequested(int flags, boolean configChange) {
        // 入力欄のタップなどで表示を求められたら画面のキーボードに戻す。本体キーで出したときはそのまま。
        if (!showFromHardKey && !configChange) setHardMode(false);
        showFromHardKey = false;
        super.onShowInputRequested(flags, configChange);
        return true;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onViewClicked(boolean focusChanged) {
        super.onViewClicked(focusChanged);
        // 本体キーで打っていても、入力欄をタップしたら画面のキーボードに戻す
        setHardMode(false);
    }

    @Override
    public void onStartInput(EditorInfo ei, boolean restarting) {
        super.onStartInput(ei, restarting);
        resetState();
        if (prefs.getInt(SettingsActivity.KEY_HISTORY_GEN, 0) != histGen) loadHistory();
        loadDict(this);
        int type = ei.inputType;
        int cls = type & InputType.TYPE_MASK_CLASS, var = type & InputType.TYPE_MASK_VARIATION;
        boolean pwd = cls == InputType.TYPE_CLASS_TEXT && (var == InputType.TYPE_TEXT_VARIATION_PASSWORD
                || var == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                || var == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)
                || cls == InputType.TYPE_CLASS_NUMBER && var == InputType.TYPE_NUMBER_VARIATION_PASSWORD;
        boolean alpha = pwd || cls == InputType.TYPE_CLASS_TEXT && (var == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                || var == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS || var == InputType.TYPE_TEXT_VARIATION_URI);
        noLearn = pwd || (ei.imeOptions & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
                || !prefs.getBoolean(SettingsActivity.KEY_LEARN, true);
        noPredict = pwd;
        multiLine = (type & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0;
        action = (ei.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
                ? EditorInfo.IME_ACTION_NONE : ei.imeOptions & EditorInfo.IME_MASK_ACTION;
        if (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE || cls == InputType.TYPE_CLASS_DATETIME) {
            mode = MODE_NUM;
        } else if (alpha) {
            mode = MODE_ALPHA;
        } else if (!restarting) {
            mode = MODE_HIRA;
        }
        shift = caps = false;
    }

    @Override
    public void onStartInputView(EditorInfo ei, boolean restarting) {
        super.onStartInputView(ei, restarting);
        Theme t = Theme.of(this);
        if (theme == null || t.bg != theme.bg) {
            theme = t;
            if (bar != null) {
                bar.setTheme(t);
                kbd.setTheme(t);
                sym.setTheme(t);
            }
        }
        applyVisibility();
        refreshViews();
    }

    @Override
    public void onFinishInputView(boolean finishingInput) {
        // 戻るキーなどでキーボードを閉じたときは、入力中の文字をそのまま確定する
        if (!finishingInput) batch(() -> {
            flushAll();
            return true;
        });
        super.onFinishInputView(finishingInput);
        closeSymbols();
        setHardMode(false);
    }

    @Override
    public void onFinishInput() {
        super.onFinishInput();
        resetState();
        saveHistory();
    }

    @Override
    public void onDestroy() {
        saveHistory();
        super.onDestroy();
    }

    /** 学習を保存する。設定画面で消されていたら、保存せずに読み込み直す。 */
    private void saveHistory() {
        if (prefs.getInt(SettingsActivity.KEY_HISTORY_GEN, 0) != histGen) loadHistory();
        else if (hist != null) {
            hist.save();
            nextHist.save();
        }
    }

    @Override
    public void onUpdateSelection(int oss, int ose, int nss, int nse, int cs, int ce) {
        super.onUpdateSelection(oss, ose, nss, nse, cs, ce);
        if (!composing()) {
            // 自分で書き換えたのではない動き（カーソルを動かした・アプリが書き換えた）なら、次の言葉の候補をやめる
            if (android.os.SystemClock.uptimeMillis() - lastEdit > 500) {
                clearNext();
                lastText = null;
            }
            return;
        }
        // 入力欄の別の場所をタップされたなどで、入力中の文字の外にカーソルが出たら、そのまま確定扱いにする。
        // 入力中の文字が無いという通知は、自分が書き換えた直後なら古い通知なので無視する
        boolean moved = cs >= 0 && ce >= 0 && (nss < cs || nse > ce);
        boolean lost = (cs < 0 || ce < 0) && android.os.SystemClock.uptimeMillis() - lastEdit > 500;
        if (moved || lost) {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) ic.finishComposingText();
            resetState();
            refreshViews();
        }
    }

    private void resetState() {
        handler.removeCallbacks(toggleTimeout);
        comp.setLength(0);
        roma = "";
        toggleActive = false;
        toggleKey = -1;
        cands = new ArrayList<>();
        sel = -1;
        candFocus = false;
        nextShown = false;
        lastText = null;
        if (bar != null) bar.setCandidates(cands);
        updateBackCallback();
    }

    private void setHardMode(boolean hm) {
        if (hardMode == hm) return;
        hardMode = hm;
        applyVisibility();
    }

    private void applyVisibility() {
        if (kbd == null) return;
        if (symbolOpen) {
            int h = kbd.getHeight() > 0 ? kbd.getHeight() : (int) (222 * getResources().getDisplayMetrics().density);
            sym.setPanelHeight(h);
        }
        kbd.setVisibility(hardMode || symbolOpen ? View.GONE : View.VISIBLE);
        sym.setVisibility(symbolOpen ? View.VISIBLE : View.GONE);
    }

    // 戻るキーは onKeyDown に届かず、システムがキーボードを閉じてしまう。
    // 候補を選んでいる・次の言葉を出しているあいだだけ、先にそれをやめるよう受け取る
    private final android.window.OnBackInvokedCallback backCallback = () -> {
        if (candFocus) backspace();
        else clearNext();
        updateBackCallback();
    };
    private boolean backRegistered;

    private void updateBackCallback() {
        boolean want = candFocus || nextShown;
        if (want == backRegistered || getWindow() == null) return;
        android.window.OnBackInvokedDispatcher d = getWindow().getOnBackInvokedDispatcher();
        if (want) d.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY, backCallback);
        else d.unregisterOnBackInvokedCallback(backCallback);
        backRegistered = want;
    }

    private void refreshViews() {
        updateBackCallback();
        if (kbd == null) return;
        kbd.configure(SettingsActivity.qwerty(prefs, mode == MODE_ALPHA), mode, shift, composing(), enterLabel());
        bar.setMode(mode);
    }

    private String enterLabel() {
        if (composing() || nextShown && candFocus) return "確定";
        switch (action) {
            case EditorInfo.IME_ACTION_SEARCH: return "検索";
            case EditorInfo.IME_ACTION_SEND: return "送信";
            case EditorInfo.IME_ACTION_GO: return "移動";
            case EditorInfo.IME_ACTION_NEXT: return "次へ";
            case EditorInfo.IME_ACTION_PREVIOUS: return "前へ";
            case EditorInfo.IME_ACTION_DONE: return "完了";
            default: return "改行";
        }
    }

    // ---------------------------------------------------------------- 入力中の文字

    private boolean composing() {
        return comp.length() > 0 || !roma.isEmpty();
    }

    private InputConnection ic() {
        return getCurrentInputConnection();
    }

    /** 候補を通さずに確定する（英字・数字・記号・空白など）。次の言葉の候補はやめる。 */
    private void commit(CharSequence s) {
        InputConnection ic = ic();
        if (ic != null && s.length() > 0) {
            clearNext();
            lastText = null;
            ic.commitText(s, 1);
            lastEdit = android.os.SystemClock.uptimeMillis();
        }
    }

    /**
     * 入力欄への書き換えをまとめて 1 回にする。途中の状態（確定した直後で、次の文字がまだ無いなど）が
     * アプリから通知されて、入力中の文字を取り違えないようにするため。
     */
    private boolean batch(java.util.function.BooleanSupplier r) {
        InputConnection ic = ic();
        if (ic != null) ic.beginBatchEdit();
        try {
            return r.getAsBoolean();
        } finally {
            if (ic != null) ic.endBatchEdit();
            lastEdit = android.os.SystemClock.uptimeMillis();
        }
    }

    /** 入力中の文字が変わったら呼ぶ。候補・入力欄の表示・キーの表示を更新する。 */
    private void changed() {
        refreshCandidates();
        updateComposing();
        refreshViews();
    }

    private void refreshCandidates() {
        Converter cv = sConv;
        String r = comp.toString();
        if (mode == MODE_HIRA && !r.isEmpty()) {
            if (cv != null) {
                long t = System.nanoTime();
                cands = cv.candidates(r, noLearn ? null : hist, udict, !noPredict, 80);
                long ms = (System.nanoTime() - t) / 1000000;
                if (ms > 60) Log.d(TAG, "候補 " + r + " " + ms + "ms");
            } else {
                cands = new ArrayList<>();
                cands.add(new Converter.Cand(r, r, r.length()));
                cands.add(new Converter.Cand(Kana.toKatakana(r), r, r.length()));
            }
        } else {
            cands = new ArrayList<>();
        }
        sel = -1;
        candFocus = false;
        nextShown = false;
        if (bar != null) bar.setCandidates(cands);
    }

    // ---------------------------------------------------------------- 次の言葉

    /** 文字の並びのあとに置く記号（次の言葉の候補の最後に出す）。 */
    private static final String[] NEXT_PUNCT = {"。", "、", "！", "？"};

    /** 読み reading・表記 text を確定したあと。学習して、次の言葉の候補を帯に出す。 */
    private void afterCommit(String reading, String text) {
        if (!noLearn && lastText != null) nextHist.addNext(lastText, reading, text);
        lastText = text;
        if (composing() || mode != MODE_HIRA || noPredict) return;
        Converter cv = sConv;
        ArrayList<Converter.Cand> list = new ArrayList<>();
        HashSet<String> seen = new HashSet<>();
        if (!noLearn) {
            for (String[] rt : nextHist.next(text, 5)) {
                if (seen.add(rt[1])) list.add(new Converter.Cand(rt[1], rt[0], 0, false));
            }
        }
        // 記号で終わったあと（「。」など）は、助詞などは出さない
        char last = text.charAt(text.length() - 1);
        if (cv != null && Character.isLetterOrDigit(last)) {
            for (Converter.Cand c : cv.nextWords(cv.rightId(reading, text, udict), 6)) {
                if (seen.add(c.text)) list.add(c);
            }
        }
        if (list.isEmpty() && !Character.isLetterOrDigit(last)) return;
        for (String p : NEXT_PUNCT) {
            if (!p.equals(text) && seen.add(p)) list.add(new Converter.Cand(p, p, 0, false));
        }
        cands = list;
        sel = -1;
        candFocus = false;
        nextShown = true;
        if (bar != null) bar.setCandidates(cands);
        updateBackCallback();
    }

    /** 次の言葉の候補をやめる。 */
    private void clearNext() {
        if (!nextShown) return;
        boolean hadFocus = candFocus;
        nextShown = false;
        cands = new ArrayList<>();
        sel = -1;
        candFocus = false;
        if (bar != null) bar.setCandidates(cands);
        InputConnection ic = ic();
        if (hadFocus && ic != null) ic.setComposingText("", 1);
        refreshViews();
    }

    private void commitNext(int i) {
        if (i < 0 || i >= cands.size()) return;
        Converter.Cand c = cands.get(i);
        InputConnection ic = ic();
        if (ic == null) return;
        batch(() -> {
            ic.commitText(c.text, 1);
            nextShown = false;
            candFocus = false;
            afterCommit(c.reading, c.text);
            if (!nextShown) {
                cands = new ArrayList<>();
                if (bar != null) bar.setCandidates(cands);
            }
            refreshViews();
            return true;
        });
    }

    private void updateComposing() {
        InputConnection ic = ic();
        if (ic == null) return;
        SpannableStringBuilder sb = new SpannableStringBuilder();
        if (candFocus && sel >= 0 && sel < cands.size()) {
            Converter.Cand c = cands.get(sel);
            sb.append(c.text);
            sb.setSpan(new BackgroundColorSpan(0x553f6fd8), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new StyleSpan(Typeface.BOLD), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (c.consumed < comp.length()) sb.append(comp.substring(c.consumed));
        } else {
            sb.append(comp).append(roma);
            if (toggleActive && comp.length() > 0) {
                int i = comp.length() - 1;
                sb.setSpan(new BackgroundColorSpan(0x553f6fd8), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        sb.setSpan(new UnderlineSpan(), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        ic.setComposingText(sb, 1);
        lastEdit = android.os.SystemClock.uptimeMillis();
    }

    private void scheduleToggleTimeout() {
        handler.removeCallbacks(toggleTimeout);
        int ms = prefs.getInt(SettingsActivity.KEY_TOGGLE_TIMEOUT, 1000);
        if (ms > 0) handler.postDelayed(toggleTimeout, ms);
    }

    /** トグル中の文字を決める。英字モードでは、その場で入力欄に確定する。 */
    private void confirmToggle() {
        handler.removeCallbacks(toggleTimeout);
        toggleActive = false;
        toggleKey = -1;
        if (mode != MODE_HIRA && comp.length() > 0) {
            commit(comp.toString());
            comp.setLength(0);
        }
    }

    /** テンキーのキー（0〜9、10=*、11=#）を押したとき。本体キーと画面のテンキーで共通。 */
    private void inputKey(int idx) {
        if (mode == MODE_NUM) {
            flushAll();
            commit(idx == 10 ? "*" : idx == 11 ? "#" : String.valueOf(idx));
            return;
        }
        if (idx == 10) {
            modifyLast();
            return;
        }
        String t = (mode == MODE_HIRA ? Kana.TOGGLE_HIRA : Kana.TOGGLE_ALPHA)[idx];
        candFocus = false;
        if (toggleActive && toggleKey == idx && comp.length() > 0) {
            toggleIdx = (toggleIdx + 1) % t.length();
            comp.setCharAt(comp.length() - 1, t.charAt(toggleIdx));
        } else {
            confirmToggle();
            flushRoma();
            comp.append(t.charAt(0));
            toggleKey = idx;
            toggleIdx = 0;
            toggleActive = true;
        }
        scheduleToggleTimeout();
        changed();
    }

    /** トグルを逆に戻す（き → か）。 */
    private boolean reverseToggle() {
        if (!toggleActive || comp.length() == 0 || toggleKey < 0) return false;
        String t = (mode == MODE_HIRA ? Kana.TOGGLE_HIRA : Kana.TOGGLE_ALPHA)[toggleKey];
        toggleIdx = (toggleIdx - 1 + t.length()) % t.length();
        comp.setCharAt(comp.length() - 1, t.charAt(toggleIdx));
        scheduleToggleTimeout();
        changed();
        return true;
    }

    /** * キー: 直前の文字の濁点・半濁点・小文字（英字は大文字と小文字）を切り替える。 */
    private void modifyLast() {
        handler.removeCallbacks(toggleTimeout);
        if (comp.length() > 0) {
            int i = comp.length() - 1;
            char m = Kana.modify(comp.charAt(i));
            if (m != 0) comp.setCharAt(i, m);
            toggleActive = false;
            toggleKey = -1;
            if (mode != MODE_HIRA) confirmToggle();
            changed();
            return;
        }
        InputConnection ic = ic();
        if (ic == null) return;
        CharSequence before = ic.getTextBeforeCursor(1, 0);
        if (before == null || before.length() != 1) return;
        char m = Kana.modify(before.charAt(0));
        if (m == 0) return;
        ic.beginBatchEdit();
        ic.deleteSurroundingText(1, 0);
        ic.commitText(String.valueOf(m), 1);
        ic.endBatchEdit();
    }

    private void flickInput(int idx, int dir) {
        String s = (mode == MODE_HIRA ? Kana.FLICK_HIRA : Kana.FLICK_ALPHA)[idx];
        if (s == null || dir >= s.length()) return;
        char ch = s.charAt(dir);
        if (ch == ' ' && dir != 0) return;
        confirmToggle();
        flushRoma();
        if (mode == MODE_HIRA) {
            comp.append(ch);
            changed();
        } else {
            commit(String.valueOf(ch));
        }
    }

    private void qwertyChar(String t) {
        if (t == null || t.isEmpty()) return;
        if (mode == MODE_HIRA) {
            confirmToggle();
            StringBuilder out = new StringBuilder();
            roma = Kana.romaFeed(roma, t.charAt(0), out);
            comp.append(out);
            changed();
        } else {
            flushAll();
            commit(shift || caps ? t.toUpperCase() : t);
            if (shift && !caps) {
                shift = false;
                refreshViews();
            }
        }
    }

    private void flushRoma() {
        if (!roma.isEmpty()) {
            comp.append(Kana.romaFlush(roma));
            roma = "";
        }
    }

    /** 入力中の文字を、そのまま（ひらがなのまま）確定する。確定した文字を返す。 */
    private String commitRaw() {
        confirmToggle();
        flushRoma();
        String s = comp.toString();
        comp.setLength(0);
        InputConnection ic = ic();
        if (ic != null) {
            if (s.isEmpty()) ic.finishComposingText(); else ic.commitText(s, 1);
        }
        changed();
        return s;
    }

    private void flushAll() {
        clearNext();
        if (composing()) commitRaw(); else confirmToggle();
    }

    private void commitCandidate(int i) {
        if (i < 0 || i >= cands.size()) return;
        Converter.Cand c = cands.get(i);
        handler.removeCallbacks(toggleTimeout);
        toggleActive = false;
        toggleKey = -1;
        InputConnection ic = ic();
        if (ic == null) return;
        ic.beginBatchEdit();
        ic.commitText(c.text, 1);
        if (!noLearn && c.learn) hist.add(c.reading, c.text);
        comp.delete(0, Math.min(c.consumed, comp.length()));
        changed();
        afterCommit(c.reading, c.text);
        refreshViews();
        ic.endBatchEdit();
        lastEdit = android.os.SystemClock.uptimeMillis();
    }

    private boolean backspace() {
        if (candFocus) {
            candFocus = false;
            sel = -1;
            bar.setSelected(-1);
            updateComposing();
            if (nextShown) refreshViews();
            updateBackCallback();
            return true;
        }
        if (!roma.isEmpty()) {
            roma = roma.substring(0, roma.length() - 1);
            changed();
            return true;
        }
        if (comp.length() > 0) {
            handler.removeCallbacks(toggleTimeout);
            toggleActive = false;
            toggleKey = -1;
            comp.deleteCharAt(comp.length() - 1);
            changed();
            return true;
        }
        return false;
    }

    private void enter() {
        if (composing()) {
            if (candFocus && sel >= 0) {
                commitCandidate(sel);
            } else {
                String s = commitRaw();
                if (!s.isEmpty() && mode == MODE_HIRA) {
                    afterCommit(s, s);
                    refreshViews();
                }
            }
            return;
        }
        if (nextShown && candFocus && sel >= 0) {
            commitNext(sel);
            return;
        }
        clearNext();
        lastText = null;
        InputConnection ic = ic();
        if (ic == null) return;
        if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(action);
        } else if (multiLine) {
            ic.commitText("\n", 1);
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
        }
    }

    private void focusNext() {
        if (cands.isEmpty()) return;
        confirmToggle();
        if (!candFocus) {
            candFocus = true;
            sel = 0;
        } else {
            sel = (sel + 1) % cands.size();
        }
        bar.setSelected(sel);
        updateComposing();
        if (nextShown) refreshViews();
        updateBackCallback();
    }

    private void focusPrev() {
        if (cands.isEmpty() || !candFocus) return;
        sel = sel > 0 ? sel - 1 : cands.size() - 1;
        bar.setSelected(sel);
        updateComposing();
    }

    private void space() {
        if (composing()) {
            focusNext();
        } else {
            commit(mode == MODE_HIRA ? "　" : " ");
        }
    }

    private void cycleMode() {
        flushAll();
        mode = (mode + 1) % 3;
        shift = caps = false;
        changed();
    }

    /** 画面のキーボードの配列（テンキーと QWERTY）を、今の入力モード（日本語・英字）について切り替える。 */
    private void toggleLayout() {
        boolean en = mode == MODE_ALPHA;
        prefs.edit().putBoolean(en ? SettingsActivity.KEY_QWERTY_EN : SettingsActivity.KEY_QWERTY,
                !SettingsActivity.qwerty(prefs, en)).apply();
        setHardMode(false);
        refreshViews();
    }

    private void toggleSymbols() {
        if (symbolOpen) closeSymbols(); else openSymbols();
    }

    private void openSymbols() {
        flushAll();
        symbolOpen = true;
        sym.reset();
        applyVisibility();
    }

    private void closeSymbols() {
        if (!symbolOpen) return;
        symbolOpen = false;
        applyVisibility();
    }

    // ---------------------------------------------------------------- 本体のキー

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        // 文字の入力欄が無い画面（ホームやダイヤルなど）では、キーをそのままアプリに渡す
        if (ic() == null || !hasEditor()) return super.onKeyDown(keyCode, event);
        if (batch(() -> handleHardKey(keyCode, event))) {
            eatenKeys.add(keyCode);
            if (isTypingKey(keyCode)) setHardMode(true);
            if (!isInputViewShown()) {
                showFromHardKey = true;
                requestShowSelf(0);
            }
            return true;
        }
        eatenKeys.remove(keyCode);
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (eatenKeys.remove(keyCode)) {
            if (isModeKey(keyCode) && (event.getFlags() & KeyEvent.FLAG_CANCELED_LONG_PRESS) == 0 && event.isTracking()) {
                if (symbolOpen) sym.nextTab();
                else batch(() -> {
                    cycleMode();
                    return true;
                });
            }
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    @Override
    public boolean onKeyLongPress(int keyCode, KeyEvent event) {
        if (isModeKey(keyCode)) {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            imm.showInputMethodPicker();
            return true;
        }
        return super.onKeyLongPress(keyCode, event);
    }

    /** 文字の入力欄につながっているか。入力欄が無い画面でも、システムは仮のつながりを作るので見分ける。 */
    private boolean hasEditor() {
        EditorInfo ei = getCurrentInputEditorInfo();
        return getCurrentInputStarted() && ei != null && ei.inputType != InputType.TYPE_NULL;
    }

    /** 押したら画面のキーボードを引っ込めるキー（文字を打つキー）。 */
    private static boolean isTypingKey(int k) {
        return k >= KeyEvent.KEYCODE_0 && k <= KeyEvent.KEYCODE_9 || k == KeyEvent.KEYCODE_STAR
                || k == KeyEvent.KEYCODE_POUND || k == KeyEvent.KEYCODE_CALL || isModeKey(k) || isSymbolKey(k);
    }

    /** III キー（あ/A/1）。純正は入力中だけ F8 に付け替えていたので、両方を受ける。 */
    private static boolean isModeKey(int k) {
        return k == KeyEvent.KEYCODE_F3 || k == KeyEvent.KEYCODE_F8;
    }

    /** IV キー（@記号）。純正の付け替え先は F9。 */
    private static boolean isSymbolKey(int k) {
        return k == KeyEvent.KEYCODE_F4 || k == KeyEvent.KEYCODE_F9;
    }

    private boolean handleHardKey(int k, KeyEvent e) {
        int rep = e.getRepeatCount();
        if (isModeKey(k)) {
            if (rep == 0) e.startTracking();
            return true;
        }
        if (symbolOpen) {
            switch (k) {
                case KeyEvent.KEYCODE_DPAD_LEFT: sym.move(-1, 0); return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT: sym.move(1, 0); return true;
                case KeyEvent.KEYCODE_DPAD_UP: sym.move(0, -1); return true;
                case KeyEvent.KEYCODE_DPAD_DOWN: sym.move(0, 1); return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                    if (rep == 0) {
                        String s = sym.selected();
                        if (s != null) commit(s);
                    }
                    return true;
                case KeyEvent.KEYCODE_BACK:
                case KeyEvent.KEYCODE_DEL:
                    if (rep == 0) closeSymbols();
                    return true;
            }
            if (isSymbolKey(k)) {
                if (rep == 0) closeSymbols();
                return true;
            }
            return false;
        }
        if (k >= KeyEvent.KEYCODE_0 && k <= KeyEvent.KEYCODE_9) {
            if (rep == 0) inputKey(k - KeyEvent.KEYCODE_0);
            return true;
        }
        if (k == KeyEvent.KEYCODE_STAR || k == KeyEvent.KEYCODE_POUND) {
            if (rep == 0) inputKey(k == KeyEvent.KEYCODE_STAR ? 10 : 11);
            return true;
        }
        if (isSymbolKey(k)) {
            if (rep == 0) openSymbols();
            return true;
        }
        switch (k) {
            case KeyEvent.KEYCODE_CALL:
                return rep == 0 && reverseToggle();
            case KeyEvent.KEYCODE_DEL:
                if (composing() || candFocus) return backspace();
                clearNext();
                lastText = null;
                return false;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (!composing() && !candFocus) {
                    clearNext();
                    lastText = null;
                    return false;
                }
                if (rep == 0) enter();
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                // 次の言葉の候補が出ているときは、↓ で候補を選び始める
                if (!composing() && !nextShown) return false;
                focusNext();
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (!composing() && !candFocus) {
                    clearNext();
                    lastText = null;
                    return false;
                }
                if (candFocus) focusPrev();
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (!composing() && !candFocus) {
                    clearNext();
                    lastText = null;
                    return false;
                }
                if (candFocus) {
                    focusNext();
                } else if (toggleActive) {
                    confirmToggle();
                    updateComposing();
                }
                return true;
            case KeyEvent.KEYCODE_BACK:
                if (candFocus) {
                    backspace();
                    return true;
                }
                if (nextShown) {
                    clearNext();
                    return true;
                }
                return false;
        }
        return false;
    }

    // ---------------------------------------------------------------- 画面のキーボード・帯・記号

    @Override
    public void onKey(int code, int index, int flick, String text) {
        batch(() -> {
            onKeyInner(code, index, flick, text);
            return true;
        });
    }

    private void onKeyInner(int code, int index, int flick, String text) {
        switch (code) {
            case KeyboardView.C_KANA:
                if (flick != KeyboardView.F_NONE && mode != MODE_NUM && index != 10) flickInput(index, flick);
                else inputKey(index);
                break;
            case KeyboardView.C_CHAR:
                qwertyChar(text);
                break;
            case KeyboardView.C_DEL:
                if (!backspace()) {
                    clearNext();
                    lastText = null;
                    sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
                }
                break;
            case KeyboardView.C_LEFT:
                if (composing() || candFocus) {
                    focusPrev();
                } else {
                    clearNext();
                    lastText = null;
                    sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT);
                }
                break;
            case KeyboardView.C_RIGHT:
                if (!composing() && !candFocus) {
                    clearNext();
                    lastText = null;
                    sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT);
                } else if (candFocus) {
                    focusNext();
                } else if (toggleActive) {
                    confirmToggle();
                    updateComposing();
                }
                break;
            case KeyboardView.C_SPACE:
                space();
                break;
            case KeyboardView.C_ENTER:
                enter();
                break;
            case KeyboardView.C_MODE:
                cycleMode();
                break;
            case KeyboardView.C_SYMBOL:
                toggleSymbols();
                break;
            case KeyboardView.C_REVERSE:
                reverseToggle();
                break;
            case KeyboardView.C_SHIFT:
                if (!shift) shift = true;
                else if (!caps) caps = true;
                else shift = caps = false;
                refreshViews();
                break;
            case KeyboardView.C_LAYOUT:
                toggleLayout();
                break;
        }
    }

    @Override
    public void onModeTap() {
        batch(() -> {
            cycleMode();
            return true;
        });
    }

    @Override
    public void onCandidateTap(int index) {
        if (nextShown) commitNext(index); else commitCandidate(index);
    }

    @Override
    public void onIconTap(int icon) {
        switch (icon) {
            case CandidateBar.ICON_SYMBOL:
                toggleSymbols();
                break;
            case CandidateBar.ICON_SETTINGS:
                Intent i = new Intent(this, SettingsActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                break;
            case CandidateBar.ICON_HIDE:
                requestHideSelf(0);
                break;
        }
    }

    @Override
    public void onSymbol(String s) {
        commit(s);
    }

    @Override
    public void onSymbolClose() {
        closeSymbols();
    }
}
