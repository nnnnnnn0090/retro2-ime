package io.github.nnnnnnn0090.retro2.ime;

import java.util.HashMap;

/** かなの表（トグル、フリック、ローマ字、濁点）と文字の変換。 */
final class Kana {
    private Kana() {}

    // ---- テンキーのトグル（本体キー・画面のテンキー共通）。添字はキー 0〜9、10=*、11=# ----
    static final String[] TOGGLE_HIRA = {
            "わをんゎー", "あいうえおぁぃぅぇぉ", "かきくけこ", "さしすせそ", "たちつてとっ",
            "なにぬねの", "はひふへほ", "まみむめも", "やゆよゃゅょ", "らりるれろ",
            null, "、。？！・　"};
    static final String[] TOGGLE_ALPHA = {
            " 0", ".@-_/:~1", "abc2", "def3", "ghi4", "jkl5", "mno6", "pqrs7", "tuv8", "wxyz9",
            null, ".,?!'\"-()"};

    // ---- 画面のテンキーのフリック。順に 中央・左・上・右・下（無い方向は空白） ----
    static final String[] FLICK_HIRA = {
            "わをんー ", "あいうえお", "かきくけこ", "さしすせそ", "たちつてと",
            "なにぬねの", "はひふへほ", "まみむめも", "や（ゆ）よ", "らりるれろ",
            null, "、。？！…"};
    static final String[] FLICK_ALPHA = {
            " 0   ", "@#&_1", "abc2 ", "def3 ", "ghi4 ", "jkl5 ", "mno6 ", "pqrs7", "tuv8 ", "wxyz9",
            null, ".,?!-"};

    // ---- 濁点・半濁点・小文字の切り替え（* キー） ----
    private static final HashMap<Character, Character> MOD_NEXT = new HashMap<>();

    private static void cycle(String s) {
        for (int i = 0; i < s.length(); i++) {
            MOD_NEXT.put(s.charAt(i), s.charAt((i + 1) % s.length()));
        }
    }

    static {
        String[] groups = {
                "あぁ", "いぃ", "うぅゔ", "えぇ", "おぉ",
                "かが", "きぎ", "くぐ", "けげ", "こご",
                "さざ", "しじ", "すず", "せぜ", "そぞ",
                "ただ", "ちぢ", "つっづ", "てで", "とど",
                "はばぱ", "ひびぴ", "ふぶぷ", "へべぺ", "ほぼぽ",
                "やゃ", "ゆゅ", "よょ", "わゎ",
                "アァ", "イィ", "ウゥヴ", "エェ", "オォ", "カガ", "キギ", "クグ", "ケゲ", "コゴ",
                "サザ", "シジ", "スズ", "セゼ", "ソゾ", "タダ", "チヂ", "ツッヅ", "テデ", "トド",
                "ハバパ", "ヒビピ", "フブプ", "ヘベペ", "ホボポ", "ヤャ", "ユュ", "ヨョ", "ワヮ",
        };
        for (String g : groups) cycle(g);
    }

    /** * キーで c を次の形にする。変わらなければ 0。英字は大文字と小文字を入れ替える。 */
    static char modify(char c) {
        Character n = MOD_NEXT.get(c);
        if (n != null) return n;
        if (c >= 'a' && c <= 'z') return (char) (c - 32);
        if (c >= 'A' && c <= 'Z') return (char) (c + 32);
        return 0;
    }

