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
        Sheet s = new Sheet(a); current = s; s.buildSheet(title, content, actions);
    }

    private static int red() { return Theme.dark ? 0xFFF0645C : 0xFFD9483B; }
    private static int fieldBg() { return Theme.dark ? 0xFF1F1B19 : 0xFFFFFFFF; }

    /** iOS-style action sheet: a group of options and a separate Cancel card. */
    private void buildActions(String header, String sub, String[] items, int[] kinds, Pick p) {
        ViewGroup host = a.findViewById(android.R.id.content);
        layer = new FrameLayout(a); layer.setClickable(true);
        scrim = new View(a); scrim.setBackgroundColor(0x66281c12); scrim.setAlpha(0f); scrim.setOnClickListener(v -> close(null));
        layer.addView(scrim, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout box = new LinearLayout(a); box.setOrientation(LinearLayout.VERTICAL); panel = box; box.setPadding(dp(8), 0, dp(8), dp(10));
        LinearLayout grp = new LinearLayout(a); grp.setOrientation(LinearLayout.VERTICAL); grp.setBackground(rect(Theme.dark ? 0xFF262120 : 0xFFF7F2EB, dp(18))); grp.setClipToOutline(true); grp.setElevation(dp(6));
        if (header != null) {
            LinearLayout h = new LinearLayout(a); h.setOrientation(LinearLayout.VERTICAL); h.setPadding(dp(20), dp(14), dp(20), dp(14));
            TextView t = new TextView(a); t.setText(header); t.setTextSize(13); t.setTextColor(Theme.text2); t.setGravity(Gravity.CENTER); if (sub != null) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD); h.addView(t);
            if (sub != null) { TextView s2 = new TextView(a); s2.setText(sub); s2.setTextSize(13); s2.setTextColor(Theme.text2); s2.setGravity(Gravity.CENTER); h.addView(s2); }
            grp.addView(h);
        }
        for (int i = 0; i < items.length; i++) {
            int idx = i;
            if (header != null || i > 0) { View sp = new View(a); sp.setBackgroundColor(Theme.sep); grp.addView(sp, new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.5f)))); }
            grp.addView(actionBtn(items[i], kinds[i] == 2 ? red() : Theme.text, false, v -> close(() -> p.on(idx))), new LinearLayout.LayoutParams(-1, dp(57)));
        }
        box.addView(grp);
        TextView cancel = actionBtn("Cancel", Theme.text, true, v -> close(null)); cancel.setBackground(rect(Theme.dark ? 0xFF262120 : 0xFFF7F2EB, dp(18))); cancel.setElevation(dp(6));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, dp(57)); cl.topMargin = dp(8); box.addView(cancel, cl);
        FrameLayout.LayoutParams fl = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); fl.width = Math.min(a.getResources().getDisplayMetrics().widthPixels, dp(536));
        layer.addView(box, fl); host.addView(layer, new FrameLayout.LayoutParams(-1, -1));
        box.post(() -> { box.setTranslationY(box.getHeight() + dp(40)); box.animate().translationY(0).setDuration(400).setInterpolator(new android.view.animation.DecelerateInterpolator(2.2f)).start(); scrim.animate().alpha(1f).setDuration(300).start(); });
    }

    private TextView actionBtn(String label, int color, boolean bold, View.OnClickListener l) {
        TextView b = new TextView(a); b.setText(label); b.setTextSize(18); b.setTextColor(color); b.setGravity(Gravity.CENTER); if (bold) b.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        b.setOnClickListener(l); return b;
    }

    /** A list of choices. */
    static void list(Activity a, String title, String[] items, Pick p) {
        dismissCurrent(); Sheet s = new Sheet(a); current = s; s.buildActions(title, null, items, new int[items.length], p);
    }

    static void confirm(Activity a, String msg, String yes, Runnable run) {
        dismissCurrent(); Sheet s = new Sheet(a); current = s; s.buildActions("Are you sure?", msg, new String[]{yes}, new int[]{2}, i -> run.run());
    }

    private static void regroup(Activity a, LinearLayout box, float d) {
        java.util.List<View> kids = new java.util.ArrayList<>(); for (int i = 0; i < box.getChildCount(); i++) kids.add(box.getChildAt(i));
        java.util.List<ViewGroup.LayoutParams> lps = new java.util.ArrayList<>(); for (View k : kids) lps.add(k.getLayoutParams());
        box.removeAllViews(); LinearLayout group = null;
        for (int i = 0; i < kids.size(); i++) {
            View k = kids.get(i);
            if (k instanceof EditText) {
                EditText e = (EditText) k;
                if (group == null) {
                    group = new LinearLayout(a); group.setOrientation(LinearLayout.VERTICAL); group.setBackground(rect(fieldBg(), 16 * d)); group.setClipToOutline(true);
                    LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-1, -2); gl.bottomMargin = Math.round(22 * d); box.addView(group, gl);
                } else { View sp = new View(a); sp.setBackgroundColor(Theme.sep); LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, Math.max(1, Math.round(0.5f * d))); sl.leftMargin = Math.round(16 * d); group.addView(sp, sl); }
                LinearLayout f = new LinearLayout(a); f.setOrientation(LinearLayout.VERTICAL); f.setPadding(Math.round(16 * d), Math.round(11 * d), Math.round(16 * d), Math.round(13 * d));
                CharSequence lab = e.getHint(); TextView lt = new TextView(a); lt.setText(lab); lt.setTextSize(13); lt.setTextColor(Theme.text3); lt.setPadding(0, 0, 0, Math.round(4 * d)); f.addView(lt);
                e.setHint(null); e.setBackground(null); e.setPadding(0, 0, 0, 0); e.setTextSize(17); if (e.getMinLines() > 1) e.setMinLines(3);
                f.addView(e, new LinearLayout.LayoutParams(-1, -2)); f.setOnClickListener(v -> { e.requestFocus(); }); group.addView(f);
            } else { group = null; box.addView(k, lps.get(i) == null ? new LinearLayout.LayoutParams(-1, -2) : lps.get(i)); }
        }
    }

    private void buildSheet(String title, View content, Action[] actions) {
        ViewGroup host = a.findViewById(android.R.id.content);
        if (content instanceof LinearLayout && ((LinearLayout) content).getOrientation() == LinearLayout.VERTICAL) regroup(a, (LinearLayout) content, d);
        else if (content instanceof TextView) { TextView t = (TextView) content; t.setPadding(dp(6), dp(4), dp(6), dp(4)); }
        layer = new FrameLayout(a); layer.setClickable(true);
        scrim = new View(a); scrim.setBackgroundColor(0x66281c12); scrim.setAlpha(0f); scrim.setOnClickListener(v -> close(null));
        layer.addView(scrim, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout p = new LinearLayout(a); p.setOrientation(LinearLayout.VERTICAL); panel = p;
        GradientDrawable bg = new GradientDrawable(); bg.setColor(Theme.dark ? 0xFF141110 : 0xFFFBF6EF); bg.setCornerRadii(new float[]{dp(22), dp(22), dp(22), dp(22), 0, 0, 0, 0}); p.setBackground(bg);
        p.setClickable(true); p.setElevation(dp(16));
        // header: Cancel | Title | Save
        FrameLayout head = new FrameLayout(a); head.setPadding(dp(8), dp(6), dp(8), 0);
        View grab = new View(a); grab.setBackground(rect(Theme.fill, dp(3))); FrameLayout.LayoutParams gl = new FrameLayout.LayoutParams(dp(36), dp(5), Gravity.TOP | Gravity.CENTER_HORIZONTAL); gl.topMargin = -dp(0); head.addView(grab, gl);
        TextView tt = new TextView(a); tt.setText(title); tt.setTextSize(17); tt.setTypeface(android.graphics.Typeface.DEFAULT_BOLD); tt.setTextColor(Theme.text); head.addView(tt, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        Action left = null, right = null; java.util.List<Action> destructive = new java.util.ArrayList<>();
        for (Action ac : actions) { if (ac.kind == 2) destructive.add(ac); else if (ac.kind == 1 && right == null) right = ac; else if (left == null) left = ac; }
        if (left != null) head.addView(headBtn(left, false), new FrameLayout.LayoutParams(-2, dp(44), Gravity.START | Gravity.CENTER_VERTICAL));
        if (right != null) head.addView(headBtn(right, true), new FrameLayout.LayoutParams(-2, dp(44), Gravity.END | Gravity.CENTER_VERTICAL));
        p.addView(head, new LinearLayout.LayoutParams(-1, dp(60)));
        LinearLayout body = new LinearLayout(a); body.setOrientation(LinearLayout.VERTICAL); body.setPadding(dp(16), dp(10), dp(16), dp(40));
        body.addView(content, new LinearLayout.LayoutParams(-1, -2));
        for (Action ac : destructive) {
            TextView b = new TextView(a); b.setText(ac.label); b.setTextSize(17); b.setTextColor(red()); b.setGravity(Gravity.CENTER); b.setBackground(rect(fieldBg(), dp(16)));
            b.setOnClickListener(v -> close(ac.run)); LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, dp(52)); bl.topMargin = dp(12); body.addView(b, bl);
        }
        ScrollView sv = new ScrollView(a); sv.setVerticalScrollBarEnabled(false); sv.setFillViewport(false); sv.addView(body);
        p.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        int sb = 0; int rid = a.getResources().getIdentifier("status_bar_height", "dimen", "android"); if (rid > 0) sb = a.getResources().getDimensionPixelSize(rid);
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(-1, -1, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); pl.topMargin = Math.max(sb, dp(12)) + dp(10); pl.width = Math.min(a.getResources().getDisplayMetrics().widthPixels, dp(540));
        layer.addView(p, pl); host.addView(layer, new FrameLayout.LayoutParams(-1, -1));
        p.post(() -> { p.setTranslationY(p.getHeight()); p.animate().translationY(0).setDuration(440).setInterpolator(new android.view.animation.DecelerateInterpolator(2.2f)).start(); scrim.animate().alpha(1f).setDuration(300).start();
            View f = firstEdit(content); if (f != null) { f.requestFocus(); ((android.view.inputmethod.InputMethodManager) a.getSystemService(Activity.INPUT_METHOD_SERVICE)).showSoftInput(f, 0); } });
    }

    private TextView headBtn(Action ac, boolean strong) {
        TextView b = new TextView(a); b.setText(ac.label); b.setTextSize(17); b.setTextColor(Theme.accent); b.setGravity(Gravity.CENTER); b.setPadding(dp(8), 0, dp(8), 0);
        if (strong) b.setTypeface(android.graphics.Typeface.DEFAULT_BOLD); b.setOnClickListener(v -> close(ac.run)); return b;
    }

    private static View firstEdit(View v) {
        if (v instanceof EditText) return v;
        if (v instanceof ViewGroup) { ViewGroup g = (ViewGroup) v; for (int i = 0; i < g.getChildCount(); i++) { View r = firstEdit(g.getChildAt(i)); if (r != null) return r; } }
        return null;
    }

    void close(Runnable after) {
        if (closing) return; closing = true; if (current == this) current = null;
        View f = a.getCurrentFocus(); if (f != null) ((android.view.inputmethod.InputMethodManager) a.getSystemService(Activity.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(f.getWindowToken(), 0);
        scrim.animate().alpha(0f).setDuration(220).start();
        panel.animate().translationY(panel.getHeight() + dp(40)).setDuration(260).withEndAction(() -> { if (layer.getParent() != null) ((ViewGroup) layer.getParent()).removeView(layer); if (after != null) after.run(); }).start();
    }

    /** Small pill at the bottom that fades out by itself. */
    static void toast(Activity a, String msg) {
        float d = a.getResources().getDisplayMetrics().density;
        ViewGroup host = a.findViewById(android.R.id.content);
        TextView t = new TextView(a); t.setText(msg); t.setTextSize(14); t.setTextColor(Theme.bg); t.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        t.setBackground(rect(Theme.text, 22 * d)); t.setPadding(Math.round(18 * d), Math.round(11 * d), Math.round(18 * d), Math.round(11 * d)); t.setElevation(20 * d);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); lp.bottomMargin = Math.round(104 * d);
        t.setAlpha(0f); host.addView(t, lp);
        t.animate().alpha(1f).setDuration(200).withEndAction(() -> t.animate().alpha(0f).setStartDelay(2200).setDuration(300).withEndAction(() -> host.removeView(t)).start()).start();
    }
}
