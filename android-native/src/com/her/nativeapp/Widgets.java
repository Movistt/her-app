package com.her.nativeapp;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.json.*;

/** Home screen widgets. Each one is painted into a bitmap of its exact size, so every design looks like the app. */
final class Widgets {
    static final int COUNT = 0, COUNTDOWN = 1, PHOTO = 2, QUICK = 3;
    static final String[] NAMES = {"Days together", "Countdown", "Photo", "Quick add"};
    static final Class<?>[] CLASSES = {Count.class, Countdown.class, Photo.class, Quick.class};
    private static final String[] DESIGNS = {"Auto", "Cream", "Night", "Coral", "Glass"};
    private static final String[] PHOTO_DESIGNS = {"Full", "Polaroid", "Round", "Heart"};

    static String[] designs(int type) { return type == PHOTO ? PHOTO_DESIGNS : DESIGNS; }

    public static class Base extends AppWidgetProvider {
        final int type;
        Base(int type) { this.type = type; }
        @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { for (int id : ids) update(c, m, id, type); schedule(c); }
        @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { update(c, m, id, type); }
        @Override public void onDeleted(Context c, int[] ids) { SharedPreferences.Editor e = prefs(c).edit(); for (int id : ids) e.remove("w" + id); e.apply(); }
        @Override public void onReceive(Context c, Intent i) {
            super.onReceive(c, i);
            String a = i.getAction();
            if (Intent.ACTION_TIME_CHANGED.equals(a) || Intent.ACTION_TIMEZONE_CHANGED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a) || "midnight".equals(a)) updateAll(c);
        }
    }
    public static final class Count extends Base { public Count() { super(COUNT); } }
    public static final class Countdown extends Base { public Countdown() { super(COUNTDOWN); } }
    public static final class Photo extends Base { public Photo() { super(PHOTO); } }
    public static final class Quick extends Base { public Quick() { super(QUICK); } }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("widgets", 0); }
    static int design(Context c, int id, int type) { SharedPreferences p = prefs(c); int v = p.getInt("w" + id, p.getInt("type" + type, 0)); return v < designs(type).length ? v : 0; }

    /** A design picked inside the app applies to every widget of that kind. */
    static void setTypeDesign(Context c, int type, int design) {
        SharedPreferences.Editor e = prefs(c).edit().putInt("type" + type, design);
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        for (int id : m.getAppWidgetIds(new ComponentName(c, CLASSES[type]))) e.remove("w" + id);
        e.apply(); updateAll(c);
    }

    static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        for (int t = 0; t < CLASSES.length; t++) for (int id : m.getAppWidgetIds(new ComponentName(c, CLASSES[t]))) update(c, m, id, t);
    }

    private static void schedule(Context c) {
        Calendar k = Calendar.getInstance(); k.add(Calendar.DAY_OF_YEAR, 1); k.set(Calendar.HOUR_OF_DAY, 0); k.set(Calendar.MINUTE, 0); k.set(Calendar.SECOND, 20);
        PendingIntent pi = PendingIntent.getBroadcast(c, 7, new Intent(c, Count.class).setAction("midnight"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).set(AlarmManager.RTC, k.getTimeInMillis(), pi);
    }

    static void update(Context c, AppWidgetManager m, int id, int type) {
        try {
            Bundle o = m.getAppWidgetOptions(id);
            boolean land = c.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
            int w = o.getInt(land ? AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH : AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH);
            int h = o.getInt(land ? AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT : AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT);
            if (w <= 0 || h <= 0) { w = type == COUNT ? 160 : 320; h = type == PHOTO ? 320 : type == COUNT ? 160 : 80; }
            boolean tall = type == QUICK && h > w * 0.9f;
            RemoteViews rv = new RemoteViews(c.getPackageName(), tall ? R.layout.widget_tall : R.layout.widget_wide);
            int design = design(c, id, type);
            rv.setImageViewBitmap(R.id.img, render(c, type, design, w, h));
            if (type == QUICK) {
                rv.setOnClickPendingIntent(R.id.first, quick(c, id * 2, "wish", design));
                rv.setOnClickPendingIntent(R.id.second, quick(c, id * 2 + 1, "letter", design));
            } else {
                PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                rv.setOnClickPendingIntent(R.id.first, open); rv.setOnClickPendingIntent(R.id.second, open);
            }
            m.updateAppWidget(id, rv);
        } catch (Exception e) { android.util.Log.e("HER", "widget", e); }
    }

    private static PendingIntent quick(Context c, int req, String kind, int design) {
        Intent i = new Intent(c, QuickActivity.class).setAction(kind).putExtra("design", design)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        // mutable so the launcher can tell us where the button sits (the card grows from there)
        int mutable = Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0;
        return PendingIntent.getActivity(c, req, i, PendingIntent.FLAG_UPDATE_CURRENT | mutable);
    }

    // ---- colours ----
    static final class Look { int bg, text, sub, accent, chip, onChip; }
    static Look look(Context c, int design) {
        Look l = new Look();
        if (design == 0) {
            String mode = Theme.appearance(c);
            boolean dark = mode.equals("dark") || (mode.equals("auto") && (c.getApplicationContext().getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES);
            design = dark ? 2 : 1;
        }
        switch (design) {
            case 2: l.bg = 0xFF15120F; l.text = 0xFFF3EBE3; l.sub = 0xFFA89C92; l.accent = 0xFFEE7B69; l.chip = 0xFF2A2420; l.onChip = 0xFFF3EBE3; break;
            case 3: l.bg = 0xFFE8735F; l.text = 0xFFFFFFFF; l.sub = 0xDDFFFFFF; l.accent = 0xFFFFFFFF; l.chip = 0x33FFFFFF; l.onChip = 0xFFFFFFFF; break;
            case 4: l.bg = 0x73000000; l.text = 0xFFFFFFFF; l.sub = 0xCCFFFFFF; l.accent = 0xFFFFFFFF; l.chip = 0x40FFFFFF; l.onChip = 0xFFFFFFFF; break;
            default: l.bg = 0xFFFBF6EF; l.text = 0xFF2B221C; l.sub = 0xFF7C6F66; l.accent = 0xFFE5705E; l.chip = 0x1A785C42; l.onChip = 0xFF2B221C;
        }
        return l;
    }

    // ---- painting ----
    /** w and h in dp. */
    static Bitmap render(Context c, int type, int design, int w, int h) {
        float s = Math.min(c.getResources().getDisplayMetrics().density, 900f / Math.max(w, h));
        Bitmap b = Bitmap.createBitmap(Math.max(1, Math.round(w * s)), Math.max(1, Math.round(h * s)), Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b); cv.scale(s, s);
        Store st = new Store(c);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (type == PHOTO) photo(cv, p, st, design, w, h, s);
        else {
            Look l = look(c, design);
            p.setColor(l.bg); cv.drawRoundRect(0, 0, w, h, 24, 24, p);
            if (type == COUNT) count(cv, p, st, l, w, h, s);
            else if (type == COUNTDOWN) countdown(cv, p, st, l, w, h);
            else quickArt(cv, p, l, w, h);
        }
        return b;
    }

    private static void text(Canvas c, Paint p, String s, float x, float y, float size, int color, boolean bold, float maxW, Paint.Align align) {
        p.setStyle(Paint.Style.FILL); p.setColor(color); p.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT); p.setTextAlign(align); p.setTextSize(size);
        float tw = p.measureText(s); if (tw > maxW && maxW > 0) p.setTextSize(size * maxW / tw);
        c.drawText(s, x, y, p);
    }

    private static LocalDate date(String s) { try { return LocalDate.parse(s.trim()); } catch (Exception e) { return null; } }

    private static void count(Canvas c, Paint p, Store st, Look l, int w, int h, float scale) {
        JSONObject pr = st.profile();
        LocalDate from = date(pr.optString("startDate", ""));
        String name = pr.optString("nickname", ""); if (name.isEmpty()) name = pr.optString("name", "");
        String num = from == null ? "♡" : String.format(Locale.UK, "%,d", Math.max(0, ChronoUnit.DAYS.between(from, LocalDate.now())));
        String cap = from == null ? "Add your date in HER" : "DAYS TOGETHER";
        JSONObject ph = pr.optJSONObject("photo");
        Bitmap face = load(st, ph, 320);
        boolean wide = w > h * 1.5f;
        float cx = w / 2f, numSize = Math.min(h * (wide ? 0.42f : 0.27f), w * 0.3f);
        if (wide) {
            float r = face != null ? Math.min(h * 0.36f, w * 0.17f) : 0;
            float left = 18;
            if (face != null) { round(c, p, face, ph, 16 + r, h / 2f, r); left = 16 + r * 2 + 14; }
            float room = w - left - 12;
            text(c, p, num, left, h * 0.5f + numSize * 0.12f, numSize, l.accent, true, room, Paint.Align.LEFT);
            text(c, p, (from == null ? cap : "days" + (name.isEmpty() ? " together" : " with " + name)), left, h * 0.5f + numSize * 0.12f + 18, 13, l.sub, false, room, Paint.Align.LEFT);
        } else {
            boolean showFace = face != null && h >= 110;
            float r = showFace ? Math.min(w, h) * 0.17f : 0;
            float block = (showFace ? r * 2 + 8 : 0) + numSize + 20, top = (h - block) / 2f;
            if (showFace) { round(c, p, face, ph, cx, top + r, r); top += r * 2 + 8; }
            text(c, p, num, cx, top + numSize * 0.85f, numSize, l.accent, true, w - 16, Paint.Align.CENTER);
            text(c, p, cap, cx, top + numSize * 0.85f + 19, 11, l.sub, true, w - 16, Paint.Align.CENTER);
        }
    }

    private static void countdown(Canvas c, Paint p, Store st, Look l, int w, int h) {
        JSONObject pr = st.profile();
        LocalDate from = date(pr.optString("anniversary", "")); if (from == null) from = date(pr.optString("startDate", ""));
        if (from == null) { text(c, p, "Add your date in HER", w / 2f, h / 2f + 5, 14, l.sub, false, w - 20, Paint.Align.CENTER); return; }
        LocalDate today = LocalDate.now(), next = from.withYear(today.getYear());
        if (next.isBefore(today)) next = from.withYear(today.getYear() + 1);
        long days = ChronoUnit.DAYS.between(today, next); int years = next.getYear() - from.getYear();
        String title = years <= 0 ? "Anniversary" : ordinal(years) + " anniversary";
        String when = next.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM", Locale.UK));
        String num = days == 0 ? "Today" : String.valueOf(days);
        float prog = Math.max(0.02f, Math.min(1f, 1f - days / 365f));
        if (w > h * 1.5f) {
            float big = Math.min(h * 0.44f, w * 0.17f);
            p.setTypeface(Typeface.DEFAULT_BOLD); p.setTextSize(big);
            float nw = Math.min(p.measureText(num), w * 0.4f);
            float mid = h / 2f - (h > 70 ? 4 : 0);
            text(c, p, num, 18, mid + big * 0.35f, big, l.accent, true, w * 0.4f, Paint.Align.LEFT);
            float left = 18 + nw + 12, room = w - left - 14;
            text(c, p, days == 0 ? title : (days == 1 ? "day until" : "days until"), left, mid - 3, 13, l.sub, false, room, Paint.Align.LEFT);
            text(c, p, days == 0 ? when : title, left, mid + 15, 15, l.text, true, room, Paint.Align.LEFT);
            if (h > 70) bar(c, p, l, 18, h - 16, w - 18, prog);
        } else {
            float big = Math.min(h * 0.3f, w * 0.3f);
            text(c, p, title.toUpperCase(Locale.UK), w / 2f, h * 0.22f + 4, 11, l.sub, true, w - 20, Paint.Align.CENTER);
            text(c, p, num, w / 2f, h * 0.5f + big * 0.3f, big, l.accent, true, w - 20, Paint.Align.CENTER);
            text(c, p, days == 0 ? when : (days == 1 ? "day" : "days") + " · " + when, w / 2f, h * 0.5f + big * 0.3f + 20, 13, l.text, false, w - 20, Paint.Align.CENTER);
            if (h >= 130) bar(c, p, l, w * 0.18f, h - 18, w * 0.82f, prog);
        }
    }

    private static void bar(Canvas c, Paint p, Look l, float x0, float y, float x1, float prog) {
        p.setStyle(Paint.Style.FILL); p.setColor(l.chip); c.drawRoundRect(x0, y - 3, x1, y + 3, 3, 3, p);
        p.setColor(l.accent); c.drawRoundRect(x0, y - 3, x0 + (x1 - x0) * prog, y + 3, 3, 3, p);
    }

    private static String ordinal(int n) { String[] s = {"th", "st", "nd", "rd"}; int v = n % 100; int i = (v - 20) % 10; return n + (i >= 0 && i < 4 ? s[i] : v < 4 ? s[v] : s[0]); }

    private static void quickArt(Canvas c, Paint p, Look l, int w, int h) {
        boolean tall = h > w * 0.9f; float m = Math.min(10, h * 0.1f);
        RectF a = tall ? new RectF(m, m, w - m, h / 2f - m / 2) : new RectF(m, m, w / 2f - m / 2, h - m);
        RectF b = tall ? new RectF(m, h / 2f + m / 2, w - m, h - m) : new RectF(w / 2f + m / 2, m, w - m, h - m);
        quickButton(c, p, l, a, true); quickButton(c, p, l, b, false);
    }

    private static void quickButton(Canvas c, Paint p, Look l, RectF r, boolean wish) {
        p.setStyle(Paint.Style.FILL); p.setColor(l.chip); c.drawRoundRect(r, 18, 18, p);
        boolean stacked = r.height() > 80;
        String label = wish ? "New wish" : "New letter";
        p.setTypeface(Typeface.DEFAULT_BOLD); p.setTextSize(14);
        float ix, iy, icon = 11;
        boolean labelFits = stacked || r.width() >= 96;
        if (stacked) { ix = r.centerX(); iy = r.centerY() - 12; text(c, p, label, r.centerX(), r.centerY() + 22, 14, l.onChip, true, r.width() - 8, Paint.Align.CENTER); }
        else if (labelFits) {
            float tw = Math.min(p.measureText(label), r.width() - 40), total = icon * 2 + 8 + tw, x = r.centerX() - total / 2;
            ix = x + icon; iy = r.centerY(); text(c, p, label, x + icon * 2 + 8, r.centerY() + 5, 14, l.onChip, true, tw, Paint.Align.LEFT);
        } else { ix = r.centerX(); iy = r.centerY(); }
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(l.accent);
        if (wish) { c.drawLine(ix - 8, iy, ix + 8, iy, p); c.drawLine(ix, iy - 8, ix, iy + 8, p); }
        else { c.drawRoundRect(ix - 10, iy - 7, ix + 10, iy + 7, 3, 3, p); Path f = new Path(); f.moveTo(ix - 9, iy - 5); f.lineTo(ix, iy + 1); f.lineTo(ix + 9, iy - 5); c.drawPath(f, p); }
        p.setStyle(Paint.Style.FILL);
    }

    // ---- pictures ----
    private static Bitmap load(Store st, JSONObject image, int want) {
        java.io.File f = st.imageFile(image); if (f == null || !f.exists()) return null;
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o);
        int s = 1; while (Math.min(o.outWidth, o.outHeight) / (s * 2) >= want) s *= 2;
        o.inJustDecodeBounds = false; o.inSampleSize = s;
        return BitmapFactory.decodeFile(f.getPath(), o);
    }

    private static void round(Canvas c, Paint p, Bitmap b, JSONObject crop, float cx, float cy, float r) {
        Path circle = new Path(); circle.addCircle(cx, cy, r, Path.Direction.CW);
        clipped(c, p, b, crop, circle, new RectF(cx - r, cy - r, cx + r, cy + r));
    }

    /** Draws the picture inside any shape with smooth edges. */
    private static void clipped(Canvas c, Paint p, Bitmap b, JSONObject crop, Path shape, RectF dst) {
        int save = c.saveLayer(dst, null);
        p.setStyle(Paint.Style.FILL); p.setColor(0xFF000000); c.drawPath(shape, p);
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        c.saveLayer(dst, p); p.setXfermode(null); BoardView.drawCrop(c, p, b, dst, crop); c.restore();
        c.restoreToCount(save);
    }

    private static void photo(Canvas c, Paint p, Store st, int design, int w, int h, float scale) {
        List<JSONObject> pics = new ArrayList<>(); JSONArray all = st.list("photos");
        for (int i = 0; i < all.length(); i++) { JSONObject o = all.optJSONObject(i); if (o != null && o.optJSONObject("image") != null) pics.add(o); }
        JSONObject o = pics.isEmpty() ? null : pics.get((int) Math.floorMod(LocalDate.now().toEpochDay(), (long) pics.size()));
        Bitmap b = o == null ? null : load(st, o.optJSONObject("image"), Math.round(Math.max(w, h) * scale));
        if (b == null) { p.setColor(0xFF231E1A); c.drawRoundRect(0, 0, w, h, 24, 24, p); text(c, p, "Add pictures in HER", w / 2f, h / 2f + 5, 14, 0xFFA89C92, false, w - 20, Paint.Align.CENTER); return; }
        String caption = o.optString("caption", "");
        if (design == 1) { // polaroid
            p.setColor(0xFFFDFAF5); c.drawRoundRect(0, 0, w, h, 14, 14, p);
            float m = Math.max(6, Math.min(w, h) * 0.05f), bottom = Math.max(m, Math.min(36, h * 0.17f));
            BoardView.drawCrop(c, p, b, new RectF(m, m, w - m, h - bottom - (caption.isEmpty() ? 0 : 4)), o);
            if (!caption.isEmpty()) text(c, p, caption, w / 2f, h - bottom / 2f + 4, 13, 0xFF4A3D33, false, w - 2 * m, Paint.Align.CENTER);
        } else if (design == 2) {
            float r = Math.min(w, h) / 2f - 4;
            p.setColor(0xFFFFFFFF); c.drawCircle(w / 2f, h / 2f, r + 4, p); round(c, p, b, o, w / 2f, h / 2f, r);
        } else if (design == 3) {
            float z = Math.min(w, h), x = (w - z) / 2f, y = (h - z) / 2f;
            Path heart = new Path();
            heart.moveTo(x + z * .5f, y + z * .93f);
            heart.cubicTo(x + z * .12f, y + z * .66f, x, y + z * .47f, x, y + z * .30f);
            heart.cubicTo(x, y + z * .02f, x + z * .37f, y - z * .02f, x + z * .5f, y + z * .22f);
            heart.cubicTo(x + z * .63f, y - z * .02f, x + z, y + z * .02f, x + z, y + z * .30f);
            heart.cubicTo(x + z, y + z * .47f, x + z * .88f, y + z * .66f, x + z * .5f, y + z * .93f);
            clipped(c, p, b, o, heart, new RectF(x, y, x + z, y + z));
        } else {
            Path all4 = new Path(); all4.addRoundRect(0, 0, w, h, 24, 24, Path.Direction.CW);
            clipped(c, p, b, o, all4, new RectF(0, 0, w, h));
            if (!caption.isEmpty()) {
                p.setShader(new LinearGradient(0, h - 52, 0, h, 0x00000000, 0x99000000, Shader.TileMode.CLAMP));
                c.save(); c.clipRect(0, h - 52, w, h); c.drawRoundRect(0, 0, w, h, 24, 24, p); c.restore(); p.setShader(null);
                text(c, p, caption, 14, h - 14, 14, 0xFFFFFFFF, true, w - 28, Paint.Align.LEFT);
            }
        }
    }

    // ---- design chooser, used in the settings and when a widget is placed ----
    static LinearLayout chooser(Activity a, int type, int selected, java.util.function.IntConsumer onPick) {
        float d = a.getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(a); box.setOrientation(LinearLayout.VERTICAL);
        int pw = type == COUNT ? 160 : type == PHOTO ? 200 : 300, ph = type == COUNT ? 160 : type == PHOTO ? 200 : type == QUICK ? 80 : 96;
        ImageView prev = new ImageView(a); prev.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout stage = new FrameLayout(a); stage.setBackground(Sheet.rect(Theme.dark ? 0xFF3A322C : 0xFFD9CCBC, 20 * d));
        stage.addView(prev, new FrameLayout.LayoutParams(Math.round(pw * d), Math.round(ph * d), Gravity.CENTER));
        box.addView(stage, new LinearLayout.LayoutParams(-1, Math.round((ph + 36) * d)));
        HorizontalScrollView hs = new HorizontalScrollView(a); hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(a); hs.addView(chips);
        String[] names = designs(type); TextView[] cv = new TextView[names.length];
        java.util.function.IntConsumer paint = sel -> {
            prev.setImageBitmap(render(a, type, sel, pw, ph));
            for (int i = 0; i < cv.length; i++) { cv[i].setTextColor(i == sel ? Theme.onAccent : Theme.text); cv[i].setBackground(Sheet.rect(i == sel ? Theme.accent : Theme.fill, 18 * d)); }
        };
        for (int i = 0; i < names.length; i++) {
            final int k = i; TextView t = new TextView(a); t.setText(names[i]); t.setTextSize(14); t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setPadding(Math.round(14 * d), Math.round(8 * d), Math.round(14 * d), Math.round(8 * d)); cv[i] = t;
            t.setOnClickListener(v -> { paint.accept(k); onPick.accept(k); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.rightMargin = Math.round(8 * d); chips.addView(t, lp);
        }
        paint.accept(selected);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2); hl.topMargin = Math.round(10 * d); box.addView(hs, hl);
        return box;
    }

    static boolean pin(Context c, int type) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        return m.isRequestPinAppWidgetSupported() && m.requestPinAppWidget(new ComponentName(c, CLASSES[type]), null, null);
    }
}
