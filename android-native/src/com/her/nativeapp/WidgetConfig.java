package com.her.nativeapp;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

/** Shown by the launcher when a widget is placed (or edited): pick its design. */
public final class WidgetConfig extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setResult(RESULT_CANCELED);
        int id = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        AppWidgetManager m = AppWidgetManager.getInstance(this);
        AppWidgetProviderInfo info = m.getAppWidgetInfo(id);
        if (info == null) { finish(); return; }
        int type = 0; for (int i = 0; i < Widgets.CLASSES.length; i++) if (Widgets.CLASSES[i].getName().equals(info.provider.getClassName())) type = i;
        final int kind = type;
        Theme.init(this);
        Window w = getWindow();
        w.setStatusBarColor(Theme.bg); w.setNavigationBarColor(Theme.bg);
        w.getDecorView().setSystemUiVisibility(Theme.dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        float d = getResources().getDisplayMetrics().density;
        LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL); col.setBackgroundColor(Theme.bg);
        col.setPadding(Math.round(18 * d), Math.round(40 * d), Math.round(18 * d), Math.round(18 * d)); col.setFitsSystemWindows(false);
        TextView t = new TextView(this); t.setText(Widgets.NAMES[kind]); t.setTextSize(30); t.setTypeface(Typeface.DEFAULT_BOLD); t.setTextColor(Theme.text);
        t.setPadding(0, 0, 0, Math.round(16 * d)); col.addView(t);
        final int[] sel = {Widgets.design(this, id, kind)};
        col.addView(Widgets.chooser(this, kind, sel[0], i -> sel[0] = i));
        col.addView(new View(this), new LinearLayout.LayoutParams(-1, 0, 1));
        TextView ok = new TextView(this); ok.setText("Done"); ok.setTextSize(16); ok.setTypeface(Typeface.DEFAULT_BOLD); ok.setTextColor(Theme.onAccent); ok.setGravity(Gravity.CENTER);
        ok.setBackground(Sheet.rect(Theme.accent, 26 * d));
        ok.setOnClickListener(v -> {
            Widgets.prefs(this).edit().putInt("w" + id, sel[0]).apply();
            Widgets.update(this, m, id, kind);
            setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id));
            finish();
        });
        col.addView(ok, new LinearLayout.LayoutParams(-1, Math.round(52 * d)));
        setContentView(col);
    }
}
