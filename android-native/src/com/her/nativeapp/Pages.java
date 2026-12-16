package com.her.nativeapp;

import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.File;
import java.util.concurrent.*;

/** The five pages, built from native views. */
final class Pages {
    private final Activity a; private final Store store; private final float d;
    private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(24 * 1024 * 1024) { @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); } };
    private final ExecutorService pool = Executors.newFixedThreadPool(2);
    private final Handler ui = new Handler(Looper.getMainLooper());
    Runnable onImport, onExport; Runnable onChanged;

    Pages(Activity a, Store s) { this.a = a; this.store = s; d = a.getResources().getDisplayMetrics().density; }

    int dp(float v) { return Math.round(v * d); }

    // ---------- building blocks ----------
    interface Picker { void pick(java.util.function.Consumer<android.net.Uri> cb); }
    Picker picker;
    HomeView homeView;

    private LinearLayout scaffold(String title, ScrollView[] out) { return scaffold(title, out, null); }

    /** Editing form: one text field per label; save gets the values; delete (optional) is confirmed first. */
    private void form(String title, String[] labels, String[] values, boolean[] multi, java.util.function.Consumer<String[]> save, Runnable delete) {
        LinearLayout box = new LinearLayout(a); box.setOrientation(LinearLayout.VERTICAL);
        EditText[] et = new EditText[labels.length];
        for (int i = 0; i < labels.length; i++) {
            et[i] = Sheet.field(a, labels[i], values == null ? "" : values[i], multi != null && multi[i]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(10); box.addView(et[i], lp);
        }
        java.util.List<Sheet.Action> acts = new java.util.ArrayList<>();
        acts.add(new Sheet.Action("Cancel", 0, null));
        if (delete != null) acts.add(new Sheet.Action("Delete", 2, () -> Sheet.confirm(a, "This can't be undone.", "Delete", () -> { delete.run(); store.save(); if (onChanged != null) onChanged.run(); })));
        acts.add(new Sheet.Action("Save", 1, () -> { String[] r = new String[et.length]; for (int i = 0; i < r.length; i++) r[i] = et[i].getText().toString().trim(); save.accept(r); store.save(); if (onChanged != null) onChanged.run(); }));
        Sheet.open(a, title, box, acts.toArray(new Sheet.Action[0]));
    }

    private static void put(JSONObject o, String k, Object v) { try { o.put(k, v); } catch (JSONException ignored) {} }
    private static String today() { return new java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.GERMANY).format(new java.util.Date()); }

    private LinearLayout scaffold(String title, ScrollView[] out, Runnable add) {
        ScrollView sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(false); sv.setOverScrollMode(View.OVER_SCROLL_NEVER); sv.setBackgroundColor(Theme.bg);
        LinearLayout col = new LinearLayout(a); col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(12), dp(20), dp(120));
        sv.addView(col, new ViewGroup.LayoutParams(-1, -2));
        LinearLayout head = new LinearLayout(a); head.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = text(title, 34, Theme.text, true); t.setPadding(0, dp(6), 0, dp(14)); head.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        if (add != null) { TextView b = text("+", 26, Theme.onAccent, true); b.setGravity(Gravity.CENTER); b.setBackground(card(Theme.accent, 20)); b.setOnClickListener(v -> add.run()); head.addView(b, new LinearLayout.LayoutParams(dp(40), dp(40))); }
        col.addView(head);
        out[0] = sv;
        return col;
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(a); t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        t.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        return t;
    }

    private GradientDrawable card(int color, float r) { GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(r)); return g; }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(a); r.setOrientation(LinearLayout.HORIZONTAL); r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackground(card(Theme.surface, 18)); r.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(10); r.setLayoutParams(lp);
        r.setElevation(dp(1));
        return r;
    }

    void image(ImageView v, JSONObject image, int px) {
        File f = store.imageFile(image);
        if (f == null) return;
        String key = f.getName() + "@" + px;
        Bitmap b = cache.get(key);
        v.setTag(key);
        if (b != null) { v.setImageBitmap(b); return; }
        v.setImageDrawable(null);
        pool.execute(() -> {
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o);
            int s = 1; while (o.outWidth / (s * 2) >= px) s *= 2;
            o.inJustDecodeBounds = false; o.inSampleSize = s; o.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap bm = BitmapFactory.decodeFile(f.getPath(), o);
            if (bm == null) return;
            cache.put(key, bm);
            ui.post(() -> { if (key.equals(v.getTag())) v.setImageBitmap(bm); });
        });
    }

    private ImageView rounded(float r) {
        ImageView v = new ImageView(a); v.setScaleType(ImageView.ScaleType.CENTER_CROP); v.setBackgroundColor(Theme.surface2);
        v.setOutlineProvider(new ViewOutlineProvider() { @Override public void getOutline(View vv, Outline o) { o.setRoundRect(0, 0, vv.getWidth(), vv.getHeight(), dp(r)); } });
        v.setClipToOutline(true);
        return v;
    }

    // ---------- pages ----------
    View home() {
        JSONObject p = store.profile();
        String name = p.optString("name", ""), nick = p.optString("nickname", ""), start = p.optString("startDate", "");
        java.time.LocalDate st = parseDate(start), today = java.time.LocalDate.now();
        boolean empty = store.empty();

        LinearLayout col = new LinearLayout(a); col.setOrientation(LinearLayout.VERTICAL); col.setGravity(Gravity.CENTER_HORIZONTAL); col.setClipChildren(false); col.setPadding(dp(32), 0, dp(32), 0);

        FrameLayout slot = new FrameLayout(a); slot.setClipChildren(false);
        col.addView(slot, new LinearLayout.LayoutParams(dp(196), dp(196)));
        FrameLayout photo = new FrameLayout(a);
        final JSONObject ph = p.optJSONObject("photo");
        ImageView iv = new ImageView(a) {
            @Override public void setImageBitmap(Bitmap bm) {
                super.setImageBitmap(bm);
                if (bm == null || ph == null) return;
                float vw = dp(116), z = Math.max(1f, (float) ph.optDouble("cz", 1)), bs = Math.max(vw / bm.getWidth(), vw / bm.getHeight()) * z;
                float cx = (float) ph.optDouble("fx", .5) * bm.getWidth(), cy = (float) ph.optDouble("fy", .5) * bm.getHeight();
                float hw = vw / 2 / bs, mx = Math.max(hw, Math.min(bm.getWidth() - hw, cx)), my = Math.max(hw, Math.min(bm.getHeight() - hw, cy));
                android.graphics.Matrix m = new android.graphics.Matrix(); m.postScale(bs, bs); m.postTranslate(vw / 2 - mx * bs, vw / 2 - my * bs); setImageMatrix(m);
            }
        };
        iv.setScaleType(ImageView.ScaleType.MATRIX); iv.setBackgroundColor(Theme.surface2);
        iv.setOutlineProvider(new ViewOutlineProvider() { @Override public void getOutline(View vv, Outline o) { o.setRoundRect(0, 0, vv.getWidth(), vv.getHeight(), dp(58)); } });
        iv.setClipToOutline(true);
        iv.setBackground(card(Theme.dark ? 0x29E8735F : 0x21E5705E, 58));
        photo.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        if (ph != null) image(iv, ph, dp(480));
        else { TextView ini = text(name.isEmpty() ? "♡" : name.substring(0, 1).toUpperCase(), 40, Theme.dark ? 0xFFF08B79 : 0xFFD4604E, true); ini.setGravity(Gravity.CENTER); photo.addView(ini, new FrameLayout.LayoutParams(-1, -1)); }
        GradientDrawable ring = new GradientDrawable(); ring.setShape(GradientDrawable.OVAL); ring.setStroke(dp(4), Theme.bg); ring.setColor(0); photo.setForeground(ring);
        photo.setElevation(dp(6)); photo.setClipToOutline(false);
        photo.setOutlineProvider(new ViewOutlineProvider() { @Override public void getOutline(View vv, Outline o) { o.setOval(0, 0, vv.getWidth(), vv.getHeight()); } });
        slot.addView(photo, new FrameLayout.LayoutParams(dp(116), dp(116), Gravity.CENTER));
        final Runnable choose = () -> { if (picker != null) picker.pick(u -> pool.execute(() -> {
            try (java.io.InputStream in = a.getContentResolver().openInputStream(u)) { JSONObject im = store.addImage(in); ui.post(() -> { put(store.profileObj(), "photo", im); store.save(); if (onChanged != null) onChanged.run();
                AvatarEditor.show(a, store, im, () -> { store.save(); if (onChanged != null) onChanged.run(); }); }); }
            catch (Exception e) { ui.post(() -> Sheet.toast(a, "Couldn't load picture")); } })); };
        photo.setOnClickListener(v -> {
            if (ph == null) { choose.run(); return; }
            Sheet.list(a, "Picture", new String[]{"Choose the crop", "Choose a new picture"}, i -> {
                if (i == 0) AvatarEditor.show(a, store, ph, () -> { store.save(); if (onChanged != null) onChanged.run(); }); else choose.run();
            });
        });

        // ribbon "Since …" hanging off the bottom of the wreath
        TextView rib = new TextView(a); rib.setTextSize(13); rib.setTextColor(Theme.text2); rib.setPadding(dp(14), dp(7), dp(14), dp(7)); rib.setSingleLine(true);
        GradientDrawable rb = new GradientDrawable(); rb.setColor(Theme.bg); rb.setCornerRadius(dp(20)); rb.setStroke(Math.max(1, dp(1)), Theme.dark ? 0xFF56604C : 0xFFA9B39A); rib.setBackground(rb);
        if (st != null) { String ds = st.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", java.util.Locale.UK));
            android.text.SpannableString sp = new android.text.SpannableString("Since " + ds); sp.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), 6, sp.length(), 0); sp.setSpan(new android.text.style.ForegroundColorSpan(Theme.text), 6, sp.length(), 0); rib.setText(sp); }
        else if (!empty) rib.setText("+  Add the day you came together");
        else rib.setVisibility(View.GONE);
        rib.setOnClickListener(v -> profileForm());
        FrameLayout.LayoutParams rl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); slot.addView(rib, rl);
        rib.post(() -> rib.setTranslationY(rib.getHeight() * 0.4f));

        LinearLayout who = new LinearLayout(a); who.setOrientation(LinearLayout.VERTICAL); who.setGravity(Gravity.CENTER_HORIZONTAL);
        boolean hasName = !name.isEmpty() || !nick.isEmpty();
        if (!empty) {
            TextView n = text(hasName ? (name.isEmpty() ? nick : name) : "Her name", 32, hasName ? Theme.text : Theme.text3, true); n.setGravity(Gravity.CENTER); who.addView(n);
            if (!name.isEmpty() && !nick.isEmpty()) { TextView k = text("“" + nick + "”", 15, Theme.text2, false); k.setPadding(0, dp(6), 0, 0); who.addView(k); }
            if (!hasName) { TextView k = text("Tap to set up her profile", 15, Theme.text2, false); k.setPadding(0, dp(6), 0, 0); who.addView(k); }
            who.setOnClickListener(v -> profileForm());
            LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-2, -2); wl.topMargin = dp(34); col.addView(who, wl);
        }
        int accT = Theme.dark ? 0xFFF08B79 : 0xFFD4604E;
        if (st != null) {
            long total = java.time.temporal.ChronoUnit.DAYS.between(st, today);
            LinearLayout dl = new LinearLayout(a); dl.setOrientation(LinearLayout.VERTICAL); dl.setGravity(Gravity.CENTER_HORIZONTAL);
            if (total < 0) { dl.addView(text("TOGETHER", 13, Theme.text3, true)); dl.addView(text(inDays(-total), 26, accT, true)); }
            else if (total == 0) { dl.addView(text("Day one", 46, accT, true)); dl.addView(text("TOGETHER", 13, Theme.text3, true)); }
            else {
                final TextView num = text(fmtDays(total), 46, accT, true); dl.addView(num);
                if (!counted) { counted = true; num.setText(fmtDays(0));
                    android.animation.ValueAnimator va = android.animation.ValueAnimator.ofFloat(0f, 1f); va.setStartDelay(500); va.setDuration(1300); va.setInterpolator(new android.view.animation.DecelerateInterpolator(2f));
                    va.addUpdateListener(an0 -> num.setText(fmtDays(Math.round(total * (float) an0.getAnimatedValue())))); va.start(); }
                TextView lb = text((total == 1 ? "day" : "days").toUpperCase() + " TOGETHER", 13, Theme.text3, true); lb.setLetterSpacing(0.08f); lb.setPadding(0, dp(6), 0, 0); dl.addView(lb);
                java.time.Period per = java.time.Period.between(st, today); StringBuilder sb = new StringBuilder();
                if (per.getYears() > 0) sb.append(per.getYears()).append(per.getYears() == 1 ? " year" : " years");
                if (per.getMonths() > 0) { if (sb.length() > 0) sb.append(" · "); sb.append(per.getMonths()).append(per.getMonths() == 1 ? " month" : " months"); }
                if (per.getDays() > 0 && (per.getYears() > 0 || per.getMonths() > 0)) { if (sb.length() > 0) sb.append(" · "); sb.append(per.getDays()).append(per.getDays() == 1 ? " day" : " days"); }
                if (sb.length() > 0) { TextView y = text(sb.toString(), 14, Theme.text2, false); y.setPadding(0, dp(8), 0, 0); dl.addView(y); }
                java.time.LocalDate an = parseDate(p.optString("anniversary", "")); if (an == null) an = st;
                java.time.LocalDate nx = nextOcc(an, today); int yrs = nx.getYear() - an.getYear();
                if (yrs > 0) { long dd = java.time.temporal.ChronoUnit.DAYS.between(today, nx);
                    TextView x = text(dd == 0 ? "Your " + ordinal(yrs) + " anniversary is today" : ordinal(yrs) + " anniversary " + inDays(dd).toLowerCase(), 14, accT, true); x.setPadding(0, dp(10), 0, 0); dl.addView(x); }
            }
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2); dlp.topMargin = dp(22); col.addView(dl, dlp);
        } else if (empty) {
            TextView t = text("Nothing here yet.\nLoad your backup from the old app to continue.", 15, Theme.text2, false); t.setGravity(Gravity.CENTER); t.setPadding(0, dp(40), 0, 0); col.addView(t);
            Button b = new Button(a); b.setText("Import backup"); b.setAllCaps(false); b.setTextColor(Theme.onAccent); b.setBackground(card(Theme.accent, 22));
            b.setOnClickListener(v -> { if (onImport != null) onImport.run(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(44)); lp.topMargin = dp(16); col.addView(b, lp);
            TextView fresh = text("Start from scratch", 15, Theme.accent, true); fresh.setPadding(dp(12), dp(14), dp(12), dp(6)); fresh.setOnClickListener(v -> profileForm()); col.addView(fresh);
        }

        float sagDp = Math.max(26, Math.min(56, a.getResources().getDisplayMetrics().heightPixels / d * 0.055f));
        HomeView hv = new HomeView(a, slot, 56, 92);
        hv.setBackgroundColor(Theme.bg); homeView = hv;
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(-1, -1); cl.topMargin = dp(56 + sagDp + 18); cl.bottomMargin = dp(104);
        col.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.CENTER_VERTICAL);
        hv.addView(col, cl);
        TextView td = text(new java.text.SimpleDateFormat("EEEE d MMMM", java.util.Locale.UK).format(new java.util.Date()), 14, Theme.text2, true);
        FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START); tl.leftMargin = dp(20); tl.topMargin = dp(18); hv.addView(td, tl);
        View gear = new View(a) {
            final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) { float cx = getWidth() / 2f, cy = getHeight() / 2f, r = dp(9); pt.setColor(Theme.text2); pt.setStyle(Paint.Style.STROKE); pt.setStrokeWidth(dp(1.8f)); pt.setStrokeCap(Paint.Cap.ROUND);
                pt.setStrokeJoin(Paint.Join.ROUND);
                float ro = r * 1.2f, ri = r * 0.88f; Path g = new Path();
                for (int i = 0; i < 8; i++) {
                    float[] an = {i * 45 - 12, i * 45 - 7, i * 45 + 7, i * 45 + 12}; float[] rr = {ri, ro, ro, ri};
                    for (int k = 0; k < 4; k++) { float x = cx + rr[k] * (float) Math.sin(Math.toRadians(an[k])), y = cy - rr[k] * (float) Math.cos(Math.toRadians(an[k])); if (i == 0 && k == 0) g.moveTo(x, y); else g.lineTo(x, y); }
                }
                g.close(); c.drawPath(g, pt); c.drawCircle(cx, cy, r * 0.42f, pt); }
        };
        gear.setOnClickListener(v -> settingsMenu());
        FrameLayout.LayoutParams gl = new FrameLayout.LayoutParams(dp(44), dp(44), Gravity.TOP | Gravity.END); gl.topMargin = dp(8); gl.rightMargin = dp(10); hv.addView(gear, gl);
        return hv;
    }

    void openSettings() { SettingsPanel.show(a, this); }
    private void settingsMenu() { openSettings(); }
    String[] profileValues() { JSONObject pr = store.profileObj(); return new String[]{pr.optString("name", ""), pr.optString("nickname", ""), pr.optString("startDate", ""), pr.optString("anniversary", "")}; }
    void saveProfile(String[] r) { JSONObject pr = store.profileObj(); put(pr, "name", r[0]); put(pr, "nickname", r[1]); put(pr, "startDate", r[2]); put(pr, "anniversary", r[3]); store.save(); }
    String wishCode() { return settings().optString("wishCode", ""); }
    void saveWishCode(String n) { put(settings(), "wishCode", n); store.save(); unlocked = false; }
    boolean hasCode() { return !settings().optString("wishCode", "").isEmpty(); }

    void checkUpdate() {
        Sheet.toast(a, "Checking …");
        Updater.check(a, (s, dt) -> Sheet.toast(a, s.equals("same") ? "You already have the latest version" : s.equals("installing") ? "Update " + dt + " downloaded" : s.equals("needperm") ? "Allow installing from HER and go back: the update starts by itself" : "Update not possible – internet? (" + dt + ")"));
    }

    private void appearanceSheet() {
        final String[] sel = {Theme.appearance(a)};
        final String[][] opts = {{"auto", "◐", "Auto"}, {"light", "☀", "Light"}, {"dark", "☾", "Dark"}};
        LinearLayout row = new LinearLayout(a); final java.util.List<LinearLayout> tiles = new java.util.ArrayList<>();
        for (String[] o : opts) {
            LinearLayout t = new LinearLayout(a); t.setOrientation(LinearLayout.VERTICAL); t.setGravity(Gravity.CENTER); t.setTag(o[0]);
            TextView ic = text(o[1], 24, Theme.text2, false); ic.setGravity(Gravity.CENTER); t.addView(ic);
            TextView lb = text(o[2], 14, Theme.text2, false); lb.setGravity(Gravity.CENTER); lb.setPadding(0, dp(6), 0, 0); t.addView(lb);
            t.setOnClickListener(v -> { sel[0] = o[0]; paintTiles(tiles, sel[0]); });
            tiles.add(t);
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, dp(84), 1); l.setMargins(dp(4), dp(4), dp(4), dp(4)); row.addView(t, l);
        }
        paintTiles(tiles, sel[0]);
        Sheet.open(a, "Appearance", row, new Sheet.Action("Cancel", 0, null), new Sheet.Action("Save", 1, () -> {
            a.getSharedPreferences("her", 0).edit().putString("appearance", sel[0]).apply();
            if (onChanged != null) onChanged.run(); }));
    }

    private void paintTiles(java.util.List<LinearLayout> tiles, String sel) {
        for (LinearLayout t : tiles) {
            boolean on = t.getTag().equals(sel); t.setBackground(card(on ? Theme.accent : Theme.fill, 16));
            for (int i = 0; i < t.getChildCount(); i++) ((TextView) t.getChildAt(i)).setTextColor(on ? Theme.onAccent : Theme.text2);
        }
    }

    void profileForm() {
        JSONObject pr = store.profileObj();
        form("Profile", new String[]{"Name", "Nickname", "Together since (yyyy-mm-dd)", "Anniversary (yyyy-mm-dd, optional)"},
            new String[]{pr.optString("name", ""), pr.optString("nickname", ""), pr.optString("startDate", ""), pr.optString("anniversary", "")}, null,
            r -> { put(pr, "name", r[0]); put(pr, "nickname", r[1]); put(pr, "startDate", r[2]); put(pr, "anniversary", r[3]); }, null);
    }

    private static java.time.LocalDate parseDate(String s) { try { return java.time.LocalDate.parse(s.trim()); } catch (Exception e) { return null; } }
    private static java.time.LocalDate nextOcc(java.time.LocalDate b, java.time.LocalDate from) {
        java.time.LocalDate n = occ(b, from.getYear()); return n.isBefore(from) ? occ(b, from.getYear() + 1) : n;
    }
    private static java.time.LocalDate occ(java.time.LocalDate b, int y) { return java.time.LocalDate.of(y, b.getMonth(), Math.min(b.getDayOfMonth(), b.getMonth().length(java.time.Year.isLeap(y)))); }
    private static String ordinal(int n) { String[] s = {"th", "st", "nd", "rd"}; int v = n % 100; int i = (v - 20) % 10; return n + (i >= 0 && i < 4 ? s[i] : v < 4 ? s[v] : s[0]); }
    private static String inDays(long n) { return n == 0 ? "Today" : n == 1 ? "Tomorrow" : "in " + String.format(java.util.Locale.UK, "%,d", n) + " days"; }

    private long daysSince(String iso) {
        try { String[] x = iso.split("-"); java.util.Calendar s = java.util.Calendar.getInstance(); s.set(Integer.parseInt(x[0]), Integer.parseInt(x[1]) - 1, Integer.parseInt(x[2]), 0, 0, 0);
            return (System.currentTimeMillis() - s.getTimeInMillis()) / 86400000L; } catch (Exception e) { return -1; }
    }

    static boolean arranging;

    View pictures() {
        JSONArray all = store.list("photos");
        java.util.List<JSONObject> ph = new java.util.ArrayList<>();
        float maxY = 0; for (int i = 0; i < all.length(); i++) { JSONObject o = all.optJSONObject(i); if (o != null && o.has("x")) maxY = Math.max(maxY, (float) o.optDouble("y") + BoardView.hOf(o)); }
        float[] colY = {maxY + 40, maxY + 70}; int col = 0; boolean placed = false;
        for (int i = 0; i < all.length(); i++) { JSONObject o = all.optJSONObject(i); if (o == null) continue;
            if (!o.has("x")) { put(o, "x", 30 + col * 200); put(o, "y", Math.round(colY[col])); put(o, "r", Math.round((Math.random() * 6 - 3) * 10) / 10.0); put(o, "z", o.optLong("createdAt", 0)); colY[col] += BoardView.hOf(o) + 40; col = 1 - col; placed = true; }
            ph.add(o); }
        if (placed) store.save();
        boolean demo = all.length() == 0;
        if (demo) { String[] cp = {"Our first day", "Her favourite place", "Silly us", "Summer"}; int[][] xy = {{30, 30}, {230, 70}, {70, 270}, {260, 310}}; for (int i = 0; i < 4; i++) { JSONObject o = new JSONObject(); put(o, "demo", true); put(o, "caption", cp[i]); put(o, "x", xy[i][0]); put(o, "y", xy[i][1]); put(o, "r", i % 2 == 0 ? -2.5 : 2.0); put(o, "z", i); ph.add(o); } }
        FrameLayout fl = new FrameLayout(a); fl.setBackgroundColor(Color.BLACK);
        BoardView bv = new BoardView(a, store, ph); bv.topInset = dp(70); bv.bottomInset = dp(92); bv.arranging = arranging && !demo;
        fl.addView(bv, new FrameLayout.LayoutParams(-1, -1));
        bv.listener = new BoardView.Listener() {
            @Override public void onTap(JSONObject o) { if (o.optBoolean("demo")) Sheet.toast(a, "Example 2014 add your own with +"); else if (o.has("deco")) Sheet.confirm(a, "Remove this decoration?", "Remove", () -> { store.remove("photos", o); store.save(); if (onChanged != null) onChanged.run(); }); else photoCard(o); }
            @Override public void onMoved(JSONObject o) { store.save(); }
        };
        TextView title = text("Pictures", 34, 0xFFF3EBE3, true); title.setPadding(dp(20), dp(18), 0, 0);
        fl.addView(title, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START));
        LinearLayout bar = new LinearLayout(a); bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView arr = text(arranging ? "Done" : "Arrange", 15, arranging ? Theme.onAccent : 0xFFF3EBE3, true); arr.setPadding(dp(16), dp(9), dp(16), dp(9));
        arr.setBackground(card(arranging ? Theme.accent : 0x33FFFFFF, 20));
        arr.setOnClickListener(v -> { arranging = !arranging; bv.arranging = arranging; arr.setText(arranging ? "Done" : "Arrange"); arr.setTextColor(arranging ? Theme.onAccent : 0xFFF3EBE3); arr.setBackground(card(arranging ? Theme.accent : 0x33FFFFFF, 20)); bv.invalidate(); });
        if (!demo) bar.addView(arr);
        TextView add = text("+", 26, Theme.onAccent, true); add.setGravity(Gravity.CENTER); add.setBackground(card(Theme.accent, 20));
        add.setOnClickListener(v -> Gallery.show(a, true, this::addPicture, this::addDeco));
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(dp(40), dp(40)); al.leftMargin = dp(10); bar.addView(add, al);
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END); bl.topMargin = dp(18); bl.rightMargin = dp(20);
        fl.addView(bar, bl);
        if (ph.isEmpty()) {
            TextView t = text("Your picture wall\nPin the pictures you want to keep close.", 15, 0xFFA89C92, false); t.setGravity(Gravity.CENTER);
            fl.addView(t, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        } else {
            LinearLayout tools = new LinearLayout(a); tools.setOrientation(LinearLayout.VERTICAL);
            String[] sym = {"+", "−", "⤢"};
            for (int i = 0; i < 3; i++) { final int k = i; TextView b = text(sym[i], 20, 0xFFF3EBE3, true); b.setGravity(Gravity.CENTER); b.setBackground(card(0xCC1E1915, 21));
                b.setOnClickListener(v -> { if (k == 0) bv.zoom(1.3f); else if (k == 1) bv.zoom(0.77f); else bv.fit(); });
                LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(dp(42), dp(42)); l.topMargin = dp(8); tools.addView(b, l); }
            FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END); tl.rightMargin = dp(16); tl.bottomMargin = dp(92);
            fl.addView(tools, tl);
        }
        return fl;
    }

    private void addDeco(String type) {
        JSONObject p = new JSONObject(); put(p, "id", java.util.UUID.randomUUID().toString()); put(p, "deco", type); put(p, "createdAt", System.currentTimeMillis());
        float[] sp = BoardView.nextSpot(Deco.w(type), Deco.h(type)); put(p, "x", Math.round(sp[0])); put(p, "y", Math.round(sp[1])); put(p, "r", 0); put(p, "z", System.currentTimeMillis());
        store.ensure("photos").put(p); store.save(); arranging = true; if (onChanged != null) onChanged.run();
    }

    private void addPicture(android.net.Uri u) {
        pool.execute(() -> {
            try (java.io.InputStream in = a.getContentResolver().openInputStream(u)) { JSONObject im = store.addImage(in);
                ui.post(() -> {
                    JSONObject p = new JSONObject(); put(p, "id", java.util.UUID.randomUUID().toString()); put(p, "image", im); put(p, "caption", ""); put(p, "createdAt", System.currentTimeMillis());
                    PinEditor.show(a, store, p, true, () -> {
                        float[] sp = BoardView.nextSpot(p); put(p, "x", Math.round(sp[0])); put(p, "y", Math.round(sp[1])); put(p, "r", Math.round((Math.random() * 6 - 3) * 10) / 10.0); put(p, "z", System.currentTimeMillis());
                        store.ensure("photos").put(p); store.save(); arranging = true; if (onChanged != null) onChanged.run(); }, null); }); }
            catch (Exception e) { ui.post(() -> Sheet.toast(a, "Couldn't load picture")); } });
    }

    private void photoCard(JSONObject o) {
        PinEditor.show(a, store, o, false, () -> { store.save(); if (onChanged != null) onChanged.run(); }, () -> { store.remove("photos", o); store.save(); if (onChanged != null) onChanged.run(); });
    }

    View letters() {
        ScrollView[] sv = new ScrollView[1];
        String[] lab = {"Title", "Date", "Place", "Letter"}; boolean[] ml = {false, false, false, true};
        LinearLayout col = scaffold("Letters", sv, () -> form("New letter", lab, new String[]{"", today(), "", ""}, ml,
            r -> { JSONObject n = new JSONObject(); put(n, "id", java.util.UUID.randomUUID().toString()); put(n, "title", r[0]); put(n, "date", r[1]); put(n, "place", r[2]); put(n, "text", r[3]); put(n, "createdAt", System.currentTimeMillis()); store.ensure("letters").put(n); }, null));
        JSONArray ls = store.list("letters");
        java.text.SimpleDateFormat mf = new java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale.UK);
        java.util.List<JSONObject> sorted = new java.util.ArrayList<>();
        for (int i = 0; i < ls.length(); i++) if (ls.optJSONObject(i) != null) sorted.add(ls.optJSONObject(i));
        java.util.Collections.sort(sorted, (x, y) -> Long.compare(y.optLong("createdAt", 0), x.optLong("createdAt", 0)));
        boolean demoL = sorted.isEmpty();
        if (demoL) { String[][] ex = {{"The night we met", "14 February", "Our café", "Dear you, ..."}, {"Things I never say out loud", "", "", "..."}, {"Our first trip", "June", "By the lake", "..."}, {"Just because", "", "", "..."}}; for (int i = 0; i < ex.length; i++) { JSONObject o = new JSONObject(); put(o, "demo", true); put(o, "title", ex[i][0]); put(o, "date", ex[i][1]); put(o, "place", ex[i][2]); put(o, "createdAt", System.currentTimeMillis() - i); sorted.add(o); } }
        String lastMonth = null; LinearLayout pair = null;
        for (JSONObject o : sorted) {
            String mo = mf.format(new java.util.Date(o.optLong("createdAt", System.currentTimeMillis())));
            if (!mo.equals(lastMonth)) {
                lastMonth = mo; pair = null;
                TextView h = text(demoL ? "Examples 2014 gone once you write one" : "Added in " + mo, 13, Theme.text3, true); h.setAllCaps(true); h.setLetterSpacing(0.06f);
                h.setPadding(dp(6), dp(22), 0, dp(8)); col.addView(h);
            }
            if (pair == null || pair.getChildCount() == 2) { pair = new LinearLayout(a); pair.setOrientation(LinearLayout.HORIZONTAL); LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, -2); pl.bottomMargin = dp(12); col.addView(pair, pl); }
            View tile = letterTile(o, lab, ml);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1); if (pair.getChildCount() == 0) tl.rightMargin = dp(6); else tl.leftMargin = dp(6);
            pair.addView(tile, tl);
        }
        if (pair != null && pair.getChildCount() == 1) pair.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1));

        return sv[0];
    }

    private View letterTile(JSONObject o, String[] lab, boolean[] ml) {
        LinearLayout t = new LinearLayout(a) {
            @Override protected void dispatchDraw(android.graphics.Canvas c) {
                android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                float r = dp(16), w = getWidth(), h = getHeight();
                p.setColor(Theme.surface); c.drawRoundRect(0, 0, w, h, r, r, p);
                c.save(); android.graphics.Path clip = new android.graphics.Path(); clip.addRoundRect(0, 0, w, h, r, r, android.graphics.Path.Direction.CW); c.clipPath(clip);
                android.graphics.Path f = new android.graphics.Path(); f.moveTo(dp(18), 0); f.lineTo(w - dp(18), 0); f.lineTo(w / 2, dp(34)); f.close();
                p.setColor(Theme.surface2); c.drawPath(f, p); c.restore();
                p.setColor(Theme.accent); c.drawCircle(dp(16) + dp(15), dp(16) + dp(15), dp(15), p);
                p.setColor(Theme.onAccent); p.setStyle(android.graphics.Paint.Style.STROKE); p.setStrokeWidth(dp(1.4f));
                float cx = dp(31), cy = dp(31); c.drawRoundRect(cx - dp(6), cy - dp(4), cx + dp(6), cy + dp(4), dp(1.5f), dp(1.5f), p);
                android.graphics.Path v = new android.graphics.Path(); v.moveTo(cx - dp(6), cy - dp(4)); v.lineTo(cx, cy + dp(1)); v.lineTo(cx + dp(6), cy - dp(4)); c.drawPath(v, p);
                super.dispatchDraw(c);
            }
        };
        t.setWillNotDraw(false); t.setOrientation(LinearLayout.VERTICAL); t.setPadding(dp(16), dp(58), dp(16), dp(16)); t.setElevation(dp(2));
        String title = o.optString("title", ""); TextView n = text(title.isEmpty() ? "Letter" : title, 19, Theme.text, true); n.setMaxLines(3); n.setEllipsize(android.text.TextUtils.TruncateAt.END); t.addView(n);
        String meta = o.optString("date", "").isEmpty() ? o.optString("place", "") : o.optString("date", "");
        if (!meta.isEmpty()) { TextView m = text(meta, 12, Theme.text3, false); m.setPadding(0, dp(10), 0, 0); t.addView(m); }
        t.setOnClickListener(v -> { if (o.optBoolean("demo")) { Sheet.toast(a, "Example 2014 add your own with +"); return; } form("Letter", lab, new String[]{o.optString("title", ""), o.optString("date", ""), o.optString("place", ""), o.optString("text", "")}, ml,
            x -> { put(o, "title", x[0]); put(o, "date", x[1]); put(o, "place", x[2]); put(o, "text", x[3]); }, () -> store.remove("letters", o)); });
        return t;
    }

    // ---------- About her: categories -> entries (Music: artists -> songs), search ----------
    private static String aQuery = "", aCat, aArtist;
    private FrameLayout aboutHost;
    private static final String[][] CATDEF = {{"food", "Food", "fav", "food"}, {"drinks", "Drinks", "fav", "drink"}, {"brands", "Brands", "fav", "tag"}, {"music", "Music", "fav", "music"},
        {"dislikes", "Things she dislikes", "more", "dislike"}, {"preferences", "Personal preferences", "more", "sliders"}, {"other", "Other details", "more", "grid"}};
    private static boolean counted;
    private static String fmtDays(long n) { return String.format(java.util.Locale.GERMANY, "%,d", n).replace('.', '’'); }

    /** staggered fade-in of the rows of a page that is about to slide in */
    void animateIn(View page) {
        if (true) return; // no appearing animation on the pages any more
        ScrollView sv = firstScroll(page); if (sv == null || !(sv.getChildAt(0) instanceof LinearLayout)) return;
        LinearLayout col = (LinearLayout) sv.getChildAt(0);
        for (int i = 0; i < Math.min(col.getChildCount(), 9); i++) {
            View c = col.getChildAt(i); c.setAlpha(0f); c.setTranslationY(dp(14));
            c.animate().alpha(1f).translationY(0).setStartDelay(60L + i * 45L).setDuration(380).setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
        }
    }
    private static ScrollView firstScroll(View v) {
        if (v instanceof ScrollView) return (ScrollView) v;
        if (v instanceof ViewGroup) { ViewGroup g = (ViewGroup) v; for (int i = 0; i < g.getChildCount(); i++) { ScrollView s = firstScroll(g.getChildAt(i)); if (s != null) return s; } }
        return null;
    }

    private static final String[][] ICONS ={{"food", "🍴"}, {"drink", "🥤"}, {"tag", "🏷"}, {"music", "♪"}, {"dislike", "👎"}, {"sliders", "⚙"}, {"grid", "▦"},
        {"heart", "♥"}, {"star", "★"}, {"book", "📖"}, {"film", "🎬"}, {"game", "🎮"}, {"travel", "✈"}, {"gift", "🎁"}, {"sport", "⚽"}, {"flower", "🌸"}, {"coffee", "☕"}, {"cake", "🍰"}};
    private static String sym(String icon) {
        for (String[] i : ICONS) if (i[0].equals(icon)) return i[1];
        return "▦";
    }

    private JSONObject byId(String st, String id) {
        JSONArray l = store.list(st); for (int i = 0; i < l.length(); i++) { JSONObject o = l.optJSONObject(i); if (o != null && id != null && id.equals(o.optString("id"))) return o; } return null;
    }

    boolean aboutBack() {
        if (aboutHost == null || (aCat == null && aArtist == null)) return false;
        if (aArtist != null) aArtist = null; else aCat = null;
        renderAbout(); return true;
    }

    View about() {
        if (store.list("categories").length() == 0 && store.list("about").length() == 0) {
            for (String[] c : CATDEF) { JSONObject n = new JSONObject(); put(n, "id", c[0]); put(n, "name", c[1]); put(n, "group", c[2]); put(n, "icon", c[3]); store.ensure("categories").put(n); }
            store.save();
        }
        aboutHost = new FrameLayout(a); aboutHost.setBackgroundColor(Theme.bg); renderAbout(); return aboutHost;
    }

    private void renderAbout() {
        aboutHost.removeAllViews();
        if (aArtist != null && byId("about", aArtist) == null) aArtist = null;
        if (aCat != null && byId("categories", aCat) == null) { aCat = null; aArtist = null; }
        aboutHost.addView(aArtist != null ? artistPage() : aCat != null ? categoryPage() : aboutRoot(), new FrameLayout.LayoutParams(-1, -1));
    }

    private TextView backLink(String label) {
        TextView b = text("‹  " + label, 16, Theme.accent, true); b.setPadding(0, dp(6), dp(20), dp(2)); b.setOnClickListener(v -> aboutBack()); return b;
    }

    private View chevronRow(String icon, String title, String sub, String count, Runnable go) {
        LinearLayout r = row();
        if (icon != null) { TextView ic = text(icon, 16, Theme.accent, false); ic.setGravity(Gravity.CENTER); ic.setBackground(card(Theme.fill, 10)); LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(dp(34), dp(34)); l.rightMargin = dp(12); r.addView(ic, l); }
        LinearLayout m = new LinearLayout(a); m.setOrientation(LinearLayout.VERTICAL);
        TextView t = text(title, 16, Theme.text, true); t.setMaxLines(1); t.setEllipsize(android.text.TextUtils.TruncateAt.END); m.addView(t);
        if (sub != null && !sub.isEmpty()) { TextView s = text(sub, 14, Theme.text2, false); s.setMaxLines(2); s.setEllipsize(android.text.TextUtils.TruncateAt.END); m.addView(s); }
        r.addView(m, new LinearLayout.LayoutParams(0, -2, 1));
        if (count != null) { TextView c = text(count, 14, Theme.text3, false); c.setPadding(dp(8), 0, dp(4), 0); r.addView(c); }
        r.addView(text("›", 22, Theme.text3, false));
        r.setOnClickListener(v -> go.run());
        return r;
    }

    private TextView sectionHead(String s) { TextView h = text(s, 13, Theme.text3, true); h.setAllCaps(true); h.setLetterSpacing(0.06f); h.setPadding(dp(6), dp(18), 0, dp(8)); return h; }

    private java.util.List<JSONObject> entriesOf(String catId) {
        java.util.List<JSONObject> r = new java.util.ArrayList<>(); JSONArray all = store.list("about");
        for (int i = 0; i < all.length(); i++) { JSONObject e = all.optJSONObject(i); if (e != null && catId.equals(e.optString("categoryId"))) r.add(e); }
        java.util.Collections.sort(r, (x, y) -> Long.compare(y.optLong("createdAt", 0), x.optLong("createdAt", 0)));
        return r;
    }

    private View aboutRoot() {
        ScrollView[] sv = new ScrollView[1];
        LinearLayout col = scaffold("About her", sv, () -> entrySheet(null, null));
        EditText q = new EditText(a); q.setHint("Search everything you’ve saved"); q.setText(aQuery); q.setSingleLine(true); q.setTextSize(16); q.setTextColor(Theme.text); q.setHintTextColor(Theme.text3);
        q.setBackground(card(Theme.fill, 14)); q.setPadding(dp(14), dp(11), dp(14), dp(11)); q.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        LinearLayout.LayoutParams ql = new LinearLayout.LayoutParams(-1, -2); ql.bottomMargin = dp(8); col.addView(q, ql);
        LinearLayout res = new LinearLayout(a); res.setOrientation(LinearLayout.VERTICAL); col.addView(res);
        Runnable fill = () -> fillAbout(res);
        q.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int x, int y, int z) {} public void onTextChanged(CharSequence s, int x, int y, int z) {}
            public void afterTextChanged(android.text.Editable s) { aQuery = s.toString(); fill.run(); } });
        fill.run();
        return sv[0];
    }

    private void fillAbout(LinearLayout res) {
        res.removeAllViews();
        JSONArray cats = store.list("categories"), all = store.list("about"); String q = aQuery.trim().toLowerCase();
        if (q.isEmpty()) {
            String[][] groups = {{"fav", "Favourites"}, {"more", "More about her"}};
            for (String[] g : groups) {
                java.util.List<JSONObject> cs = new java.util.ArrayList<>();
                for (int i = 0; i < cats.length(); i++) { JSONObject c = cats.optJSONObject(i); if (c != null && g[0].equals(c.optString("group", "more"))) cs.add(c); }
                if (cs.isEmpty() && !g[0].equals("more")) continue;
                res.addView(sectionHead(g[1]));
                for (JSONObject c : cs) { int n = entriesOf(c.optString("id")).size(); res.addView(chevronRow(sym(c.optString("icon")), c.optString("name", ""), null, n > 0 ? "" + n : null, () -> { aCat = c.optString("id"); renderAbout(); })); }
                if (g[0].equals("more")) { TextView nc = text("+  New Category", 16, Theme.accent, true); LinearLayout r = row(); r.addView(nc); r.setOnClickListener(v -> categorySheet(null)); res.addView(r); }
            }
            if (all.length() == 0) { res.addView(sectionHead("Examples 2014 gone once you add something")); String[][] ex = {{"Food", "Loves sushi, hates coriander"}, {"Music", "Her favourite song is on repeat in the car"}, {"Things she dislikes", "Loud chewing, being late"}}; for (String[] e : ex) res.addView(chevronRow(null, e[0], e[1], null, () -> Sheet.toast(a, "Example 2014 add your own with +"))); }
            return;
        }
        int hits = 0;
        for (int i = 0; i < all.length(); i++) {
            JSONObject e = all.optJSONObject(i); if (e == null) continue;
            JSONObject c = byId("categories", e.optString("categoryId")); String cn = c == null ? "" : c.optString("name", "");
            StringBuilder hay = new StringBuilder(e.optString("title", "") + "\n" + e.optString("detail", "") + "\n" + cn); String song = null; JSONArray ss = e.optJSONArray("songs");
            if (ss != null) for (int j = 0; j < ss.length(); j++) { JSONObject s = ss.optJSONObject(j); if (s == null) continue; hay.append("\n").append(s.optString("title", "")).append("\n").append(s.optString("note", "")); if (song == null && s.optString("title", "").toLowerCase().contains(q)) song = s.optString("title"); }
            if (!hay.toString().toLowerCase().contains(q)) continue;
            hits++;
            String sub = song != null ? "♪ " + song : e.optString("detail", "");
            res.addView(chevronRow(null, e.optString("title", ""), (cn.isEmpty() ? "" : cn + (sub.isEmpty() ? "" : " · ")) + sub, null, () -> openEntry(e)));
        }
        if (hits == 0) { TextView t = text("Nothing found — no saved details match “" + aQuery.trim() + "”.", 15, Theme.text3, false); t.setPadding(dp(6), dp(16), 0, 0); res.addView(t); }
    }

    private void openEntry(JSONObject e) {
        if ("music".equals(e.optString("categoryId"))) { aCat = "music"; aArtist = e.optString("id"); renderAbout(); } else entrySheet(e, null);
    }

    private View categoryPage() {
        JSONObject cat = byId("categories", aCat); boolean music = "music".equals(aCat);
        ScrollView[] sv = new ScrollView[1];
        LinearLayout col = scaffold(cat.optString("name", ""), sv, () -> entrySheet(null, aCat));
        col.addView(backLink("About Her"), 0);
        java.util.List<JSONObject> es = entriesOf(aCat);
        for (JSONObject e : es) {
            if (music) { JSONArray ss = e.optJSONArray("songs"); int n = ss == null ? 0 : ss.length(); col.addView(chevronRow("♪", e.optString("title", ""), n + (n == 1 ? " song" : " songs"), null, () -> { aArtist = e.optString("id"); renderAbout(); })); }
            else col.addView(chevronRow(null, e.optString("title", ""), e.optString("detail", ""), null, () -> entrySheet(e, null)));
        }
        if (es.isEmpty()) { TextView t = text(music ? "Add the artists she loves, then tap one to save her favourite songs by them." : "Nothing saved yet — the small specifics are what make it useful later.", 15, Theme.text3, false); t.setPadding(dp(4), dp(8), dp(4), dp(12)); col.addView(t); }
        TextView ed = text("Edit category", 16, Theme.accent, true); LinearLayout r = row(); r.addView(ed); r.setOnClickListener(v -> categorySheet(cat)); col.addView(r);
        return sv[0];
    }

    private View artistPage() {
        JSONObject ar = byId("about", aArtist);
        ScrollView[] sv = new ScrollView[1];
        LinearLayout col = scaffold(ar.optString("title", ""), sv, () -> songSheet(ar, null));
        col.addView(backLink("Music"), 0);
        String d = ar.optString("detail", ""); if (!d.isEmpty()) { TextView t = text(d, 15, Theme.text2, false); t.setPadding(dp(4), 0, dp(4), dp(6)); col.addView(t); }
        JSONArray ss = ar.optJSONArray("songs"); java.util.List<JSONObject> songs = new java.util.ArrayList<>();
        if (ss != null) for (int i = 0; i < ss.length(); i++) if (ss.optJSONObject(i) != null) songs.add(ss.optJSONObject(i));
        java.util.Collections.sort(songs, (x, y) -> Long.compare(x.optLong("addedAt", 0), y.optLong("addedAt", 0)));
        if (songs.isEmpty()) { TextView t = text("No songs yet — save the songs she loves most.", 15, Theme.text3, false); t.setPadding(dp(4), dp(8), 0, dp(12)); col.addView(t); }
        else col.addView(sectionHead("Her songs"));
        for (int i = 0; i < songs.size(); i++) { JSONObject s = songs.get(i); col.addView(chevronRow(null, (i + 1) + "   " + s.optString("title", ""), s.optString("note", ""), null, () -> songSheet(ar, s))); }
        TextView ed = text("Edit artist", 16, Theme.accent, true); LinearLayout r = row(); r.addView(ed); r.setOnClickListener(v -> entrySheet(ar, null)); col.addView(r);
        return sv[0];
    }

    private void entrySheet(JSONObject e, String catId) {
        JSONArray cats = store.list("categories"); LinearLayout box = new LinearLayout(a); box.setOrientation(LinearLayout.VERTICAL);
        String[] sel = {e != null ? e.optString("categoryId") : catId != null ? catId : (cats.length() > 0 ? cats.optJSONObject(0).optString("id") : "other")};
        boolean music = "music".equals(sel[0]);
        EditText t = Sheet.field(a, music ? "Artist" : "Title", e == null ? "" : e.optString("title", ""), false);
        EditText dd = Sheet.field(a, music ? "Notes" : "Details", e == null ? "" : e.optString("detail", ""), true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(10); box.addView(t, lp); box.addView(dd, new LinearLayout.LayoutParams(lp));
        if (e == null && catId == null) {
            HorizontalScrollView hs = new HorizontalScrollView(a); hs.setHorizontalScrollBarEnabled(false); LinearLayout chips = new LinearLayout(a); hs.addView(chips); java.util.List<TextView> cv = new java.util.ArrayList<>();
            Runnable paint = () -> { for (int i = 0; i < cv.size(); i++) { boolean on = cats.optJSONObject(i).optString("id").equals(sel[0]); cv.get(i).setTextColor(on ? Theme.onAccent : Theme.text); cv.get(i).setBackground(card(on ? Theme.accent : Theme.fill, 18)); } };
            for (int i = 0; i < cats.length(); i++) { final JSONObject c = cats.optJSONObject(i); TextView ch = text(c.optString("name", ""), 14, Theme.text, true); ch.setPadding(dp(14), dp(8), dp(14), dp(8)); cv.add(ch);
                ch.setOnClickListener(v -> { sel[0] = c.optString("id"); paint.run(); }); LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2); l.rightMargin = dp(8); chips.addView(ch, l); }
            paint.run(); box.addView(hs);
        }
        java.util.List<Sheet.Action> acts = new java.util.ArrayList<>(); acts.add(new Sheet.Action("Cancel", 0, null));
        if (e != null) acts.add(new Sheet.Action("Delete", 2, () -> Sheet.confirm(a, "This can't be undone.", "Delete", () -> { store.remove("about", e); store.save(); if (aArtist != null && aArtist.equals(e.optString("id"))) aArtist = null; renderAbout(); })));
        acts.add(new Sheet.Action("Save", 1, () -> {
            String ti = t.getText().toString().trim(); if (ti.isEmpty()) { Sheet.toast(a, "Add a title first"); return; }
            JSONObject w = e; if (w == null) { w = new JSONObject(); put(w, "id", java.util.UUID.randomUUID().toString()); put(w, "categoryId", sel[0]); put(w, "createdAt", System.currentTimeMillis()); store.ensure("about").put(w); }
            put(w, "title", ti); put(w, "detail", dd.getText().toString().trim()); store.save(); renderAbout(); }));
        Sheet.open(a, e == null ? "New entry" : "Entry", box, acts.toArray(new Sheet.Action[0]));
    }

    private void songSheet(JSONObject artist, JSONObject s) {
        LinearLayout box = new LinearLayout(a); box.setOrientation(LinearLayout.VERTICAL);
        EditText t = Sheet.field(a, "Song", s == null ? "" : s.optString("title", ""), false), n = Sheet.field(a, "Note (optional)", s == null ? "" : s.optString("note", ""), true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(10); box.addView(t, lp); box.addView(n, new LinearLayout.LayoutParams(lp));
        java.util.List<Sheet.Action> acts = new java.util.ArrayList<>(); acts.add(new Sheet.Action("Cancel", 0, null));
        if (s != null) acts.add(new Sheet.Action("Delete", 2, () -> { JSONArray ss = artist.optJSONArray("songs"); for (int i = 0; ss != null && i < ss.length(); i++) if (ss.opt(i) == s) { ss.remove(i); break; } store.save(); renderAbout(); }));
        acts.add(new Sheet.Action("Save", 1, () -> {
            String ti = t.getText().toString().trim(); if (ti.isEmpty()) { Sheet.toast(a, "Add a title first"); return; }
            JSONObject w = s; if (w == null) { w = new JSONObject(); put(w, "id", java.util.UUID.randomUUID().toString()); put(w, "addedAt", System.currentTimeMillis()); JSONArray ss = artist.optJSONArray("songs"); if (ss == null) { ss = new JSONArray(); put(artist, "songs", ss); } ss.put(w); }
            put(w, "title", ti); put(w, "note", n.getText().toString().trim()); store.save(); renderAbout(); }));
        Sheet.open(a, s == null ? "Add song" : "Song", box, acts.toArray(new Sheet.Action[0]));
    }

    private void categorySheet(JSONObject c) {
        LinearLayout box = new LinearLayout(a); box.setOrientation(LinearLayout.VERTICAL);
        EditText nm = Sheet.field(a, "Name", c == null ? "" : c.optString("name", ""), false); box.addView(nm);
        final String[] icSel = {c == null ? "grid" : c.optString("icon", "grid")};
        final java.util.List<TextView> icViews = new java.util.ArrayList<>();
        TextView icl = text("Icon", 13, Theme.text3, true); icl.setPadding(dp(4), dp(14), 0, dp(6)); box.addView(icl);
        for (int r0 = 0; r0 < ICONS.length; r0 += 6) {
            LinearLayout rw = new LinearLayout(a);
            for (int k = r0; k < Math.min(ICONS.length, r0 + 6); k++) {
                final String[] ic = ICONS[k];
                TextView t = text(ic[1], 20, Theme.accent, false); t.setGravity(Gravity.CENTER); t.setTag(ic[0]);
                t.setBackground(card(ic[0].equals(icSel[0]) ? Theme.accent & 0x55FFFFFF | 0x33000000 : Theme.fill, 12));
                t.setOnClickListener(v -> { icSel[0] = ic[0]; for (TextView o : icViews) o.setBackground(card(o.getTag().equals(icSel[0]) ? Theme.accent & 0x55FFFFFF | 0x33000000 : Theme.fill, 12)); });
                icViews.add(t);
                LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, dp(44), 1); l.setMargins(dp(3), dp(3), dp(3), dp(3)); rw.addView(t, l);
            }
            for (int k = Math.min(ICONS.length, r0 + 6); k < r0 + 6; k++) { View sp = new View(a); LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, dp(44), 1); l.setMargins(dp(3), dp(3), dp(3), dp(3)); rw.addView(sp, l); }
            box.addView(rw);
        }
        java.util.List<Sheet.Action> acts = new java.util.ArrayList<>(); acts.add(new Sheet.Action("Cancel", 0, null));
        if (c != null) acts.add(new Sheet.Action("Delete", 2, () -> Sheet.confirm(a, "This also deletes its " + entriesOf(c.optString("id")).size() + " entries. It can't be undone.", "Delete", () -> {
            for (JSONObject e : entriesOf(c.optString("id"))) store.remove("about", e); store.remove("categories", c); store.save(); aCat = null; aArtist = null; renderAbout(); })));
        acts.add(new Sheet.Action("Save", 1, () -> {
            String ti = nm.getText().toString().trim(); if (ti.isEmpty()) { Sheet.toast(a, "Add a name first"); return; }
            JSONObject w = c; if (w == null) { w = new JSONObject(); put(w, "id", java.util.UUID.randomUUID().toString()); put(w, "group", "more"); put(w, "icon", "grid"); store.ensure("categories").put(w); }
            put(w, "name", ti); put(w, "icon", icSel[0]); store.save(); renderAbout(); }));
        Sheet.open(a, c == null ? "New Category" : "Edit Category", box, acts.toArray(new Sheet.Action[0]));
    }

    // ---------- Wishlist with code lock ----------
    static boolean unlocked; private FrameLayout wishHost; private String wishFilter = "all";
    private static final String[][] WCAT = {{"gift", "Gifts"}, {"place", "Places"}, {"experience", "Experiences"}, {"buy", "To buy"}, {"other", "Other"}};

    private JSONObject settings() {
        JSONArray m = store.ensure("meta");
        for (int i = 0; i < m.length(); i++) { JSONObject o = m.optJSONObject(i); if (o != null && "settings".equals(o.optString("id"))) return o; }
        JSONObject n = new JSONObject(); put(n, "id", "settings"); m.put(n); return n;
    }

    void lock() { if (unlocked && wishHost != null) { unlocked = false; renderWish(); } }

    View wishlist() { wishHost = new FrameLayout(a); wishHost.setBackgroundColor(Theme.bg); renderWish(); return wishHost; }

    private void renderWish() {
        wishHost.removeAllViews();
        wishHost.addView(unlocked ? wishList() : lockView(), new FrameLayout.LayoutParams(-1, -1));
    }

    private View lockView() {
        LinearLayout c = new LinearLayout(a); c.setOrientation(LinearLayout.VERTICAL); c.setGravity(Gravity.CENTER); c.setPadding(dp(20), dp(20), dp(20), dp(100)); c.setMotionEventSplittingEnabled(true);
        TextView ic = text("🔒", 30, Theme.accent, false); ic.setGravity(Gravity.CENTER); ic.setBackground(card(Theme.fill, 36));
        c.addView(ic, new LinearLayout.LayoutParams(dp(72), dp(72)));
        TextView h = text("Private wishlist", 24, Theme.text, true); h.setGravity(Gravity.CENTER); h.setPadding(0, dp(18), 0, dp(4)); c.addView(h);
        String code = settings().optString("wishCode", "");
        if (code.isEmpty()) {
            { TextView s1 = text("Set a 4-digit code to protect it", 15, Theme.text2, false); s1.setGravity(Gravity.CENTER); c.addView(s1); }
            TextView b = text("Set Code", 16, Theme.onAccent, true); b.setGravity(Gravity.CENTER); b.setBackground(card(Theme.accent, 14));
            b.setOnClickListener(v -> codeSheet());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(180), dp(48)); lp.topMargin = dp(24); c.addView(b, lp);
            return c;
        }
        { TextView s2 = text("Enter the code to open it", 15, Theme.text2, false); s2.setGravity(Gravity.CENTER); c.addView(s2); }
        LinearLayout dots = new LinearLayout(a); dots.setGravity(Gravity.CENTER);
        View[] dv = new View[4];
        for (int i = 0; i < 4; i++) { dv[i] = new View(a); dv[i].setBackground(dot(false)); LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(dp(14), dp(14)); l.setMargins(dp(8), 0, dp(8), 0); dots.addView(dv[i], l); }
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, -2); dl.topMargin = dp(26); dl.bottomMargin = dp(26); c.addView(dots, dl);
        StringBuilder in = new StringBuilder(); boolean[] busy = {false};
        Runnable paint = () -> { for (int i = 0; i < 4; i++) dv[i].setBackground(dot(i < in.length())); };
        String[] keys = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "⌫"};
        for (int r = 0; r < 4; r++) {
            LinearLayout row = new LinearLayout(a); row.setMotionEventSplittingEnabled(true); row.setGravity(Gravity.CENTER);
            for (int k = 0; k < 3; k++) {
                String key = keys[r * 3 + k]; TextView t = text(key, 30, Theme.text, false); t.setGravity(Gravity.CENTER);
                if (!key.isEmpty()) { if (!key.equals("⌫")) t.setBackground(card(Theme.fill, 36));
                    t.setOnTouchListener((v, ev) -> { if (ev.getActionMasked() != MotionEvent.ACTION_DOWN && ev.getActionMasked() != MotionEvent.ACTION_POINTER_DOWN) return true; v.getParent().requestDisallowInterceptTouchEvent(true);
                        if (busy[0]) return true;
                        if (key.equals("⌫")) { if (in.length() > 0) in.setLength(in.length() - 1); paint.run(); return true; }
                        if (in.length() >= 4) return true; in.append(key); paint.run();
                        if (in.length() < 4) return true; busy[0] = true;
                        if (in.toString().equals(code)) ui.postDelayed(() -> { unlocked = true; renderWish(); }, 150);
                        else { dots.animate().translationX(dp(12)).setDuration(60).withEndAction(() -> dots.animate().translationX(-dp(12)).setDuration(90).withEndAction(() -> dots.animate().translationX(0).setDuration(60).withEndAction(() -> { in.setLength(0); paint.run(); busy[0] = false; }))); }
                    return true; }); }
                LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(dp(84), dp(84)); l.setMargins(dp(10), dp(7), dp(10), dp(7)); row.addView(t, l);
            }
            c.addView(row);
        }
        return c;
    }

    private GradientDrawable dot(boolean on) { GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.OVAL); if (on) g.setColor(Theme.accent); else g.setStroke(dp(2), Theme.text3); return g; }

    void codeSheet() {
        JSONObject st = settings(); String cur = st.optString("wishCode", "");
        LinearLayout box = new LinearLayout(a); box.setOrientation(LinearLayout.VERTICAL);
        EditText old = cur.isEmpty() ? null : Sheet.field(a, "Current code", "", false);
        EditText nw = Sheet.field(a, "New 4-digit code", "", false);
        EditText[] es = old == null ? new EditText[]{nw} : new EditText[]{old, nw};
        for (EditText e : es) { e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD); e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4)});
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(10); box.addView(e, lp); }
        Sheet.open(a, cur.isEmpty() ? "Set Code" : "Change Code", box, new Sheet.Action("Cancel", 0, null), new Sheet.Action("Save", 1, () -> {
            if (old != null && !old.getText().toString().equals(cur)) { Sheet.toast(a, "Current code isn't right"); return; }
            String n = nw.getText().toString(); if (n.length() != 4) { Sheet.toast(a, "The code needs 4 digits"); return; }
            put(st, "wishCode", n); store.save(); unlocked = false; if (onChanged != null) onChanged.run(); }));
    }

    private View wishList() {
        ScrollView[] sv = new ScrollView[1];
        LinearLayout col = scaffold("Wishlist", sv, () -> wishSheet(null));
        JSONArray all = store.list("wishes"); java.util.List<JSONObject> open = new java.util.ArrayList<>(), done = new java.util.ArrayList<>(); int openTotal = 0;
        for (int i = 0; i < all.length(); i++) { JSONObject o = all.optJSONObject(i); if (o == null) continue; if (!o.optBoolean("done")) openTotal++;
            if (!wishFilter.equals("all") && !wishFilter.equals(o.optString("category"))) continue; (o.optBoolean("done") ? done : open).add(o); }
        java.util.Collections.sort(open, (x, y) -> Long.compare(y.optLong("createdAt", 0), x.optLong("createdAt", 0)));
        java.util.Collections.sort(done, (x, y) -> Long.compare(y.optLong("doneAt", 0), x.optLong("doneAt", 0)));
        if (all.length() == 0) { TextView eh = text("Examples 2014 gone once you add a wish", 13, Theme.text3, true); eh.setAllCaps(true); eh.setPadding(dp(6), dp(4), 0, dp(8)); col.addView(eh); String[][] ex = {{"A cosy knitted scarf", "Soft, in dark green", "gift"}, {"Sunset picnic at the lake", "With her favourite snacks", "experience"}, {"The perfume she mentioned", "", "buy"}}; for (String[] e : ex) { JSONObject o = new JSONObject(); put(o, "demo", true); put(o, "title", e[0]); put(o, "description", e[1]); put(o, "category", e[2]); col.addView(wishRow(o)); } return sv[0]; }
        col.addView(text(openTotal + " open · " + (all.length() - openTotal) + " fulfilled", 13, Theme.text3, false));
        HorizontalScrollView hs = new HorizontalScrollView(a); hs.setHorizontalScrollBarEnabled(false); LinearLayout chips = new LinearLayout(a); hs.addView(chips);
        String[][] cats = new String[WCAT.length + 1][]; cats[0] = new String[]{"all", "All"}; System.arraycopy(WCAT, 0, cats, 1, WCAT.length);
        for (String[] ct : cats) { boolean on = ct[0].equals(wishFilter); TextView ch = text(ct[1], 14, on ? Theme.onAccent : Theme.text, true); ch.setPadding(dp(14), dp(8), dp(14), dp(8)); ch.setBackground(card(on ? Theme.accent : Theme.fill, 18));
            ch.setOnClickListener(v -> { wishFilter = ct[0]; renderWish(); }); LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2); l.rightMargin = dp(8); chips.addView(ch, l); }
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2); hl.topMargin = dp(12); hl.bottomMargin = dp(12); col.addView(hs, hl);
        for (JSONObject o : open) col.addView(wishRow(o));
        if (open.isEmpty() && done.isEmpty()) col.addView(text("No wishes in this category yet.", 15, Theme.text3, false));
        if (!done.isEmpty()) { TextView h = text("Fulfilled", 13, Theme.text3, true); h.setAllCaps(true); h.setLetterSpacing(0.06f); h.setPadding(dp(6), dp(22), 0, dp(8)); col.addView(h); for (JSONObject o : done) col.addView(wishRow(o)); }
        return sv[0];
    }

    private View wishRow(JSONObject o) {
        boolean dn = o.optBoolean("done");
        LinearLayout r = row(); r.setGravity(Gravity.TOP);
        TextView box = text(dn ? "✓" : "", 16, Theme.onAccent, true); box.setGravity(Gravity.CENTER);
        GradientDrawable bg = card(dn ? Theme.accent : Color.TRANSPARENT, 12); if (!dn) bg.setStroke(dp(2), Theme.text3); box.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(24), dp(24)); lp.rightMargin = dp(12); lp.topMargin = dp(2); r.addView(box, lp);
        box.setOnClickListener(v -> { if (o.optBoolean("demo")) { Sheet.toast(a, "Example 2014 add your own with +"); return; } put(o, "done", !dn); put(o, "doneAt", dn ? 0 : System.currentTimeMillis()); store.save(); renderWish(); Sheet.toast(a, dn ? "Moved back to open" : "Marked as fulfilled"); });
        LinearLayout tx = new LinearLayout(a); tx.setOrientation(LinearLayout.VERTICAL);
        TextView t = text(o.optString("title", ""), 16, dn ? Theme.text3 : Theme.text, true); if (dn) t.setPaintFlags(t.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG); tx.addView(t);
        String desc = o.optString("description", ""); if (!desc.isEmpty()) { TextView dd = text(desc, 14, Theme.text2, false); dd.setMaxLines(2); dd.setEllipsize(android.text.TextUtils.TruncateAt.END); tx.addView(dd); }
        String cat = ""; for (String[] c : WCAT) if (c[0].equals(o.optString("category"))) cat = c[1];
        String meta = (wishFilter.equals("all") ? cat : ""); String pr = o.optString("price", ""); if (!pr.isEmpty()) meta = meta.isEmpty() ? pr : meta + " · " + pr;
        if (!meta.isEmpty()) tx.addView(text(meta, 12, Theme.text3, false));
        r.addView(tx, new LinearLayout.LayoutParams(0, -2, 1));
        if (o.optJSONObject("image") != null) { ImageView th = rounded(10); LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(dp(54), dp(54)); il.leftMargin = dp(10); r.addView(th, il); image(th, o.optJSONObject("image"), dp(54)); }
        r.setOnClickListener(v -> { if (o.optBoolean("demo")) Sheet.toast(a, "Example 2014 add your own with +"); else wishSheet(o); });
        return r;
    }

    private void wishSheet(JSONObject o) {
        LinearLayout box = new LinearLayout(a); box.setOrientation(LinearLayout.VERTICAL);
        String[] labels = {"Wish", "Description", "Price"}; String[] keys = {"title", "description", "price"}; EditText[] et = new EditText[3];
        for (int i = 0; i < 3; i++) { et[i] = Sheet.field(a, labels[i], o == null ? "" : o.optString(keys[i], ""), i == 1); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(10); box.addView(et[i], lp); }
        String[] sel = {o == null ? (wishFilter.equals("all") ? "gift" : wishFilter) : o.optString("category", "other")};
        HorizontalScrollView hs = new HorizontalScrollView(a); hs.setHorizontalScrollBarEnabled(false); LinearLayout chips = new LinearLayout(a); hs.addView(chips); TextView[] cv = new TextView[WCAT.length];
        Runnable paint = () -> { for (int i = 0; i < cv.length; i++) { boolean on = WCAT[i][0].equals(sel[0]); cv[i].setTextColor(on ? Theme.onAccent : Theme.text); cv[i].setBackground(card(on ? Theme.accent : Theme.fill, 18)); } };
        for (int i = 0; i < WCAT.length; i++) { final int k = i; cv[i] = text(WCAT[i][1], 14, Theme.text, true); cv[i].setPadding(dp(14), dp(8), dp(14), dp(8)); cv[i].setOnClickListener(v -> { sel[0] = WCAT[k][0]; paint.run(); }); LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2); l.rightMargin = dp(8); chips.addView(cv[i], l); }
        paint.run(); box.addView(hs);
        java.util.List<Sheet.Action> acts = new java.util.ArrayList<>(); acts.add(new Sheet.Action("Cancel", 0, null));
        if (o != null) acts.add(new Sheet.Action("Delete", 2, () -> Sheet.confirm(a, "This can't be undone.", "Delete", () -> { store.remove("wishes", o); store.save(); renderWish(); })));
        acts.add(new Sheet.Action("Save", 1, () -> {
            String ti = et[0].getText().toString().trim(); if (ti.isEmpty()) { Sheet.toast(a, "Write the wish first"); return; }
            JSONObject w = o; if (w == null) { w = new JSONObject(); put(w, "id", java.util.UUID.randomUUID().toString()); put(w, "done", false); put(w, "createdAt", System.currentTimeMillis()); store.ensure("wishes").put(w); }
            put(w, "title", ti); put(w, "description", et[1].getText().toString().trim()); put(w, "price", et[2].getText().toString().trim()); put(w, "category", sel[0]); store.save(); renderWish(); }));
        Sheet.open(a, o == null ? "New wish" : "Wish", box, acts.toArray(new Sheet.Action[0]));
    }
}
