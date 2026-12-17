package io.github.nnnnnnn0090.retro2.ime;

import android.content.Context;
import android.content.res.Configuration;

/** 色。端末のダークテーマに合わせて切り替える。 */
final class Theme {
    final int bg, keyBg, keyFnBg, keyPressed, keyText, keySub, barBg, candText, candSel, candSelText,
            modeOn, modeOff, accent, divider;

    private Theme(boolean dark) {
        if (dark) {
            bg = 0xff1b1c1f; keyBg = 0xff3a3b3f; keyFnBg = 0xff2a2b2e; keyPressed = 0xff5a5c62;
            keyText = 0xffeeeeee; keySub = 0xff9a9ca3; barBg = 0xff232428; candText = 0xffeeeeee;
            candSel = 0xff3f6fd8; candSelText = 0xffffffff; modeOn = 0xffffffff; modeOff = 0xff6c6e75;
            accent = 0xff6c9bff; divider = 0xff34353a;
        } else {
            bg = 0xffd4d6db; keyBg = 0xffffffff; keyFnBg = 0xffb9bcc3; keyPressed = 0xffe0e3ea;
            keyText = 0xff1d1d1f; keySub = 0xff74767c; barBg = 0xfff2f3f5; candText = 0xff1d1d1f;
            candSel = 0xff2f62d0; candSelText = 0xffffffff; modeOn = 0xff1d1d1f; modeOff = 0xffa2a4aa;
            accent = 0xff2f62d0; divider = 0xffdcdde1;
        }
    }

    static Theme of(Context c) {
        int night = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return new Theme(night == Configuration.UI_MODE_NIGHT_YES);
    }
}
