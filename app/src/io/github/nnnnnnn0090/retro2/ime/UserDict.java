package io.github.nnnnnnn0090.retro2.ime;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** 単語登録。「読み TAB 単語」を 1 行ずつ files/userdict.tsv に保存する。設定画面とキーボードで共有する。 */
final class UserDict {
    static final int MAX_READING = 30, MAX_WORD = 50, MAX_COUNT = 1000;

    private static UserDict sInstance;

    static synchronized UserDict get(Context c) {
        if (sInstance == null) sInstance = new UserDict(new File(c.getApplicationContext().getFilesDir(), "userdict.tsv"));
        return sInstance;
    }

    private final File file;
    /** {読み, 単語}。新しく登録したものほど後ろ。 */
    private final ArrayList<String[]> words = new ArrayList<>();

    UserDict(File file) {
        this.file = file;
        if (!file.exists()) return;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                int t = line.indexOf('\t');
                if (t > 0 && t < line.length() - 1) words.add(new String[]{line.substring(0, t), line.substring(t + 1)});
            }
        } catch (Exception ignored) {
        }
    }

    /** 読みをひらがなにそろえる。使えない文字があれば null。 */
    static String normalizeReading(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 'ァ' && c <= 'ヶ') c = (char) (c - 0x60);
            if (c == ' ' || c == '　') continue;
            if (!(c >= 'ぁ' && c <= 'ゖ' || c == 'ー' || c == 'ゝ' || c == 'ゞ')) return null;
            b.append(c);
        }
        return b.length() == 0 || b.length() > MAX_READING ? null : b.toString();
    }

    synchronized List<String[]> all() {
        return new ArrayList<>(words);
    }

    synchronized int size() {
        return words.size();
    }

    /** 登録する。同じ読みと単語がすでにあれば、新しいものとして入れ直す。 */
    synchronized boolean add(String reading, String word) {
        if (reading.isEmpty() || word.isEmpty() || word.indexOf('\t') >= 0 || word.indexOf('\n') >= 0) return false;
        removeInner(reading, word);
        if (words.size() >= MAX_COUNT) return false;
        words.add(new String[]{reading, word});
        return save();
    }

    synchronized void remove(String reading, String word) {
        if (removeInner(reading, word)) save();
    }

    private boolean removeInner(String reading, String word) {
        for (int i = 0; i < words.size(); i++) {
            String[] w = words.get(i);
            if (w[0].equals(reading) && w[1].equals(word)) {
                words.remove(i);
                return true;
            }
        }
        return false;
    }

    /** 読みがちょうど reading の単語（新しい順）。 */
    synchronized List<String> exact(String reading) {
        ArrayList<String> res = new ArrayList<>();
        for (int i = words.size() - 1; i >= 0; i--) {
            if (words.get(i)[0].equals(reading)) res.add(words.get(i)[1]);
        }
        return res;
    }

    synchronized boolean contains(String reading, String word) {
        for (String[] w : words) if (w[0].equals(reading) && w[1].equals(word)) return true;
        return false;
    }

    /** 読みが reading で始まり、それより長いもの。{読み, 単語} を max 個。 */
    synchronized List<String[]> prefix(String reading, int max) {
        ArrayList<String[]> res = new ArrayList<>();
        for (int i = words.size() - 1; i >= 0 && res.size() < max; i--) {
            String[] w = words.get(i);
            if (w[0].length() > reading.length() && w[0].startsWith(reading)) res.add(w);
        }
        return res;
    }

    /** in の位置 i から始まる読みの単語。{読み, 単語}。 */
    synchronized List<String[]> startingAt(String in, int i) {
        ArrayList<String[]> res = new ArrayList<>();
        for (String[] w : words) {
            if (in.startsWith(w[0], i)) res.add(w);
        }
        return res;
    }

    private boolean save() {
        File tmp = new File(file.getPath() + ".tmp");
        try (Writer w = new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8)) {
            for (String[] x : words) {
                w.write(x[0]);
                w.write('\t');
                w.write(x[1]);
                w.write('\n');
            }
        } catch (Exception e) {
            return false;
        }
        return tmp.renameTo(file);
    }
}
