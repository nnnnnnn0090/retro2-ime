package io.github.nnnnnnn0090.retro2.ime;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.PriorityQueue;

/** かな漢字変換。辞書の語を並べた網（ラティス）から、コストが最小の並びを探す。 */
final class Converter {
    /** 候補 1 つ。consumed は、読みの先頭から何文字ぶんを置き換えるか。 */
    static final class Cand {
        final String text, reading;
        final int consumed;
        /** 学習してよいか（今日の日付などは覚えない）。 */
        final boolean learn;

        Cand(String text, String reading, int consumed) {
            this(text, reading, consumed, true);
        }

        Cand(String text, String reading, int consumed, boolean learn) {
            this.text = text;
            this.reading = reading;
            this.consumed = consumed;
            this.learn = learn;
        }
    }

    private static final class Node {
        int start, end, lid, rid, cost, total;
        String surface;
        Node prev;
    }

    private static final int MAX_WORD = 16;      // 1 語の読みの長さの上限
    private static final int PER_READING = 24;   // 網に入れる、読みごとの語の数
    private static final int UNKNOWN_COST = 12000;
    private static final int UNKNOWN_ID = 1851;  // 名詞,一般
    private static final int PREDICT_SCAN = 60000;
    /** 予測で、打った読みより 1 文字長くなるごとに足すコスト */
    private static final int PREDICT_PER_CHAR = 400;
    /** 人名・地名・組織名に足すコスト（ちょうどの語・予測） */
    private static final int PROPER_PENALTY = 1200;
    private static final int PROPER_PENALTY_PREDICT = 2500;
    private static final int KANA_WORD_PENALTY = 30000;

    private static final int RARE_COST = 7000;
    private static final int RARE_EXTRA = 4;

    private int lastCost;
    /** 登録した単語（候補を作るあいだだけ使う）。 */
    private UserDict user;
    /** 登録した単語のコスト（名詞として扱う） */
    private static final int USER_COST = 3000;

    private final Dict dict;

    Converter(Dict dict) {
        this.dict = dict;
    }

    /** 最小コストの並び（語の列）。読みが空なら空のリスト。 */
    private List<Node> bestPath(String in) {
        return bestPath(in, 0);
    }

    /**
     * kanaMin が 0 でなければ、かなだけで書く kanaMin 文字以上の語（「よろしくおねがいします」など）を
     * 選びにくくして、漢字まじりの並びを探す。
     */
    private List<Node> bestPath(String in, int kanaMin) {
        int n = in.length();
        List<List<Node>> endAt = new ArrayList<>(n + 1);
        for (int i = 0; i <= n; i++) endAt.add(new ArrayList<>());
        Node bos = new Node();
        bos.total = 0;
        endAt.get(0).add(bos);
        for (int i = 0; i < n; i++) {
            List<Node> prevs = endAt.get(i);
            if (prevs.isEmpty()) continue;
            boolean single = false;
            for (int len = 1; len <= MAX_WORD && i + len <= n; len++) {
                int k = dict.find(in, i, i + len);
                if (k < 0) continue;
                String rd = in.substring(i, i + len);
                int from = dict.entryFrom(k), to = Math.min(dict.entryTo(k), from + PER_READING);
                for (int e = from; e < to; e++) {
                    Node nd = new Node();
                    nd.start = i;
                    nd.end = i + len;
                    nd.lid = dict.lid(e);
                    nd.rid = dict.rid(e);
                    nd.cost = dict.cost(e);
                    nd.surface = dict.surface(e, rd);
                    if (kanaMin > 0 && len >= kanaMin && dict.posClass(nd.lid) == 0 && isKana(nd.surface)) {
                        nd.cost += KANA_WORD_PENALTY;
                    }
                    link(nd, prevs);
                    endAt.get(i + len).add(nd);
                }
                if (len == 1) single = true;
            }
            if (user != null) {
                for (String[] w : user.startingAt(in, i)) {
                    Node nd = new Node();
                    nd.start = i;
                    nd.end = i + w[0].length();
                    nd.lid = nd.rid = UNKNOWN_ID;
                    nd.cost = USER_COST;
                    nd.surface = w[1];
                    link(nd, prevs);
                    endAt.get(nd.end).add(nd);
                    if (nd.end == i + 1) single = true;
                }
            }
            if (!single) {
                Node nd = new Node();
                nd.start = i;
                nd.end = i + 1;
                nd.lid = nd.rid = UNKNOWN_ID;
                nd.cost = UNKNOWN_COST;
                nd.surface = in.substring(i, i + 1);
                link(nd, prevs);
                endAt.get(i + 1).add(nd);
            }
        }
        Node best = null;
        int bestTotal = Integer.MAX_VALUE;
        for (Node p : endAt.get(n)) {
            int t = p.total + dict.connCost(p.rid, 0);
            if (t < bestTotal) {
                bestTotal = t;
                best = p;
            }
        }
        ArrayList<Node> path = new ArrayList<>();
        for (Node p = best; p != null && p != bos; p = p.prev) path.add(0, p);
        lastCost = bestTotal;
        return path;
    }

