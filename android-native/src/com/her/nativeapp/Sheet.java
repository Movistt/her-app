package com.her.nativeapp;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

/** The app's own bottom sheets, option lists and toasts (no system dialogs or menus). */
final class Sheet {
    static Sheet current;
    interface Pick { void on(int i); }
    private final Activity a; private final float d;
    private FrameLayout layer; private View panel, scrim; private boolean closing;

    private Sheet(Activity a) { this.a = a; d = a.getResources().getDisplayMetrics().density; }
    private int dp(float v) { return Math.round(v * d); }

    static boolean dismissCurrent() { if (current == null) return false; current.close(null); return true; }

    static GradientDrawable rect(int color, float r) { GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(r); return g; }

    /** Actions: label, kind (0 normal, 1 primary, 2 destructive), runs after the sheet closed. */
    static final class Action { final String label; final int kind; final Runnable run; Action(String l, int k, Runnable r) { label = l; kind = k; run = r; } }

    static EditText field(Activity a, String hint, String value, boolean multi) {
        float d = a.getResources().getDisplayMetrics().density;
        EditText e = new EditText(a); e.setHint(hint); e.setText(value == null ? "" : value);
        e.setTextColor(Theme.text); e.setHintTextColor(Theme.text3); e.setTextSize(17);
        e.setBackground(rect(Theme.surface, 14 * d)); e.setPadding(Math.round(16 * d), Math.round(14 * d), Math.round(16 * d), Math.round(14 * d));
        e.setHighlightColor(Theme.fill);
        int t = android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
        if (multi) { e.setMinLines(4); e.setGravity(Gravity.TOP); t |= android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE; }
        e.setInputType(t);
        return e;
    }

    static void open(Activity a, String title, View content, Action... actions) {
        dismissCurrent();
        Sheet s = new Sheet(a); current = s; s.build(title, content, actions);
    }

