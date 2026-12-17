package io.github.nnnnnnn0090.retro2.ime;

import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Paths;

/** Mac などの上で変換を試す。引数: 辞書のフォルダ（app/assets）, 読み... */
public class ConvTest {
    public static void main(String[] a) throws Exception {
        String dir = a[0];
        FileChannel d = new RandomAccessFile(dir + "/dict.bin", "r").getChannel();
        FileChannel c = new RandomAccessFile(dir + "/conn.bin", "r").getChannel();
        Dict dict = new Dict(d.map(FileChannel.MapMode.READ_ONLY, 0, d.size()),
                c.map(FileChannel.MapMode.READ_ONLY, 0, c.size()),
                Files.readAllBytes(Paths.get(dir + "/pos.bin")));
        Converter cv = new Converter(dict);
        for (int i = 1; i < a.length; i++) {
            long t = System.nanoTime();
            String[] rt = a[i].split("=", 2);
            if (rt.length == 2) {
                // 読み=表記 で、次の言葉の候補を出す
                StringBuilder b = new StringBuilder();
                for (Converter.Cand x : cv.nextWords(cv.rightId(rt[0], rt[1], null), 8)) b.append(x.text).append(' ');
                System.out.println(rt[1] + " → " + b);
                continue;
            }
            java.util.List<Converter.Cand> cs = cv.candidates(a[i], null, null, true, 40);
            long ms = (System.nanoTime() - t) / 1000000;
            StringBuilder b = new StringBuilder();
            for (Converter.Cand x : cs) b.append(x.text).append(x.consumed < a[i].length() ? "(" + x.consumed + ")" : "").append(' ');
            System.out.println(a[i] + " [" + ms + "ms] " + b);
        }
    }
}
