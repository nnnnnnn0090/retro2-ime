package io.github.nnnnnnn0090.retro2.ime;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** 「きょう」「ことし」「いま」などの読みに、今日の日付・令和の年・時刻を出す。 */
final class DateWords {
    private static final String[] WEEK = {"日", "月", "火", "水", "木", "金", "土"};

    private DateWords() {}

    static List<String> of(String reading) {
        ArrayList<String> r = new ArrayList<>();
        Calendar c = Calendar.getInstance();
        switch (reading) {
            case "きょう": case "ほんじつ": day(r, c, 0); break;
            case "あした": case "あす": case "みょうにち": day(r, c, 1); break;
            case "あさって": day(r, c, 2); break;
            case "きのう": case "さくじつ": day(r, c, -1); break;
            case "おととい": day(r, c, -2); break;
            case "ことし": case "ほんねん": year(r, c, 0); break;
            case "らいねん": year(r, c, 1); break;
            case "きょねん": case "さくねん": year(r, c, -1); break;
            case "れいわ": r.add(reiwa(c.get(Calendar.YEAR)) + "年"); break;
            case "こんげつ": r.add((c.get(Calendar.MONTH) + 1) + "月"); break;
            case "いま": case "げんざい": case "じこく":
                int h = c.get(Calendar.HOUR_OF_DAY), m = c.get(Calendar.MINUTE);
                r.add(h + ":" + two(m));
                r.add(h + "時" + m + "分");
                r.add((h < 12 ? "午前" : "午後") + (h % 12) + "時" + m + "分");
                break;
            default: break;
        }
        return r;
    }

    private static void day(List<String> r, Calendar base, int add) {
        Calendar c = (Calendar) base.clone();
        c.add(Calendar.DAY_OF_MONTH, add);
        int y = c.get(Calendar.YEAR), mo = c.get(Calendar.MONTH) + 1, d = c.get(Calendar.DAY_OF_MONTH);
        String w = WEEK[c.get(Calendar.DAY_OF_WEEK) - 1];
        r.add(mo + "月" + d + "日");
        r.add(mo + "月" + d + "日(" + w + ")");
        r.add(y + "/" + two(mo) + "/" + two(d));
        r.add(y + "年" + mo + "月" + d + "日");
        r.add(reiwa(y) + "年" + mo + "月" + d + "日");
        r.add(w + "曜日");
    }

    private static void year(List<String> r, Calendar base, int add) {
        int y = base.get(Calendar.YEAR) + add;
        r.add(y + "年");
        r.add(reiwa(y) + "年");
    }

    /** 令和の年。元年は「令和元」。 */
    static String reiwa(int y) {
        int n = y - 2018;
        return "令和" + (n == 1 ? "元" : String.valueOf(n));
    }

    private static String two(int v) {
        return v < 10 ? "0" + v : String.valueOf(v);
    }
}
