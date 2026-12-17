package io.github.nnnnnnn0090.retro2.ime;

import android.content.res.AssetFileDescriptor;
import android.content.res.AssetManager;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;

/**
 * Mozc のオープンな辞書を変換した dict.bin / conn.bin / pos.bin を読む。
 * 形式は tools/build_dict.py を参照。ファイルは APK に無圧縮で入れ、そのままメモリに割り当てる。
 */
final class Dict {
    static final int SF_PLAIN = 0, SF_SAME = 1, SF_KATA = 2;

    private final ByteBuffer readOff, entStart, readChars, entries, surfChars, conn;
    private final byte[] pos;
    final int nReadings, connSize;

    /** APK に入れた dict.bin / conn.bin / pos.bin を読む。 */
    static Dict load(AssetManager am) throws IOException {
        byte[] pos;
        try (java.io.InputStream in = am.open("pos.bin")) {
            pos = in.readAllBytes();
        }
        return new Dict(map(am, "dict.bin"), map(am, "conn.bin"), pos);
    }

    Dict(ByteBuffer d, ByteBuffer c, byte[] pos) throws IOException {
        d.order(ByteOrder.LITTLE_ENDIAN);
        c.order(ByteOrder.LITTLE_ENDIAN);
        if (d.getInt(0) != 0x31443252) throw new IOException("dict.bin magic");
        nReadings = d.getInt(4);
        int nEntries = d.getInt(8), nRead = d.getInt(12), nSurf = d.getInt(16);
        int o = 20;
        readOff = slice(d, o, (nReadings + 1) * 4); o += (nReadings + 1) * 4;
        entStart = slice(d, o, (nReadings + 1) * 4); o += (nReadings + 1) * 4;
        readChars = slice(d, o, nRead * 2); o += nRead * 2;
        entries = slice(d, o, nEntries * 12); o += nEntries * 12;
        surfChars = slice(d, o, nSurf * 2);
        if (c.getInt(0) != 0x31433252) throw new IOException("conn.bin magic");
        connSize = c.getInt(4);
        conn = slice(c, 8, connSize * connSize * 2);
        this.pos = pos;
    }

    /** APK の中のファイル（無圧縮で入れてある）を、そのままメモリに割り当てる。 */
    private static ByteBuffer map(AssetManager am, String name) throws IOException {
        try (AssetFileDescriptor afd = am.openFd(name);
             FileInputStream in = afd.createInputStream()) {
            FileChannel ch = in.getChannel();
            MappedByteBuffer b = ch.map(FileChannel.MapMode.READ_ONLY, afd.getStartOffset(), afd.getLength());
            b.order(ByteOrder.LITTLE_ENDIAN);
            return b;
        }
    }

    private static ByteBuffer slice(ByteBuffer b, int off, int len) {
        ByteBuffer d = b.duplicate();
        d.position(off);
        d.limit(off + len);
        return d.slice().order(ByteOrder.LITTLE_ENDIAN);
    }

    /** 品詞の種類: 0=自立、1=前の語にくっつく、2=次の語にくっつく */
    int posClass(int id) {
        return id >= 0 && id < pos.length ? pos[id] & 3 : 0;
    }

    /** 人名・地名・組織名か。 */
    boolean proper(int id) {
        return id >= 0 && id < pos.length && (pos[id] & 8) != 0;
    }

    /** 予測候補に出してよい品詞か（助詞や、活用の途中の形は出さない）。 */
    boolean predictable(int id) {
        return id >= 0 && id < pos.length && (pos[id] & 4) == 0;
    }

    int connCost(int leftRid, int rightLid) {
        return conn.getShort((leftRid * connSize + rightLid) * 2);
    }

    private int rOff(int k) { return readOff.getInt(k * 4); }

    int readingLength(int k) { return rOff(k + 1) - rOff(k); }

    String reading(int k) {
        int a = rOff(k), b = rOff(k + 1);
        char[] cs = new char[b - a];
        for (int i = 0; i < cs.length; i++) cs[i] = readChars.getChar((a + i) * 2);
        return new String(cs);
    }

    /** 読み k と key[start,end) を比べる。prefixOnly なら、読みが key で始まるとき 0。 */
    private int compare(int k, CharSequence key, int start, int end, boolean prefixOnly) {
        int a = rOff(k), b = rOff(k + 1);
        int la = b - a, lb = end - start, n = Math.min(la, lb);
        for (int i = 0; i < n; i++) {
            char x = readChars.getChar((a + i) * 2), y = key.charAt(start + i);
            if (x != y) return x - y;
        }
        if (prefixOnly && la >= lb) return 0;
        return la - lb;
    }

    /** 読みがちょうど key[start,end) のものの番号。無ければ -1。 */
    int find(CharSequence key, int start, int end) {
        int lo = 0, hi = nReadings - 1;
        while (lo <= hi) {
            int m = (lo + hi) >>> 1;
            int c = compare(m, key, start, end, false);
            if (c == 0) return m;
            if (c < 0) lo = m + 1; else hi = m - 1;
        }
        return -1;
    }

    /** 読みが key で始まる範囲 [from, to)。int[2] で返す。 */
    int[] prefixRange(CharSequence key) {
        int n = key.length();
        int lo = 0, hi = nReadings;
        while (lo < hi) {
            int m = (lo + hi) >>> 1;
            if (compare(m, key, 0, n, true) < 0) lo = m + 1; else hi = m;
        }
        int from = lo;
        hi = nReadings;
        while (lo < hi) {
            int m = (lo + hi) >>> 1;
            if (compare(m, key, 0, n, true) <= 0) lo = m + 1; else hi = m;
        }
        return new int[]{from, lo};
    }

    int entryFrom(int k) { return entStart.getInt(k * 4); }

    int entryTo(int k) { return entStart.getInt((k + 1) * 4); }

    int lid(int e) { return entries.getShort(e * 12) & 0xffff; }

    int rid(int e) { return entries.getShort(e * 12 + 2) & 0xffff; }

    int cost(int e) { return entries.getShort(e * 12 + 4); }

    String surface(int e, String reading) {
        int sf = entries.getShort(e * 12 + 6) & 0xffff;
        int kind = sf >>> 14, len = sf & 0x3fff;
        if (kind == SF_SAME) return reading;
        if (kind == SF_KATA) return Kana.toKatakana(reading);
        int off = entries.getInt(e * 12 + 8);
        char[] cs = new char[len];
        for (int i = 0; i < len; i++) cs[i] = surfChars.getChar((off + i) * 2);
        return new String(cs);
    }
}