    private void link(Node nd, List<Node> prevs) {
        int bestT = Integer.MAX_VALUE;
        Node bp = null;
        for (Node p : prevs) {
            int t = p.total + dict.connCost(p.rid, nd.lid);
            if (t < bestT) {
                bestT = t;
                bp = p;
            }
        }
        nd.prev = bp;
        nd.total = bestT + nd.cost;
    }

    /** 最小コストの並びを文節に分けたときの、最初の文節の読みの長さ。 */
    private int firstSegmentLength(List<Node> path) {
        if (path.isEmpty()) return 0;
        int end = path.get(0).end;
        for (int i = 1; i < path.size(); i++) {
            Node a = path.get(i - 1), b = path.get(i);
            if (dict.posClass(b.lid) == 1 || dict.posClass(a.rid) == 2) {
                end = b.end;
            } else {
                break;
            }
        }
        return end;
    }

    /** 読み全体を変換した文字列（最小コストの並び）。 */
    String convertAll(String reading) {
        StringBuilder b = new StringBuilder();
        for (Node nd : bestPath(reading)) b.append(nd.surface);
        return b.toString();
    }

    /** 語 1 つだけで文になるとしたときのコスト（文頭・文末とのつながりを含む）。 */
    private int wordCost(int e) {
        int lid = dict.lid(e), rid = dict.rid(e);
        int c = dict.connCost(0, lid) + dict.cost(e) + dict.connCost(rid, 0);
        return c;
    }

    private static final class Scored {
        final String text, reading;
        final long score;

        Scored(String text, String reading, long score) {
            this.text = text;
            this.reading = reading;
            this.score = score;
        }
    }

    /**
     * 読み reading の候補の一覧。
     * 学習した語のあと、全体の変換・ちょうどの語・予測（続きのある語）を同じ物差し（コスト）で並べ、
     * 最後に最初の文節だけの語、ひらがな・カタカナ。
     */
    List<Cand> candidates(String reading, History hist, UserDict user, boolean predict, int limit) {
        this.user = user;
        try {
            return candidatesInner(reading, hist, user, predict, limit);
        } finally {
            this.user = null;
        }
    }