    /** A list of choices. */
    static void list(Activity a, String title, String[] items, Pick p) {
        float d = a.getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(a); box.setOrientation(LinearLayout.VERTICAL);
        Sheet[] hold = new Sheet[1];
        for (int i = 0; i < items.length; i++) {
            int idx = i;
            TextView t = new TextView(a); t.setText(items[i]); t.setTextSize(17); t.setTextColor(Theme.text); t.setPadding(Math.round(18 * d), Math.round(15 * d), Math.round(18 * d), Math.round(15 * d));
            t.setBackground(rect(Theme.surface, 14 * d));
            t.setOnClickListener(v -> { hold[0].close(() -> p.on(idx)); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = Math.round(8 * d); box.addView(t, lp);
        }
        dismissCurrent();
        Sheet s = new Sheet(a); hold[0] = s; current = s; s.build(title, box, new Action[]{new Action("Close", 0, null)});
    }

    static void confirm(Activity a, String msg, String yes, Runnable run) {
        TextView t = new TextView(a); t.setText(msg); t.setTextSize(16); t.setTextColor(Theme.text2);
        open(a, "Are you sure?", t, new Action("Cancel", 0, null), new Action(yes, 2, run));
    }

    private void build(String title, View content, Action[] actions) {
        ViewGroup host = a.findViewById(android.R.id.content);
        layer = new FrameLayout(a); layer.setClickable(true);
        scrim = new View(a); scrim.setBackgroundColor(0x66281c12); scrim.setAlpha(0f);
        scrim.setOnClickListener(v -> close(null));
        layer.addView(scrim, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout p = new LinearLayout(a); p.setOrientation(LinearLayout.VERTICAL); panel = p;
        GradientDrawable bg = new GradientDrawable(); bg.setColor(Theme.dark ? 0xFF141110 : 0xFFFBF6EF); bg.setCornerRadii(new float[]{dp(26), dp(26), dp(26), dp(26), 0, 0, 0, 0}); p.setBackground(bg);
        p.setPadding(dp(20), dp(10), dp(20), dp(22)); p.setClickable(true); p.setElevation(dp(16));
        View grab = new View(a); grab.setBackground(rect(Theme.sep, dp(3))); LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(38), dp(5)); gl.gravity = Gravity.CENTER_HORIZONTAL; gl.bottomMargin = dp(14); p.addView(grab, gl);
        TextView tt = new TextView(a); tt.setText(title); tt.setTextSize(22); tt.setTypeface(android.graphics.Typeface.DEFAULT_BOLD); tt.setTextColor(Theme.text); tt.setPadding(dp(2), 0, 0, dp(14)); p.addView(tt);
        ScrollView sv = new ScrollView(a); sv.setVerticalScrollBarEnabled(false); sv.addView(content);
        p.addView(sv, new LinearLayout.LayoutParams(-1, -2, 1));
        LinearLayout row = new LinearLayout(a); row.setOrientation(LinearLayout.HORIZONTAL); row.setPadding(0, dp(16), 0, 0);
        for (Action ac : actions) {
            TextView b = new TextView(a); b.setText(ac.label); b.setTextSize(16); b.setTypeface(android.graphics.Typeface.DEFAULT_BOLD); b.setGravity(Gravity.CENTER);
            int red = Theme.dark ? 0xFFF0645C : 0xFFD9483B;
            b.setTextColor(ac.kind == 1 ? Theme.onAccent : ac.kind == 2 ? red : Theme.text);
            b.setBackground(rect(ac.kind == 1 ? Theme.accent : Theme.fill, dp(24)));
            b.setOnClickListener(v -> close(ac.run));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1); lp.leftMargin = dp(4); lp.rightMargin = dp(4); row.addView(b, lp);
        }
        p.addView(row);
        layer.addView(p, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        host.addView(layer, new FrameLayout.LayoutParams(-1, -1));
        p.post(() -> { p.setTranslationY(p.getHeight()); p.animate().translationY(0).setDuration(320).setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start(); scrim.animate().alpha(1f).setDuration(240).start();
            View f = content instanceof ViewGroup ? firstEdit((ViewGroup) content) : null; if (f != null) { f.requestFocus(); ((android.view.inputmethod.InputMethodManager) a.getSystemService(Activity.INPUT_METHOD_SERVICE)).showSoftInput(f, 0); } });
    }

    private static View firstEdit(ViewGroup g) { for (int i = 0; i < g.getChildCount(); i++) { View c = g.getChildAt(i); if (c instanceof EditText) return c; } return null; }

    void close(Runnable after) {
        if (closing) return; closing = true; if (current == this) current = null;
        View f = a.getCurrentFocus(); if (f != null) ((android.view.inputmethod.InputMethodManager) a.getSystemService(Activity.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(f.getWindowToken(), 0);
        scrim.animate().alpha(0f).setDuration(200).start();
        panel.animate().translationY(panel.getHeight()).setDuration(220).withEndAction(() -> { ((ViewGroup) layer.getParent()).removeView(layer); if (after != null) after.run(); }).start();
    }

    /** Small pill at the bottom that fades out by itself. */
    static void toast(Activity a, String msg) {
        float d = a.getResources().getDisplayMetrics().density;
        ViewGroup host = a.findViewById(android.R.id.content);
        TextView t = new TextView(a); t.setText(msg); t.setTextSize(15); t.setTextColor(Theme.dark ? 0xFF0D0B0A : 0xFFFFFFFF); t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setBackground(rect(Theme.dark ? 0xFFF3EBE3 : 0xFF2B221C, 24 * d)); t.setPadding(Math.round(20 * d), Math.round(12 * d), Math.round(20 * d), Math.round(12 * d)); t.setElevation(20 * d);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); lp.bottomMargin = Math.round(104 * d);
        t.setAlpha(0f); host.addView(t, lp);
        t.animate().alpha(1f).setDuration(180).withEndAction(() -> t.animate().alpha(0f).setStartDelay(2200).setDuration(300).withEndAction(() -> host.removeView(t)).start()).start();
    }
}
