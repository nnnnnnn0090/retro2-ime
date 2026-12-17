package io.github.nnnnnnn0090.retro2.ime;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * 端末に入れた辞書の置き場所。files/dict/ に dict.bin・conn.bin・pos.bin と、
 * どの辞書かを書いた info.txt（パッケージの id）を置く。
 */
final class DictStore {
    static final String[] FILES = {"dict.bin", "conn.bin", "pos.bin"};
    private static final String INFO = "info.txt";

    private DictStore() {}

    static File dir(Context c) {
        return new File(c.getFilesDir(), "dict");
    }

    static boolean installed(Context c) {
        File d = dir(c);
        for (String f : FILES) {
            if (!new File(d, f).isFile()) return false;
        }
        return new File(d, INFO).isFile();
    }

    /** 入っている辞書を開く。入っていなければ null。 */
    static Dict open(Context c) throws IOException {
        return installed(c) ? Dict.open(dir(c)) : null;
    }

    /** 入っている辞書のパッケージ（DictPackages の 1 つ）。入っていない・知らないものなら null。 */
    static DictPackages.Pkg installedPackage(Context c) {
        if (!installed(c)) return null;
        try {
            String id = new String(Files.readAllBytes(new File(dir(c), INFO).toPath()), StandardCharsets.UTF_8).trim();
            for (DictPackages.Pkg p : DictPackages.ALL) {
                if (p.id.equals(id)) return p;
            }
        } catch (IOException ignored) {
        }
        return null;
    }

    static void writeInfo(File dir, DictPackages.Pkg p) throws IOException {
        Files.write(new File(dir, INFO).toPath(), p.id.getBytes(StandardCharsets.UTF_8));
    }

    static long sizeOnDisk(Context c) {
        long n = 0;
        File[] fs = dir(c).listFiles();
        if (fs != null) for (File f : fs) n += f.length();
        return n;
    }

    static void remove(Context c) {
        deleteTree(dir(c));
    }

    static void deleteTree(File f) {
        File[] fs = f.listFiles();
        if (fs != null) for (File x : fs) deleteTree(x);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