    private List<Cand> candidatesInner(String reading, History hist, UserDict user, boolean predict, int limit) {
        int n = reading.length();
        ArrayList<Cand> out = new ArrayList<>();
        HashSet<String> seen = new HashSet<>();
        if (n == 0) return out;

        if (hist != null) {
            for (String t : hist.exact(reading)) add(out, seen, t, reading, n);
        }
        if (user != null) {
            for (String t : user.exact(reading)) add(out, seen, t, reading, n);
        }
        if (predict && hist != null && n >= 2) {
            // 前に確定した、続きのある語は上の方に
            for (String[] rt : hist.prefix(reading, 3)) add(out, seen, rt[1], rt[0], n);
        }
        if (predict && user != null && n >= 2) {
            for (String[] rt : user.prefix(reading, 3)) add(out, seen, rt[1], rt[0], n);
        }

        ArrayList<Scored> sc = new ArrayList<>();
        List<Node> path = bestPath(reading);
        int pathCost = lastCost;
        String all = join(path);
        // 長く打ったときは、全体の変換をいちばん前に（予測で長い語が前に来ないように）
        if (n >= LONG_INPUT) add(out, seen, all, reading, n);
        else sc.add(new Scored(all, reading, pathCost));
        // ひらがなのまま選ばれたときは、漢字まじりのものもすぐ後ろに
        // （「よろしくおねがいします」→「よろしくお願いします」、「わかりました」→「分かりました」）
        int kanaMin = hasLongKanaWord(path, reading) ? LONG_KANA : n >= 3 && all.equals(reading) ? 2 : 0;
        if (kanaMin > 0) {
            String alt = join(bestPath(reading, kanaMin));
            if (!alt.equals(all) && !isKana(alt)) sc.add(new Scored(alt, reading, pathCost + 1));
        }

        // ちょうどの語
        int k = dict.find(reading, 0, n);
        if (k >= 0) {
            int cnt = 0;
            for (int e = dict.entryFrom(k); e < dict.entryTo(k) && cnt < 80; e++, cnt++) {
                long s = wordCost(e) + (dict.proper(dict.lid(e)) ? PROPER_PENALTY : 0);
                sc.add(new Scored(dict.surface(e, reading), reading, s));
            }
        }
        // 予測
        if (predict) sc.addAll(predictions(reading, 16));
        sc.sort((x, y) -> Long.compare(x.score, y.score));
        int pos = 0;
        for (Scored x : sc) {
            add(out, seen, x.text, x.reading, n);
            if (++pos == 3) {
                addDates(out, seen, reading);
            }
        }
        addDates(out, seen, reading);

        // 最初の文節だけを置き換える候補
        int seg = firstSegmentLength(path);
        if (seg > 0 && seg < n) {
            addPrefixWords(out, seen, reading, seg, 20, hist);
            for (int j = n - 1; j >= 1; j--) {
                if (j != seg) addPrefixWords(out, seen, reading, j, 4, hist);
            }
        }
        add(out, seen, reading, reading, n);
        add(out, seen, Kana.toKatakana(reading), reading, n);
        if (out.size() > limit) return new ArrayList<>(out.subList(0, limit));
        return out;
    }

    private static final int LONG_KANA = 6;
    private static final int LONG_INPUT = 5;

    private boolean hasLongKanaWord(List<Node> path, String reading) {
        for (Node nd : path) {
            if (nd.end - nd.start >= LONG_KANA && nd.surface.equals(reading.substring(nd.start, nd.end))) return true;
        }
        return false;
    }

