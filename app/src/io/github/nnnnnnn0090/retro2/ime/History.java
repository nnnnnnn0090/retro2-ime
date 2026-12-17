package io.github.nnnnnnn0090.retro2.ime;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 学習。確定した「読み → 表記」を新しい順に覚え、次から候補の先頭に出す。 */
final class History {
    private static final int MAX = 3000;
    /** キーは 読み + TAB + 表記。新しいものほど後ろ（LinkedHashMap のアクセス順）。 */
    private final LinkedHashMap<String, Boolean> map = new LinkedHashMap<>(256, 0.75f, true);
    private final File file;
    private boolean dirty;

    History(File file) {
        this.file = file;
        if (!file.exists()) return;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (line.indexOf('\t') > 0) map.put(line, Boolean.TRUE);
            }
        } catch (Exception ignored) {
        }
    }

    void add(String reading, String text) {
        if (reading.isEmpty() || text.isEmpty() || reading.indexOf('\t') >= 0) return;
        map.put(reading + "\t" + text, Boolean.TRUE);
        while (map.size() > MAX) {
            Iterator<String> it = map.keySet().iterator();
            it.next();
            it.remove();
        }
        dirty = true;
    }

    /** 次の言葉の学習。前に確定した表記 prev のあとに、読み reading・表記 text を確定した。 */
    void addNext(String prev, String reading, String text) {
        if (prev.indexOf('\t') >= 0) return;
        if (reading.isEmpty() || text.isEmpty() || reading.indexOf('\t') >= 0 || text.indexOf('\t') >= 0) return;
        add(prev, reading + "\t" + text);
    }

    /** prev のあとに確定したことのある {読み, 表記}（新しい順に max 個）。 */
    List<String[]> next(String prev, int max) {
        ArrayList<String[]> res = new ArrayList<>();
        for (String rt : exact(prev)) {
            int t = rt.indexOf('\t');
            if (t > 0) res.add(new String[]{rt.substring(0, t), rt.substring(t + 1)});
            if (res.size() == max) break;
        }
        return res;
    }

    /** 読みがちょうど reading の表記（新しい順）。 */
    List<String> exact(String reading) {
        ArrayList<String> res = new ArrayList<>();
        String p = reading + "\t";
        ArrayList<String> keys = new ArrayList<>(map.keySet());
        for (int i = keys.size() - 1; i >= 0; i--) {
            String k = keys.get(i);
            if (k.startsWith(p)) res.add(k.substring(p.length()));
        }
        return res;
    }

    /** 読みが reading で始まり、それより長いもの。{読み, 表記} を新しい順に max 個。 */
    List<String[]> prefix(String reading, int max) {
        ArrayList<String[]> res = new ArrayList<>();
        ArrayList<String> keys = new ArrayList<>(map.keySet());
        for (int i = keys.size() - 1; i >= 0 && res.size() < max; i--) {
            String k = keys.get(i);
            int t = k.indexOf('\t');
            if (t > reading.length() && k.startsWith(reading)) {
                res.add(new String[]{k.substring(0, t), k.substring(t + 1)});
            }
        }
        return res;
    }

    void clear() {
        map.clear();
        dirty = true;
        save();
    }

    void save() {
        if (!dirty) return;
        File tmp = new File(file.getPath() + ".tmp");
        try (Writer w = new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8)) {
            for (Map.Entry<String, Boolean> e : map.entrySet()) {
                w.write(e.getKey());
                w.write('\n');
            }
        } catch (Exception e) {
            return;
        }
        if (tmp.renameTo(file)) dirty = false;
    }
}
