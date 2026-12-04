package com.glimmer.filter;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;

/** Light/dark colors for the app screens. Call {@link #apply} first thing in onCreate. */
final class Theme {
    static final String[] NAMES = {"Auto", "Light", "Dark"};

    // Text colors, from strongest to faintest, plus the page background.
    static int bg, title, body, hint, small, warn, link, good, ping, heat, tile;

    static boolean isLight(Context c) {
        int mode = Prefs.themeMode(c);
        if (mode == 1) return true;
        if (mode == 2) return false;
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                != Configuration.UI_MODE_NIGHT_YES;
    }

    static void apply(Activity a) {
        boolean light = isLight(a);
        a.setTheme(light ? android.R.style.Theme_Material_Light_NoActionBar
                : android.R.style.Theme_Material_NoActionBar);
        if (light) {
            bg = 0xFFF4F4F8; title = 0xFF111118; body = 0xFF2A2A33; hint = 0xFF4A4A55;
            small = 0xFF5F5F6A; warn = 0xFF8A5A00; link = 0xFF1F5FD0;
            good = 0xFF1B7A33; ping = 0xFFA85F00; heat = 0xFFB3261E; tile = 0xFFD9D9E2;
        } else {
            bg = 0xFF15151C; title = 0xFFFFFFFF; body = 0xFFDDDDDD; hint = 0xFFBBBBBB;
            small = 0xFF999999; warn = 0xFFFFD166; link = 0xFF7FB2FF;
            good = 0xFF7CE38B; ping = 0xFFFFB454; heat = 0xFFFF7A7A; tile = 0xFF2A2A33;
        }
    }

    private Theme() {}
}