    static String toKatakana(CharSequence s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            b.append(c >= 'ぁ' && c <= 'ゖ' ? (char) (c + 0x60) : c);
        }
        return b.toString();
    }

    private static final String HALF_SRC =
            "。「」、・ヲァィゥェォャュョッーアイウエオカキクケコサシスセソタチツテトナニヌネノハヒフヘホマミムメモヤユヨラリルレロワン゛゜";
    private static final String DAKU_SRC = "ガギグゲゴザジズゼゾダヂヅデドバビブベボ";
    private static final String HANDAKU_SRC = "パピプペポ";

    /** 全角カタカナを半角カタカナに。 */
    static String toHalfKatakana(CharSequence s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int k;
            if ((k = HALF_SRC.indexOf(c)) >= 0) {
                b.append((char) (0xFF61 + k));
            } else if ((k = DAKU_SRC.indexOf(c)) >= 0) {
                b.append(toHalfKatakana(String.valueOf((char) (c - 1)))).append('ﾞ');
            } else if ((k = HANDAKU_SRC.indexOf(c)) >= 0) {
                b.append(toHalfKatakana(String.valueOf((char) (c - 2)))).append('ﾟ');
            } else if (c == 'ヴ') {
                b.append("ｳﾞ");
            } else {
                b.append(c);
            }
        }
        return b.toString();
    }

    /** 半角の英数記号を全角に。 */
    static String toFullWidth(CharSequence s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == ' ') b.append('　');
            else if (c > ' ' && c < 0x7f) b.append((char) (c + 0xFEE0));
            else b.append(c);
        }
        return b.toString();
    }

    static boolean isHiragana(CharSequence s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!(c >= 'ぁ' && c <= 'ゖ' || c == 'ー')) return false;
        }
        return s.length() > 0;
    }

    // ---- ローマ字（QWERTY） ----
    private static final HashMap<String, String> ROMA = new HashMap<>();
    static int romaMaxLen = 4;

    private static void r(String k, String v) { ROMA.put(k, v); }

    static {
        String[] vow = {"a", "i", "u", "e", "o"};
        String[][] rows = {
                {"", "あいうえお"}, {"k", "かきくけこ"}, {"s", "さしすせそ"}, {"t", "たちつてと"},
                {"n", "なにぬねの"}, {"h", "はひふへほ"}, {"m", "まみむめも"}, {"y", "やいゆいぇよ"},
                {"r", "らりるれろ"}, {"w", "わうぃうぇを"}, {"g", "がぎぐげご"}, {"z", "ざじずぜぞ"},
                {"d", "だぢづでど"}, {"b", "ばびぶべぼ"}, {"p", "ぱぴぷぺぽ"}, {"l", "ぁぃぅぇぉ"},
                {"x", "ぁぃぅぇぉ"}, {"c", "かしくせこ"}, {"f", "ふぁふぃふふぇふぉ"}, {"v", "ゔぁゔぃゔゔぇゔぉ"},
                {"j", "じゃじじゅじぇじょ"}, {"q", "くぁくぃくくぇくぉ"},
        };
        for (String[] row : rows) {
            String c = row[0], k = row[1];
            if (k.length() == 5) {
                for (int i = 0; i < 5; i++) r(c + vow[i], String.valueOf(k.charAt(i)));
            }
        }
        r("ya", "や"); r("yu", "ゆ"); r("yo", "よ"); r("yi", "い"); r("ye", "いぇ");
        r("wa", "わ"); r("wi", "うぃ"); r("wu", "う"); r("we", "うぇ"); r("wo", "を");
        r("fa", "ふぁ"); r("fi", "ふぃ"); r("fu", "ふ"); r("fe", "ふぇ"); r("fo", "ふぉ");
        r("va", "ゔぁ"); r("vi", "ゔぃ"); r("vu", "ゔ"); r("ve", "ゔぇ"); r("vo", "ゔぉ");
        r("ja", "じゃ"); r("ji", "じ"); r("ju", "じゅ"); r("je", "じぇ"); r("jo", "じょ");
        r("qa", "くぁ"); r("qi", "くぃ"); r("qu", "く"); r("qe", "くぇ"); r("qo", "くぉ");
        r("shi", "し"); r("chi", "ち"); r("tsu", "つ"); r("ci", "し"); r("ce", "せ");
        r("si", "し"); r("ti", "ち"); r("tu", "つ"); r("hu", "ふ"); r("zi", "じ"); r("di", "ぢ"); r("du", "づ");
        String[][] yo = {
                {"ky", "き"}, {"sh", "し"}, {"sy", "し"}, {"ch", "ち"}, {"ty", "ち"}, {"cy", "ち"},
                {"ny", "に"}, {"hy", "ひ"}, {"my", "み"}, {"ry", "り"}, {"gy", "ぎ"}, {"zy", "じ"},
                {"jy", "じ"}, {"dy", "ぢ"}, {"by", "び"}, {"py", "ぴ"}, {"fy", "ふ"}, {"vy", "ゔ"},
        };
        for (String[] y : yo) {
            r(y[0] + "a", y[1] + "ゃ"); r(y[0] + "u", y[1] + "ゅ"); r(y[0] + "o", y[1] + "ょ");
            r(y[0] + "e", y[1] + "ぇ");
            if (!y[0].equals("sh") && !y[0].equals("ch")) r(y[0] + "i", y[1] + "ぃ");
        }
        r("sha", "しゃ"); r("shu", "しゅ"); r("sho", "しょ"); r("she", "しぇ");
        r("cha", "ちゃ"); r("chu", "ちゅ"); r("cho", "ちょ"); r("che", "ちぇ");
        r("tha", "てゃ"); r("thi", "てぃ"); r("thu", "てゅ"); r("the", "てぇ"); r("tho", "てょ");
        r("dha", "でゃ"); r("dhi", "でぃ"); r("dhu", "でゅ"); r("dhe", "でぇ"); r("dho", "でょ");
        r("twu", "とぅ"); r("dwu", "どぅ"); r("tsa", "つぁ"); r("tsi", "つぃ"); r("tse", "つぇ"); r("tso", "つぉ");
        r("xtu", "っ"); r("ltu", "っ"); r("xtsu", "っ"); r("ltsu", "っ");
        r("xya", "ゃ"); r("xyu", "ゅ"); r("xyo", "ょ"); r("lya", "ゃ"); r("lyu", "ゅ"); r("lyo", "ょ");
        r("xwa", "ゎ"); r("lwa", "ゎ"); r("xka", "ゕ"); r("xke", "ゖ");
        r("nn", "ん"); r("n'", "ん"); r("xn", "ん");
        r("-", "ー"); r(",", "、"); r(".", "。"); r("[", "「"); r("]", "」"); r("/", "・");
        r("?", "？"); r("!", "！"); r("~", "〜");
    }

    /**
     * ローマ字の未確定部分 pending に文字 ch を足した結果。
     * out[0] に確定したかな、戻り値に残りのローマ字を返す。
     */
    static String romaFeed(String pending, char ch, StringBuilder out) {
        String p = pending + Character.toLowerCase(ch);
        while (!p.isEmpty()) {
            String v = ROMA.get(p);
            if (v != null) {
                out.append(v);
                return "";
            }
            if (hasPrefix(p)) return p;
            // っ（同じ子音の重ね）と、ん（n の後に子音）
            if (p.length() >= 2) {
                char a = p.charAt(0), b = p.charAt(1);
                if (a == b && a != 'n' && "bcdfghjklmpqrstvwxyz".indexOf(a) >= 0) {
                    out.append('っ');
                    p = p.substring(1);
                    continue;
                }
                if (a == 'n' && "aiueoyn'".indexOf(b) < 0) {
                    out.append('ん');
                    p = p.substring(1);
                    continue;
                }
            }
            // 変換できない先頭の 1 文字はそのまま出す
            out.append(p.charAt(0));
            p = p.substring(1);
        }
        return p;
    }

    /** 入力を確定するときに、残ったローマ字を片付ける（n は ん にする）。 */
    static String romaFlush(String pending) {
        if (pending.equals("n")) return "ん";
        return pending;
    }

    private static boolean hasPrefix(String p) {
        for (String k : ROMA.keySet()) {
            if (k.length() > p.length() && k.startsWith(p)) return true;
        }
        return false;
    }
}