    private static boolean isKana(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!(c >= '\u3041' && c <= '\u309f' || c >= '\u30a0' && c <= '\u30ff')) return false;
        }
        return true;
    }

    private static String join(List<Node> path) {
        StringBuilder b = new StringBuilder();
        for (Node nd : path) b.append(nd.surface);
        return b.toString();
    }

    private void addPrefixWords(List<Cand> out, HashSet<String> seen, String reading, int len, int max, History hist) {
        String rd = reading.substring(0, len);
        if (hist != null) {
            for (String t : hist.exact(rd)) addPartial(out, seen, t, rd, len);
        }
        if (user != null) {
            for (String t : user.exact(rd)) addPartial(out, seen, t, rd, len);
        }
        int k = dict.find(reading, 0, len);
        if (k < 0) return;
        int cnt = 0;
        for (int e = dict.entryFrom(k); e < dict.entryTo(k) && cnt < max; e++) {
            if (addPartial(out, seen, dict.surface(e, rd), rd, len)) cnt++;
        }
    }

    private static boolean addPartial(List<Cand> out, HashSet<String> seen, String t, String rd, int len) {
        String key = t + "\u0000" + len;
        if (!seen.add(key)) return false;
        out.add(new Cand(t, rd, len));
        return true;
    }

    private static void addDates(List<Cand> out, HashSet<String> seen, String reading) {
        for (String d : DateWords.of(reading)) {
            if (seen.add(d)) out.add(new Cand(d, reading, reading.length(), false));
        }
    }

    private static void add(List<Cand> out, HashSet<String> seen, String t, String rd, int consumed) {
        if (t == null || t.isEmpty()) return;
        if (seen.add(t)) out.add(new Cand(t, rd, consumed));
    }

    /** 次の言葉の候補にする、短い助詞・助動詞など（ひらがなのまま出す）。 */
    private static final String[] NEXT_WORDS = {
            "は", "が", "を", "に", "で", "と", "も", "の", "へ", "や", "から", "まで", "より", "って",
            "です", "ます", "でした", "ました", "でしょう", "ません", "だ", "だった", "な", "ね", "よ", "か",
            "けど", "ので", "のに", "て", "た", "たい", "ない", "し", "さん", "ちゃん", "くん", "たち",
    };
    /** 次の言葉の候補にする、いちばんつながりやすいものからの差の上限 */
    private static final int NEXT_RANGE = 2500;

    /**
     * 確定した語（読み reading、表記 text）の右側の品詞 ID（次の語とのつながりを見るため）。
     * 分からないとき（辞書に無い文字など）は -1。
     */
    int rightId(String reading, String text, UserDict user) {
        if (reading.isEmpty()) return -1;
        if (user != null && user.contains(reading, text)) return UNKNOWN_ID;
        int k = dict.find(reading, 0, reading.length());
        if (k >= 0) {
            for (int e = dict.entryFrom(k); e < dict.entryTo(k); e++) {
                if (dict.surface(e, reading).equals(text)) return dict.rid(e);
            }
        }
        this.user = user;
        try {
            List<Node> p = bestPath(reading);
            if (p.isEmpty() || !join(p).equals(text)) return -1;
            Node last = p.get(p.size() - 1);
            return last.cost == UNKNOWN_COST ? -1 : last.rid;
        } finally {
            this.user = null;
        }
    }

    /** 右側の品詞 ID が rid の語のあとに続きやすい短い語（つながりやすい順に max 個）。 */
    List<Cand> nextWords(int rid, int max) {
        ArrayList<Cand> out = new ArrayList<>();
        // 助詞・助動詞などのあと（「私は」「行きます」）は、次に来る語の見当がつかないので出さない
        if (rid < 0 || dict.posClass(rid) == 1) return out;
        ArrayList<Scored> sc = new ArrayList<>();
        for (String r : NEXT_WORDS) {
            int k = dict.find(r, 0, r.length());
            if (k < 0) continue;
            long best = Long.MAX_VALUE;
            for (int e = dict.entryFrom(k), ee = Math.min(dict.entryTo(k), e + 12); e < ee; e++) {
                if (!dict.surface(e, r).equals(r)) continue;
                best = Math.min(best, (long) dict.connCost(rid, dict.lid(e)) + dict.cost(e));
            }
            if (best != Long.MAX_VALUE) sc.add(new Scored(r, r, best));
        }
        sc.sort((x, y) -> Long.compare(x.score, y.score));
        for (Scored x : sc) {
            if (out.size() == max || x.score > sc.get(0).score + NEXT_RANGE) break;
            out.add(new Cand(x.text, x.reading, 0, false));
        }
        return out;
    }

    /** 読みが prefix で始まる語のうち、ありふれたもの（コストが小さいもの）を max 個。 */
    private List<Scored> predictions(String prefix, int max) {
        ArrayList<Scored> res = new ArrayList<>();
        int pl = prefix.length();
        if (pl == 0) return res;
        int[] r = dict.prefixRange(prefix);
        PriorityQueue<long[]> pq = new PriorityQueue<>((a, b) -> Long.compare(b[0], a[0]));
        int to = Math.min(r[1], r[0] + PREDICT_SCAN);
        for (int k = r[0]; k < to; k++) {
            int rl = dict.readingLength(k);
            if (rl == pl) continue;
            long best = Long.MAX_VALUE;
            int be = -1;
            for (int x = dict.entryFrom(k), xe = Math.min(dict.entryTo(k), x + 4); x < xe; x++) {
                if (!dict.predictable(dict.lid(x))) continue;
                // めったに使わない語（追加辞書の記事名など）は、打った読みより長すぎるときは出さない
                if (dict.cost(x) >= RARE_COST && rl - pl > RARE_EXTRA) continue;
                long s = wordCost(x) + (dict.proper(dict.lid(x)) ? PROPER_PENALTY_PREDICT : 0);
                if (s < best) {
                    best = s;
                    be = x;
                }
            }
            if (be < 0) continue;
            long score = best + (long) PREDICT_PER_CHAR * (rl - pl);
            if (pq.size() < max) {
                pq.add(new long[]{score, be, k});
            } else if (score < pq.peek()[0]) {
                pq.poll();
                pq.add(new long[]{score, be, k});
            }
        }
        for (long[] a : pq) {
            String rd = dict.reading((int) a[2]);
            res.add(new Scored(dict.surface((int) a[1], rd), rd, a[0]));
        }
        return res;
    }
}
