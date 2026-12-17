package io.github.nnnnnnn0090.retro2.ime;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 辞書をダウンロードして入れる。設定画面から使う。
 * ダウンロードした zip は、アプリに書いてある SHA-256 と合うときだけ使う。
 * 展開して読めることを確かめてから、今の辞書と入れ替える（途中で失敗しても今の辞書は残る）。
 * 画面を閉じても、アプリが動いているあいだは続ける。
 */
final class DictDownloader {
    interface Listener {
        /** done / total はバイト数。total が分からなければ -1。 */
        void onProgress(long done, long total);

        /** error が null なら成功。キャンセルしたときは "キャンセルしました"。 */
        void onFinished(String error);
    }

    private static final String TAG = "Retro2Ime";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static Thread sThread;
    private static volatile boolean sCancel;
    private static Listener sListener;
    private static long sDone, sTotal = -1;

    private DictDownloader() {}

    static synchronized boolean running() {
        return sThread != null;
    }

    static synchronized void setListener(Listener l) {
        sListener = l;
        if (l != null && sThread != null) l.onProgress(sDone, sTotal);
    }

    static synchronized void cancel() {
        sCancel = true;
    }

    static synchronized void start(Context context, DictPackages.Pkg p) {
        if (sThread != null) return;
        Context app = context.getApplicationContext();
        sCancel = false;
        sDone = 0;
        sTotal = p.zipSize;
        sThread = new Thread(() -> {
            String err = null;
            try {
                install(app, p);
            } catch (Cancelled e) {
                err = "キャンセルしました";
            } catch (Throwable t) {
                Log.w(TAG, "辞書を入れられません", t);
                err = t.getMessage() != null ? t.getMessage() : t.toString();
            }
            String result = err;
            synchronized (DictDownloader.class) {
                sThread = null;
            }
            MAIN.post(() -> {
                Listener l;
                synchronized (DictDownloader.class) {
                    l = sListener;
                }
                if (l != null) l.onFinished(result);
            });
        }, "dict-download");
        sThread.start();
    }

    private static final class Cancelled extends IOException {}

    private static void progress(long done, long total) {
        synchronized (DictDownloader.class) {
            sDone = done;
            sTotal = total;
        }
        MAIN.post(() -> {
            Listener l;
            long d, t;
            synchronized (DictDownloader.class) {
                l = sListener;
                d = sDone;
                t = sTotal;
            }
            if (l != null) l.onProgress(d, t);
        });
    }

    private static void install(Context c, DictPackages.Pkg p) throws Exception {
        File files = c.getFilesDir();
        File work = new File(files, "dict-download");
        DictStore.deleteTree(work);
        if (!work.mkdirs()) throw new IOException("作業用のフォルダを作れません");
        try {
            long need = p.zipSize + p.installedSize + 16L * 1024 * 1024;
            if (files.getUsableSpace() < need) {
                throw new IOException("空き容量が足りません（約 " + (need >> 20) + " MB 必要です）");
            }
            File zip = new File(work, "dict.zip");
            download(p, zip);
            File out = new File(work, "dict");
            unzip(zip, out);
            //noinspection ResultOfMethodCallIgnored
            zip.delete();
            Dict.open(out); // 読めるか確かめる
            DictStore.writeInfo(out, p);
            // 入れ替え
            File cur = DictStore.dir(c), old = new File(work, "old");
            if (cur.exists() && !cur.renameTo(old)) throw new IOException("今の辞書を動かせません");
            if (!out.renameTo(cur)) {
                //noinspection ResultOfMethodCallIgnored
                old.renameTo(cur);
                throw new IOException("辞書を置けません");
            }
        } finally {
            DictStore.deleteTree(work);
        }
        Ime.dictChanged(c);
    }

    private static void download(DictPackages.Pkg p, File to) throws Exception {
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        HttpURLConnection con = (HttpURLConnection) new URL(p.url).openConnection();
        con.setConnectTimeout(20000);
        con.setReadTimeout(30000);
        con.setInstanceFollowRedirects(true);
        try {
            int code = con.getResponseCode();
            if (code != 200) throw new IOException("ダウンロードできません（HTTP " + code + "）");
            long total = con.getContentLengthLong();
            if (total <= 0) total = p.zipSize;
            long done = 0, lastReport = 0;
            byte[] buf = new byte[64 * 1024];
            try (InputStream in = new BufferedInputStream(con.getInputStream());
                 OutputStream out = new FileOutputStream(to)) {
                int r;
                while ((r = in.read(buf)) > 0) {
                    if (sCancel) throw new Cancelled();
                    out.write(buf, 0, r);
                    sha.update(buf, 0, r);
                    done += r;
                    if (done > p.zipSize + 1024 * 1024) throw new IOException("ファイルの大きさが違います");
                    if (done - lastReport > 256 * 1024) {
                        lastReport = done;
                        progress(done, total);
                    }
                }
            }
            progress(done, total);
        } finally {
            con.disconnect();
        }
        if (!hex(sha.digest()).equalsIgnoreCase(p.sha256)) {
            throw new IOException("ダウンロードしたファイルが壊れています。もう一度試してください");
        }
    }

    /** zip から辞書のファイル（と説明のテキスト）だけを取り出す。 */
    private static void unzip(File zip, File dir) throws IOException {
        if (!dir.mkdirs()) throw new IOException("フォルダを作れません");
        HashSet<String> allowed = new HashSet<>();
        for (String f : DictStore.FILES) allowed.add(f);
        allowed.add("README.txt");
        HashSet<String> got = new HashSet<>();
        byte[] buf = new byte[64 * 1024];
        try (ZipInputStream zin = new ZipInputStream(new BufferedInputStream(new FileInputStream(zip)))) {
            ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                String name = e.getName();
                if (e.isDirectory() || !allowed.contains(name)) continue;
                try (OutputStream out = new FileOutputStream(new File(dir, name))) {
                    int r;
                    while ((r = zin.read(buf)) > 0) {
                        if (sCancel) throw new Cancelled();
                        out.write(buf, 0, r);
                    }
                }
                got.add(name);
            }
        }
        for (String f : DictStore.FILES) {
            if (!got.contains(f)) throw new IOException("辞書のファイルが足りません: " + f);
        }
    }

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format("%02x", x));
        return s.toString();
    }
}
