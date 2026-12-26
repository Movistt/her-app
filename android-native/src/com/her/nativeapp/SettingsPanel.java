package com.her.nativeapp;

import android.app.Activity;
import android.graphics.*;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;

/** Settings in Apple style: a full page that grows out of the top right corner. Everything (profile, code, terms) opens as a page inside it. */
final class SettingsPanel extends FrameLayout {
    static SettingsPanel current;
    static boolean reopen;
    private final Activity a; private final Pages pg; private final float d;
    private final FrameLayout panel, stack;
    private final List<View> pages = new ArrayList<>();
    private boolean closing;

    static boolean back() {
        SettingsPanel s = current; if (s == null) return false;
        if (s.pages.size() > 1) s.pop(); else s.close(null);
        return true;
    }

    static void show(Activity a, Pages pg) {
        if (current != null) return;
        ViewGroup root = a.findViewById(android.R.id.content);
        SettingsPanel s = new SettingsPanel(a, pg); current = s;
        root.addView(s, new FrameLayout.LayoutParams(-1, -1));
    }

    private int dp(float v) { return Math.round(v * d); }

    private TextView t(String s, int sp, int col, boolean bold) {
        TextView v = new TextView(a); v.setText(s); v.setTextSize(sp); v.setTextColor(col); if (bold) v.setTypeface(Typeface.DEFAULT_BOLD); return v;
    }

    private SettingsPanel(Activity a, Pages pg) {
        super(a); this.a = a; this.pg = pg; d = a.getResources().getDisplayMetrics().density;
        panel = new FrameLayout(a); panel.setBackgroundColor(Theme.bg); panel.setClickable(true);
        stack = new FrameLayout(a); panel.addView(stack, new FrameLayout.LayoutParams(-1, -1));
        addView(panel, new FrameLayout.LayoutParams(-1, -1));
        setOnApplyWindowInsetsListener((v, ins) -> { panel.setPadding(0, ins.getSystemWindowInsetTop(), 0, ins.getSystemWindowInsetBottom()); return ins; });
        pages.add(mainPage()); stack.addView(pages.get(0), new FrameLayout.LayoutParams(-1, -1));

        // grow out of the top right corner, where the gear sits
        int w = a.getResources().getDisplayMetrics().widthPixels;
        panel.setPivotX(w - dp(32)); panel.setPivotY(dp(36));
        panel.setScaleX(0.08f); panel.setScaleY(0.05f); panel.setAlpha(0);
        panel.animate().scaleX(1).scaleY(1).alpha(1).setDuration(340).setInterpolator(new DecelerateInterpolator(2.4f)).start();
    }

    void close(Runnable after) {
        if (closing) return; closing = true; current = null; hideKeys();
        panel.animate().scaleX(0.08f).scaleY(0.05f).alpha(0).setDuration(240).setInterpolator(new DecelerateInterpolator(1.5f)).withEndAction(() -> {
            if (getParent() != null) ((ViewGroup) getParent()).removeView(this);
            if (after != null) after.run();
        }).start();
    }

