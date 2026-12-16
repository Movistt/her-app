package com.her.nativeapp;

import android.app.Activity;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;

/** Settings in Apple style: a panel that grows out of the top right corner, grouped rows, own document viewer. */
final class SettingsPanel extends FrameLayout {
    static SettingsPanel current;
    static boolean reopen;
    private final Activity a; private final Pages pg; private final float d;
    private final View scrim; private final LinearLayout panel; private View doc; private boolean closing;
    private int topInset;

    static boolean back() {
        SettingsPanel s = current; if (s == null) return false;
        if (s.doc != null) s.closeDoc(); else s.close(null);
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
        scrim = new View(a); scrim.setBackgroundColor(0x66000000); scrim.setAlpha(0); scrim.setOnClickListener(v -> close(null));
        addView(scrim, new FrameLayout.LayoutParams(-1, -1));

        panel = new LinearLayout(a); panel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable pb = new GradientDrawable(); pb.setColor(Theme.dark ? 0xFF161210 : 0xFFF3EDE5); pb.setCornerRadius(dp(26));
        panel.setBackground(pb); panel.setElevation(dp(18)); panel.setClipToOutline(true);
        panel.setClickable(true);

        LinearLayout head = new LinearLayout(a); head.setGravity(Gravity.CENTER_VERTICAL); head.setPadding(dp(20), dp(14), dp(8), dp(4));
        head.addView(t("Settings", 20, Theme.text, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView x = t("Done", 16, Theme.accent, true); x.setPadding(dp(12), dp(10), dp(12), dp(10)); x.setOnClickListener(v -> close(null)); head.addView(x);
        panel.addView(head);

        ScrollView sv = new ScrollView(a); sv.setOverScrollMode(OVER_SCROLL_NEVER); sv.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(a); body.setOrientation(LinearLayout.VERTICAL); body.setPadding(dp(14), dp(4), dp(14), dp(16));

        body.addView(group(
            row(0, 0xFFEE7B69, "Edit profile", null, () -> close(pg::profileForm)),
            row(1, 0xFFE0A030, pg.hasCode() ? "Change wishlist code" : "Set wishlist code", null, () -> close(pg::codeSheet))));

        body.addView(header("Appearance"));
        body.addView(appearance());

        body.addView(header("Data"));
        body.addView(group(
            row(2, 0xFF3C8DEB, "Check for updates", "Version " + Updater.versionName(a), () -> close(pg::checkUpdate)),
            row(4, 0xFF34A853, "Back up all data", null, () -> close(() -> { if (pg.onExport != null) pg.onExport.run(); })),
            row(3, 0xFF8E6BE0, "Restore from backup", null, () -> close(() -> { if (pg.onImport != null) pg.onImport.run(); }))));

        body.addView(header("About"));
        body.addView(group(
            row(5, 0xFF8A8A8E, "Terms of Use", "Version 1.0", () -> openDoc(Legal.TERMS_TITLE, Legal.TERMS)),
            row(6, 0xFF8A8A8E, "Privacy Policy", null, () -> openDoc(Legal.PRIVACY_TITLE, Legal.PRIVACY))));

        sv.addView(body);
        panel.addView(sv, new LinearLayout.LayoutParams(-1, -2));

        int sw = a.getResources().getDisplayMetrics().widthPixels, sh = a.getResources().getDisplayMetrics().heightPixels;
        int w = Math.min(sw - dp(24), dp(350));
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(w, -2, Gravity.TOP | Gravity.END);
        pl.rightMargin = dp(12); pl.topMargin = dp(8);
        addView(panel, pl);
        final int maxH = (int) (sh * 0.82f);
        sv.getViewTreeObserver().addOnGlobalLayoutListener(() -> { // cap the height, the content scrolls
            int allowed = maxH - head.getHeight() - topInset;
            if (sv.getHeight() > allowed && allowed > 0) { ViewGroup.LayoutParams lp = sv.getLayoutParams(); lp.height = allowed; sv.setLayoutParams(lp); }
        });
        setOnApplyWindowInsetsListener((v, ins) -> { topInset = ins.getSystemWindowInsetTop(); FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) panel.getLayoutParams(); p.topMargin = topInset + dp(8); panel.setLayoutParams(p); return ins; });

        // grow out of the top right corner, where the gear sits
        panel.setPivotX(w); panel.setPivotY(0);
        panel.setScaleX(0.12f); panel.setScaleY(0.06f); panel.setAlpha(0);
        panel.animate().scaleX(1).scaleY(1).alpha(1).setDuration(300).setInterpolator(new DecelerateInterpolator(2.2f)).start();
        scrim.animate().alpha(1).setDuration(260).start();
    }

    void close(Runnable after) {
        if (closing) return; closing = true; current = null;
        panel.setPivotX(panel.getWidth()); panel.setPivotY(0);
        panel.animate().scaleX(0.12f).scaleY(0.06f).alpha(0).setDuration(210).setInterpolator(new DecelerateInterpolator(1.4f)).start();
        scrim.animate().alpha(0).setDuration(210).withEndAction(() -> {
            if (getParent() != null) ((ViewGroup) getParent()).removeView(this);
            if (after != null) after.run();
        }).start();
    }

    private TextView header(String s) {
        TextView h = t(s.toUpperCase(java.util.Locale.ROOT), 12, Theme.text3, false); h.setLetterSpacing(0.04f); h.setPadding(dp(10), dp(18), 0, dp(7)); return h;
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
        LinearLayout r = new LinearLayout(a); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(dp(12), dp(9), dp(14), dp(9));
        Icon ic = new Icon(a, icon, 0xFFFFFFFF, false); ic.setBackground(Sheet.rect(color, dp(8)));
        r.addView(ic, new LinearLayout.LayoutParams(dp(30), dp(30)));
        TextView tt = t(title, 16, Theme.text, false); tt.setPadding(dp(12), 0, 0, 0);
        r.addView(tt, new LinearLayout.LayoutParams(0, -2, 1));
        if (value != null) r.addView(t(value, 14, Theme.text3, false));
        TextView ch = t("›", 22, Theme.text3, false); ch.setPadding(dp(8), 0, 0, 0); r.addView(ch);
        r.setMinimumHeight(dp(48));
        r.setOnClickListener(v -> tap.run());
        return r;
    }

    private View appearance() {
        final String[] sel = {Theme.appearance(a)};
        LinearLayout box = new LinearLayout(a); box.setPadding(dp(6), dp(6), dp(6), dp(6)); box.setBackground(Sheet.rect(Theme.surface, dp(14)));
        final String[][] opts = {{"auto", "Auto"}, {"light", "Light"}, {"dark", "Dark"}};
        final int[] kinds = {7, 8, 9};
        for (int i = 0; i < 3; i++) {
            final String key = opts[i][0]; boolean on = key.equals(sel[0]);
            LinearLayout tile = new LinearLayout(a); tile.setOrientation(LinearLayout.VERTICAL); tile.setGravity(Gravity.CENTER);
            tile.setBackground(Sheet.rect(on ? Theme.accent : Theme.fill, dp(11)));
            tile.addView(new Icon(a, kinds[i], on ? Theme.onAccent : Theme.text2, true), new LinearLayout.LayoutParams(dp(26), dp(26)));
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

    // ---- document viewer (terms, privacy) ----
    private void openDoc(String title, String bodyText) {
        if (doc != null) return;
        FrameLayout f = new FrameLayout(a); f.setBackgroundColor(Theme.bg); f.setClickable(true);
        LinearLayout col = new LinearLayout(a); col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(a); bar.setGravity(Gravity.CENTER_VERTICAL); bar.setPadding(dp(20), dp(10), dp(8), dp(10));
        bar.addView(t(title, 17, Theme.text, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView done = t("Done", 16, Theme.accent, true); done.setPadding(dp(14), dp(10), dp(14), dp(10)); done.setOnClickListener(v -> closeDoc()); bar.addView(done);
        col.addView(bar);
        ScrollView sv = new ScrollView(a); sv.setOverScrollMode(OVER_SCROLL_NEVER);
        LinearLayout in = new LinearLayout(a); in.setOrientation(LinearLayout.VERTICAL); in.setPadding(dp(24), dp(8), dp(24), dp(40));
        in.addView(t(title, 26, Theme.text, true));
        for (String para : bodyText.split("\n\n")) {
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

    // ---- line icons drawn by hand ----
    private final class Icon extends View {
        final int kind, col; final boolean bare; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Icon(Activity c, int kind, int col, boolean bare) { super(c); this.kind = kind; this.col = col; this.bare = bare; }
        @Override protected void onDraw(Canvas c) {
            float s = Math.min(getWidth(), getHeight()); float pad = bare ? 0 : 0;
            c.save(); c.translate((getWidth() - s) / 2f, (getHeight() - s) / 2f);
            p.setColor(col); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(s * (bare ? 0.075f : 0.07f)); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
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
