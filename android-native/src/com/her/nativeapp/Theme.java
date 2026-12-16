package com.her.nativeapp;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;

/** Colours from the web version (warm paper / dark). */
final class Theme {
    static boolean dark;
    static int bg, surface, surface2, fill, sep, text, text2, text3, accent, onAccent, bar;

    static String appearance(Context c) { return c.getSharedPreferences("her", 0).getString("appearance", "auto"); }

    static void init(Context c) {
        String m = appearance(c);
        dark = m.equals("dark") || (m.equals("auto") && (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES);
        if (dark) {
            bg = Color.parseColor("#0d0b0a"); surface = Color.parseColor("#1a1613"); surface2 = Color.parseColor("#231e1a");
            fill = Color.argb(30, 255, 235, 215); sep = Color.argb(28, 255, 235, 215);
            text = Color.parseColor("#f3ebe3"); text2 = Color.parseColor("#a89c92"); text3 = Color.parseColor("#6f655d");
            accent = Color.parseColor("#ee7b69"); onAccent = Color.WHITE; bar = Color.argb(235, 30, 25, 21);
        } else {
            bg = Color.parseColor("#fbf6ef"); surface = Color.WHITE; surface2 = Color.parseColor("#f6efe6");
            fill = Color.argb(20, 120, 92, 66); sep = Color.argb(26, 70, 48, 28);
            text = Color.parseColor("#2b221c"); text2 = Color.parseColor("#7c6f66"); text3 = Color.parseColor("#aea197");
            accent = Color.parseColor("#e5705e"); onAccent = Color.WHITE; bar = Color.argb(240, 255, 255, 255);
        }
    }
}
