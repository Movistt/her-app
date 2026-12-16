package com.her.nativeapp;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;

/** "Before you start": shown once on the first launch. Terms and privacy are read inside the app. */
final class Welcome extends FrameLayout {
    private static Welcome current;
    private final Activity a; private final float d;

    static boolean needed(Activity a) { return !a.getSharedPreferences("her", 0).getBoolean("termsAccepted", false); }

    static boolean back() {
        Welcome w = current; if (w == null) return false;
        if (w.doc != null) { w.closeDoc(); return true; }
        return true; // can't skip it with Back
    }

    static void show(Activity a) {
        ViewGroup root = a.findViewById(android.R.id.content);
        Welcome w = new Welcome(a); current = w;
        root.addView(w, new FrameLayout.LayoutParams(-1, -1));
    }

    private int dp(float v) { return Math.round(v * d); }
    private View doc;

    private TextView t(String s, int sp, int col, boolean bold) {
        TextView v = new TextView(a); v.setText(s); v.setTextSize(sp); v.setTextColor(col); if (bold) v.setTypeface(Typeface.DEFAULT_BOLD); return v;
    }

    private Welcome(Activity a) {
        super(a); this.a = a; d = a.getResources().getDisplayMetrics().density;
        setBackgroundColor(Theme.bg); setClickable(true);
        LinearLayout col = new LinearLayout(a); col.setOrientation(LinearLayout.VERTICAL); col.setPadding(dp(24), 0, dp(24), dp(20));
        View sp = new View(a); col.addView(sp, new LinearLayout.LayoutParams(-1, 0, 1));
        col.addView(t("Before you start", 28, Theme.text, true));
        TextView intro = t("Everything you add stays on this device. There’s no account, and nothing is sent to us. To use the app, please read and accept the Terms of Use.", 15, Theme.text2, false);
        intro.setLineSpacing(0, 1.15f); intro.setPadding(0, dp(10), 0, dp(20)); col.addView(intro);
        LinearLayout card = new LinearLayout(a); card.setOrientation(LinearLayout.VERTICAL); card.setBackground(Sheet.rect(Theme.surface, dp(16)));
        card.addView(row("Terms of Use", "Version 1.0", Legal.TERMS_TITLE, Legal.TERMS));
        View line = new View(a); line.setBackgroundColor(Theme.sep); LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.5f))); ll.leftMargin = dp(16); card.addView(line, ll);
        card.addView(row("Privacy Policy", "How the app handles your data", Legal.PRIVACY_TITLE, Legal.PRIVACY));
        col.addView(card);
        TextView fine = t("Accepting applies to the Terms of Use. The Privacy Policy is there for you to read; there is no data collection to agree to.", 12, Theme.text3, false);
        fine.setPadding(dp(2), dp(14), dp(2), 0); col.addView(fine);
        View sp2 = new View(a); col.addView(sp2, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView ok = t("I agree and continue", 16, Theme.onAccent, true); ok.setGravity(Gravity.CENTER); ok.setBackground(Sheet.rect(Theme.accent, dp(26)));
        ok.setOnClickListener(v -> accept());
        col.addView(ok, new LinearLayout.LayoutParams(-1, dp(52)));
        addView(col, new FrameLayout.LayoutParams(-1, -1));
        setOnApplyWindowInsetsListener((v, ins) -> { col.setPadding(dp(24), ins.getSystemWindowInsetTop(), dp(24), ins.getSystemWindowInsetBottom() + dp(20)); return ins; });
        setAlpha(0); animate().alpha(1).setDuration(300).start();
    }

    private View row(String title, String sub, String docTitle, String body) {
        LinearLayout r = new LinearLayout(a); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout tx = new LinearLayout(a); tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(t(title, 16, Theme.text, false)); TextView s = t(sub, 12, Theme.text3, false); s.setPadding(0, dp(3), 0, 0); tx.addView(s);
        r.addView(tx, new LinearLayout.LayoutParams(0, -2, 1));
        r.addView(t("›", 22, Theme.text3, false));
        r.setOnClickListener(v -> openDoc(docTitle, body));
        return r;
    }

    private void openDoc(String title, String body) {
        FrameLayout f = new FrameLayout(a); f.setBackgroundColor(Theme.bg); f.setClickable(true);
        LinearLayout col = new LinearLayout(a); col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(a); bar.setGravity(Gravity.CENTER_VERTICAL); bar.setPadding(dp(20), dp(10), dp(8), dp(10));
        bar.addView(t(title, 17, Theme.text, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView done = t("Done", 16, Theme.accent, true); done.setPadding(dp(14), dp(10), dp(14), dp(10)); done.setOnClickListener(v -> closeDoc()); bar.addView(done);
        col.addView(bar);
        ScrollView sv = new ScrollView(a); sv.setOverScrollMode(OVER_SCROLL_NEVER);
        LinearLayout in = new LinearLayout(a); in.setOrientation(LinearLayout.VERTICAL); in.setPadding(dp(24), dp(8), dp(24), dp(40));
        in.addView(t(title, 26, Theme.text, true));
        for (String para : body.split("\n\n")) {
            boolean head = para.startsWith("# ");
            TextView p = t(head ? para.substring(2) : para, head ? 17 : 15, head ? Theme.text : Theme.text2, head);
            p.setLineSpacing(0, 1.18f); p.setPadding(0, head ? dp(22) : dp(8), 0, 0); in.addView(p);
        }
        sv.addView(in); col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        f.addView(col, new FrameLayout.LayoutParams(-1, -1));
        f.setOnApplyWindowInsetsListener((v, ins) -> { col.setPadding(0, ins.getSystemWindowInsetTop(), 0, ins.getSystemWindowInsetBottom()); return ins; });
        addView(f, new FrameLayout.LayoutParams(-1, -1)); doc = f;
        f.setTranslationY(dp(60)); f.setAlpha(0); f.animate().translationY(0).alpha(1).setDuration(240).start();
    }

    private void closeDoc() {
        View f = doc; if (f == null) return; doc = null;
        f.animate().translationY(dp(60)).alpha(0).setDuration(200).withEndAction(() -> removeView(f)).start();
    }

    private void accept() {
        a.getSharedPreferences("her", 0).edit().putBoolean("termsAccepted", true).putLong("termsAt", System.currentTimeMillis()).apply();
        current = null;
        animate().alpha(0).setDuration(260).withEndAction(() -> { if (getParent() != null) ((ViewGroup) getParent()).removeView(this); }).start();
    }
}