    private void hideKeys() {
        View f = a.getCurrentFocus(); if (f != null) ((InputMethodManager) a.getSystemService(Activity.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(f.getWindowToken(), 0);
    }

    // ---- page stack ----
    private void push(View page) {
        View below = pages.get(pages.size() - 1); pages.add(page);
        stack.addView(page, new FrameLayout.LayoutParams(-1, -1));
        int w = getWidth() > 0 ? getWidth() : a.getResources().getDisplayMetrics().widthPixels;
        page.setTranslationX(w);
        page.animate().translationX(0).setDuration(320).setInterpolator(new DecelerateInterpolator(2.2f)).start();
        below.animate().translationX(-w * 0.28f).setDuration(320).setInterpolator(new DecelerateInterpolator(2.2f)).start();
    }

    private void pop() {
        if (pages.size() < 2) return; hideKeys();
        View top = pages.remove(pages.size() - 1), below = pages.get(pages.size() - 1);
        int w = getWidth();
        top.animate().translationX(w).setDuration(260).setInterpolator(new DecelerateInterpolator(1.8f)).withEndAction(() -> stack.removeView(top)).start();
        below.animate().translationX(0).setDuration(260).setInterpolator(new DecelerateInterpolator(1.8f)).start();
    }

    /** A page with a header (back arrow + title, or a large title) and a scrolling body. */
    private LinearLayout shell(String title, boolean sub, LinearLayout body, String actionLabel, Runnable action) {
        LinearLayout col = new LinearLayout(a); col.setOrientation(LinearLayout.VERTICAL); col.setBackgroundColor(Theme.bg); col.setClickable(true);
        LinearLayout bar = new LinearLayout(a); bar.setGravity(Gravity.CENTER_VERTICAL); bar.setPadding(dp(8), dp(6), dp(8), 0);
        if (sub) {
            TextView b = t("‹  Settings", 17, Theme.accent, false); b.setPadding(dp(12), dp(12), dp(12), dp(12)); b.setOnClickListener(v -> pop()); bar.addView(b);
            View sp = new View(a); bar.addView(sp, new LinearLayout.LayoutParams(0, 1, 1));
            if (actionLabel != null) { TextView s = t(actionLabel, 17, Theme.accent, true); s.setPadding(dp(12), dp(12), dp(12), dp(12)); s.setOnClickListener(v -> action.run()); bar.addView(s); }
        } else {
            View sp = new View(a); bar.addView(sp, new LinearLayout.LayoutParams(0, 1, 1));
            TextView x = t("Done", 17, Theme.accent, true); x.setPadding(dp(12), dp(12), dp(12), dp(12)); x.setOnClickListener(v -> close(null)); bar.addView(x);
        }
        col.addView(bar);
        ScrollView sv = new ScrollView(a); sv.setOverScrollMode(OVER_SCROLL_NEVER); sv.setVerticalScrollBarEnabled(false); sv.setFillViewport(false);
        LinearLayout in = new LinearLayout(a); in.setOrientation(LinearLayout.VERTICAL); in.setPadding(dp(18), dp(2), dp(18), dp(28));
        TextView h = t(title, 32, Theme.text, true); h.setPadding(dp(4), 0, 0, dp(10)); in.addView(h);
        in.addView(body);
        sv.addView(in); col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        return col;
    }

    private View mainPage() {
        LinearLayout body = new LinearLayout(a); body.setOrientation(LinearLayout.VERTICAL);
        body.addView(group(
            row(0, 0xFFEE7B69, "Edit profile", null, () -> push(profilePage())),
            row(1, 0xFFE0A030, pg.hasCode() ? "Change wishlist code" : "Set wishlist code", null, () -> push(codePage()))));
        body.addView(header("Appearance"));
        body.addView(appearance());
        body.addView(header("Home Screen"));
        body.addView(group(row(5, 0xFFEE7B69, "Widgets", null, () -> push(widgetsPage()))));
        body.addView(header("Data"));
        body.addView(group(
            row(2, 0xFF3C8DEB, "Check for updates", "Version " + Updater.versionName(a), () -> close(pg::checkUpdate)),
            row(4, 0xFF34A853, "Back up all data", null, () -> close(() -> { if (pg.onExport != null) pg.onExport.run(); })),
            row(3, 0xFF8E6BE0, "Restore from backup", null, () -> close(() -> { if (pg.onImport != null) pg.onImport.run(); }))));
        body.addView(header("About"));
        body.addView(group(
            row(5, 0xFF8A8A8E, "Terms of Use", "Version 1.0", () -> push(docPage(Legal.TERMS_TITLE, Legal.TERMS))),
            row(6, 0xFF8A8A8E, "Privacy Policy", null, () -> push(docPage(Legal.PRIVACY_TITLE, Legal.PRIVACY)))));
        return shell("Settings", false, body, null, null);
    }

    private TextView label(String s) { TextView l = t(s, 13, Theme.text3, false); l.setPadding(dp(6), dp(14), 0, dp(6)); return l; }

    private View profilePage() {
        String[] v = pg.profileValues();
        LinearLayout body = new LinearLayout(a); body.setOrientation(LinearLayout.VERTICAL);
        String[] names = {"Name", "Nickname", "Together since (yyyy-mm-dd)", "Anniversary (yyyy-mm-dd, optional)"};
        EditText[] es = new EditText[4];
        for (int i = 0; i < 4; i++) { body.addView(label(names[i])); es[i] = Sheet.field(a, names[i], v[i], false); body.addView(es[i], new LinearLayout.LayoutParams(-1, -2)); }
        Runnable save = () -> {
            String[] r = new String[4]; for (int i = 0; i < 4; i++) r[i] = es[i].getText().toString().trim();
            pg.saveProfile(r); close(() -> { if (pg.onChanged != null) pg.onChanged.run(); });
        };
        return shell("Profile", true, body, "Save", save);
    }

    private View codePage() {
        String cur = pg.wishCode();
        LinearLayout body = new LinearLayout(a); body.setOrientation(LinearLayout.VERTICAL);
        EditText old = null;
        if (!cur.isEmpty()) { body.addView(label("Current code")); old = Sheet.field(a, "Current code", "", false); body.addView(old, new LinearLayout.LayoutParams(-1, -2)); }
        body.addView(label("New 4-digit code")); EditText nw = Sheet.field(a, "New 4-digit code", "", false); body.addView(nw, new LinearLayout.LayoutParams(-1, -2));
        for (EditText e : old == null ? new EditText[]{nw} : new EditText[]{old, nw}) { e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD); e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4)}); }
        final EditText fo = old;
        Runnable save = () -> {
            if (fo != null && !fo.getText().toString().equals(cur)) { Sheet.toast(a, "Current code isn't right"); return; }
            String n = nw.getText().toString(); if (n.length() != 4) { Sheet.toast(a, "The code needs 4 digits"); return; }
            pg.saveWishCode(n); close(() -> { if (pg.onChanged != null) pg.onChanged.run(); });
        };
        return shell(cur.isEmpty() ? "Set Code" : "Change Code", true, body, "Save", save);
    }

    private View widgetsPage() {
        LinearLayout body = new LinearLayout(a); body.setOrientation(LinearLayout.VERTICAL);
        TextView hint = t("Pick a background and a colour, then add it. Hold a widget on the home screen to resize it.", 14, Theme.text2, false); hint.setPadding(dp(4), 0, dp(4), 0); body.addView(hint);
        for (int i = 0; i < Widgets.NAMES.length; i++) {
            final int type = i;
            body.addView(header(Widgets.NAMES[i]));
            body.addView(Widgets.chooser(a, type, Widgets.design(a, -1, type), k -> Widgets.setTypeDesign(a, type, k)));
            TextView add = t("Add to Home Screen", 16, Theme.onAccent, true); add.setGravity(Gravity.CENTER); add.setBackground(Sheet.rect(Theme.accent, dp(22)));
            add.setOnClickListener(v -> { if (!Widgets.pin(a, type)) Sheet.toast(a, "Hold your home screen and choose Widgets › HER"); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(46)); lp.topMargin = dp(12); body.addView(add, lp);
        }
        return shell("Widgets", true, body, null, null);
    }

    private View docPage(String title, String text) {
        LinearLayout body = new LinearLayout(a); body.setOrientation(LinearLayout.VERTICAL);
        for (String para : text.split("\n\n")) {
            boolean head = para.startsWith("# ");
            TextView p = t(head ? para.substring(2) : para, head ? 17 : 15, head ? Theme.text : Theme.text2, head);
            p.setLineSpacing(0, 1.18f); p.setPadding(dp(4), head ? dp(22) : dp(8), dp(4), 0); body.addView(p);
        }
        return shell(title, true, body, null, null);
    }

    // ---- building blocks ----
    private TextView header(String s) {
        TextView h = t(s.toUpperCase(java.util.Locale.ROOT), 12, Theme.text3, false); h.setLetterSpacing(0.04f); h.setPadding(dp(10), dp(22), 0, dp(7)); return h;
    }

    private LinearLayout group(View... rows) {
        LinearLayout g = new LinearLayout(a); g.setOrientation(LinearLayout.VERTICAL);
        g.setBackground(Sheet.rect(Theme.surface, dp(14))); g.setClipToOutline(true);
        for (int i = 0; i < rows.length; i++) {
            if (i > 0) { View l = new View(a); l.setBackgroundColor(Theme.sep); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.5f))); lp.leftMargin = dp(56); g.addView(l, lp); }
            g.addView(rows[i]);
        }
        return g;
    }

    private View row(int icon, int color, String title, String value, Runnable tap) {
        LinearLayout r = new LinearLayout(a); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(dp(12), dp(10), dp(14), dp(10));
        Icon ic = new Icon(a, icon, 0xFFFFFFFF); ic.setBackground(Sheet.rect(color, dp(8)));
        r.addView(ic, new LinearLayout.LayoutParams(dp(30), dp(30)));
        TextView tt = t(title, 16, Theme.text, false); tt.setPadding(dp(12), 0, 0, 0);
        r.addView(tt, new LinearLayout.LayoutParams(0, -2, 1));
        if (value != null) r.addView(t(value, 14, Theme.text3, false));
        TextView ch = t("›", 22, Theme.text3, false); ch.setPadding(dp(8), 0, 0, 0); r.addView(ch);
        r.setMinimumHeight(dp(50));
        r.setOnClickListener(v -> tap.run());
        return r;
    }

    private View appearance() {
        final String cur = Theme.appearance(a);
        LinearLayout box = new LinearLayout(a); box.setPadding(dp(6), dp(6), dp(6), dp(6)); box.setBackground(Sheet.rect(Theme.surface, dp(14)));
        final String[][] opts = {{"auto", "Auto"}, {"light", "Light"}, {"dark", "Dark"}};
        final int[] kinds = {7, 8, 9};
        for (int i = 0; i < 3; i++) {
            final String key = opts[i][0]; boolean on = key.equals(cur);
            LinearLayout tile = new LinearLayout(a); tile.setOrientation(LinearLayout.VERTICAL); tile.setGravity(Gravity.CENTER);
            tile.setBackground(Sheet.rect(on ? Theme.accent : Theme.fill, dp(11)));
            tile.addView(new Icon(a, kinds[i], on ? Theme.onAccent : Theme.text2), new LinearLayout.LayoutParams(dp(26), dp(26)));
            TextView lb = t(opts[i][1], 14, on ? Theme.onAccent : Theme.text2, false); lb.setPadding(0, dp(6), 0, 0); tile.addView(lb);
            tile.setOnClickListener(v -> {
                if (key.equals(Theme.appearance(a))) return;
                a.getSharedPreferences("her", 0).edit().putString("appearance", key).apply();
                reopen = true; current = null;
                if (pg.onChanged != null) pg.onChanged.run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(76), 1); lp.setMargins(dp(3), 0, dp(3), 0); box.addView(tile, lp);
        }
        return box;
    }

    // ---- line icons drawn by hand ----
    private final class Icon extends View {
        final int kind, col; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Icon(Activity c, int kind, int col) { super(c); this.kind = kind; this.col = col; }
        @Override protected void onDraw(Canvas c) {
            float s = Math.min(getWidth(), getHeight());
            c.save(); c.translate((getWidth() - s) / 2f, (getHeight() - s) / 2f);
            p.setColor(col); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(s * 0.07f); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
            switch (kind) {
                case 0: c.drawCircle(s * .5f, s * .37f, s * .13f, p); c.drawArc(new RectF(s * .27f, s * .56f, s * .73f, s * 1.0f), 180, 180, false, p); break;
                case 1: c.drawCircle(s * .36f, s * .5f, s * .13f, p); c.drawLine(s * .49f, s * .5f, s * .8f, s * .5f, p); c.drawLine(s * .68f, s * .5f, s * .68f, s * .62f, p); c.drawLine(s * .78f, s * .5f, s * .78f, s * .6f, p); break;
                case 2: { RectF o = new RectF(s * .25f, s * .25f, s * .75f, s * .75f); c.drawArc(o, -60, 290, false, p);
                    double an = Math.toRadians(-60); float ex = s * .5f + s * .25f * (float) Math.cos(an), ey = s * .5f + s * .25f * (float) Math.sin(an);
                    c.drawLine(ex, ey, ex + s * .02f, ey - s * .13f, p); c.drawLine(ex, ey, ex + s * .13f, ey + s * .03f, p); break; }
                case 3: c.drawLine(s * .5f, s * .2f, s * .5f, s * .62f, p); c.drawLine(s * .35f, s * .48f, s * .5f, s * .63f, p); c.drawLine(s * .65f, s * .48f, s * .5f, s * .63f, p); c.drawLine(s * .27f, s * .78f, s * .73f, s * .78f, p); break;
                case 4: c.drawLine(s * .5f, s * .8f, s * .5f, s * .38f, p); c.drawLine(s * .35f, s * .52f, s * .5f, s * .37f, p); c.drawLine(s * .65f, s * .52f, s * .5f, s * .37f, p); c.drawLine(s * .27f, s * .22f, s * .73f, s * .22f, p); break;
                case 5: c.drawRoundRect(new RectF(s * .29f, s * .2f, s * .71f, s * .8f), s * .06f, s * .06f, p); c.drawLine(s * .39f, s * .42f, s * .61f, s * .42f, p); c.drawLine(s * .39f, s * .55f, s * .61f, s * .55f, p); c.drawLine(s * .39f, s * .68f, s * .53f, s * .68f, p); break;
                case 6: { Path g = new Path(); g.moveTo(s * .5f, s * .2f); g.lineTo(s * .74f, s * .3f); g.lineTo(s * .74f, s * .53f); g.quadTo(s * .72f, s * .7f, s * .5f, s * .8f); g.quadTo(s * .28f, s * .7f, s * .26f, s * .53f); g.lineTo(s * .26f, s * .3f); g.close(); c.drawPath(g, p); break; }
                case 7: c.drawRoundRect(new RectF(s * .3f, s * .08f, s * .7f, s * .92f), s * .1f, s * .1f, p); c.drawLine(s * .44f, s * .78f, s * .56f, s * .78f, p); break;
                case 8: c.drawCircle(s * .5f, s * .5f, s * .17f, p); for (int i = 0; i < 8; i++) { double an = Math.toRadians(i * 45); c.drawLine(s * .5f + s * .28f * (float) Math.cos(an), s * .5f + s * .28f * (float) Math.sin(an), s * .5f + s * .4f * (float) Math.cos(an), s * .5f + s * .4f * (float) Math.sin(an), p); } break;
                case 9: { Path o = new Path(); o.addCircle(s * .5f, s * .5f, s * .36f, Path.Direction.CW); Path i = new Path(); i.addCircle(s * .66f, s * .36f, s * .3f, Path.Direction.CW); o.op(i, Path.Op.DIFFERENCE); c.drawPath(o, p); break; }
            }
            c.restore();
        }
    }
}
