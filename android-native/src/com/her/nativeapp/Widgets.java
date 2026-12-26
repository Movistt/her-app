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
import android.view.View;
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
    private static final String[] DESIGNS = {"Auto", "White", "Black", "Clear, black text", "Clear, white text"};
    private static final String[] PHOTO_DESIGNS = {"Full", "White frame", "Round", "Heart", "Black frame"};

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
    static int design(Context c, int id, int type) { SharedPreferences p = prefs(c); int v = p.getInt("w" + id, p.getInt("type" + type, 0)); return v % 10 < designs(type).length ? v : 0; }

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
    /** A design number is the background (last digit) plus ten times the accent colour. */
    static final String[] ACCENTS = {"No colour", "Coral", "Rose", "Blue", "Green", "Sand"};
    private static final int[] ON_LIGHT = {0xFF000000, 0xFFD2553F, 0xFFB9566F, 0xFF3F6CAB, 0xFF457A57, 0xFF86693A};
    private static final int[] ON_DARK = {0xFFFFFFFF, 0xFFF08C7B, 0xFFE9A3B5, 0xFF93B7EA, 0xFF97C8A7, 0xFFDCC59C};

    static final class Look { boolean dark, clear; int bg, text, sub, line, accent, onAccent, chip; }
    static Look look(Context c, int design) {
        Look l = new Look(); int back = design % 10, tone = design / 10; if (tone >= ACCENTS.length) tone = 0;
        if (back == 0) {
            String mode = Theme.appearance(c);
            l.dark = mode.equals("dark") || (mode.equals("auto") && (c.getApplicationContext().getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES);
        } else l.dark = back == 2 || back == 4;
        l.clear = back >= 3;
        l.bg = l.dark ? 0xFF000000 : 0xFFFFFFFF; l.text = l.dark ? 0xFFFFFFFF : 0xFF000000;
        l.sub = l.clear ? (l.dark ? 0xCCFFFFFF : 0xB3000000) : l.dark ? 0xFF98989D : 0xFF6E6E73;
        l.line = l.dark ? 0x33FFFFFF : 0x24000000; l.chip = l.dark ? 0xFF242426 : 0xFFF2F2F4;
        l.accent = l.dark ? ON_DARK[tone] : ON_LIGHT[tone]; l.onAccent = l.dark ? 0xFF000000 : 0xFFFFFFFF;
        return l;
    }

    // ---- painting ----
    private static final Typeface THIN = Typeface.create("sans-serif-thin", Typeface.NORMAL), LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL);

    /** w and h in dp. */
    static Bitmap render(Context c, int type, int design, int w, int h) {
        float s = Math.min(c.getResources().getDisplayMetrics().density, (type == PHOTO ? 900f : 1200f) / Math.max(w, h));
        Bitmap b = Bitmap.createBitmap(Math.max(1, Math.round(w * s)), Math.max(1, Math.round(h * s)), Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b); cv.scale(s, s);
        Store st = new Store(c);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (type == PHOTO) photo(cv, p, st, design, w, h, s);
        else {
            Look l = look(c, design);
            if (!l.clear) { p.setColor(l.bg); cv.drawRoundRect(0, 0, w, h, 24, 24, p); }
            if (type == COUNT) count(cv, p, st, l, w, h);
            else if (type == COUNTDOWN) countdown(cv, p, st, l, w, h);
            else quickArt(cv, p, l, w, h);
        }
        return b;
    }

    private static void text(Canvas c, Paint p, String s, float x, float y, float size, int color, Typeface face, float maxW, Paint.Align align) {
        p.setStyle(Paint.Style.FILL); p.setColor(color); p.setTypeface(face); p.setTextAlign(align); p.setTextSize(fit(p, s, size, face, maxW));
        c.drawText(s, x, y, p);
    }

    /** The size at which the text still fits into maxW. */
    private static float fit(Paint p, String s, float size, Typeface face, float maxW) {
        p.setTypeface(face); p.setTextSize(size); float tw = p.measureText(s);
        return tw > maxW && maxW > 0 ? size * maxW / tw : size;
    }

    private static LocalDate date(String s) { try { return LocalDate.parse(s.trim()); } catch (Exception e) { return null; } }

    private static void count(Canvas c, Paint p, Store st, Look l, int w, int h) {
        LocalDate from = date(st.profile().optString("startDate", ""));
        if (from == null) { noDate(c, p, l, w, h); return; }
        long days = Math.max(0, ChronoUnit.DAYS.between(from, LocalDate.now()));
        number(c, p, l, w, h, String.valueOf(days), days == 1 ? "day" : "days", -1);
    }

    private static void countdown(Canvas c, Paint p, Store st, Look l, int w, int h) {
        JSONObject pr = st.profile();
        LocalDate from = date(pr.optString("anniversary", "")); if (from == null) from = date(pr.optString("startDate", ""));
        if (from == null) { noDate(c, p, l, w, h); return; }
        LocalDate today = LocalDate.now(), next = from.withYear(today.getYear());
        if (next.isBefore(today)) next = from.withYear(today.getYear() + 1);
        long days = ChronoUnit.DAYS.between(today, next);
        number(c, p, l, w, h, days == 0 ? "Today" : String.valueOf(days), days == 0 ? "anniversary" : days == 1 ? "day to go" : "days to go", Math.max(0.02f, Math.min(1f, 1f - days / 365f)));
    }

    private static void noDate(Canvas c, Paint p, Look l, int w, int h) {
        text(c, p, "Add your date in HER", w / 2f, h / 2f + 5, 14, l.sub, Typeface.DEFAULT, w - 24, Paint.Align.CENTER);
    }

    /** One fine number, one small word, and a hairline of progress when prog is not negative. */
    private static void number(Canvas c, Paint p, Look l, int w, int h, String num, String word, float prog) {
        int small = l.accent == l.text ? l.sub : l.accent;
        if (w > h * 1.5f) {
            float pad = 20, wordSize = h < 60 ? 14 : 16;
            boolean line = prog >= 0 && h >= 64;
            p.setTypeface(Typeface.DEFAULT); p.setTextSize(wordSize);
            float wordW = Math.min(p.measureText(word), w * 0.45f), room = w - 2 * pad - wordW - 10;
            float size = Math.min(h * (line ? 0.58f : 0.66f), 76);
            Typeface face = size >= 44 ? THIN : LIGHT;
            size = fit(p, num, size, face, room);
            float base = (line ? (h - 14) / 2f : h / 2f) + size * 0.355f;
            text(c, p, num, pad, base, size, l.text, face, room, Paint.Align.LEFT);
            float numW = p.measureText(num);
            text(c, p, word, pad + numW + 10, base, wordSize, small, Typeface.DEFAULT, wordW, Paint.Align.LEFT);
            if (line) bar(c, p, l, pad, h - 16, w - pad, prog);
        } else {
            boolean line = prog >= 0 && h >= 100;
            float size = Math.min(Math.min(h * 0.46f, w * 0.5f), 120);
            Typeface face = size >= 44 ? THIN : LIGHT;
            size = fit(p, num, size, face, w - 32);
            float digits = size * 0.71f, block = digits + 26 + (line ? 20 : 0), top = (h - block) / 2f;
            text(c, p, num, w / 2f, top + digits, size, l.text, face, w - 32, Paint.Align.CENTER);
            text(c, p, word, w / 2f, top + digits + 24, 14, small, Typeface.DEFAULT, w - 24, Paint.Align.CENTER);
            if (line) { float half = Math.min(w * 0.3f, 70); bar(c, p, l, w / 2f - half, top + digits + 43, w / 2f + half, prog); }
        }
    }

    private static void bar(Canvas c, Paint p, Look l, float x0, float y, float x1, float prog) {
        p.setStyle(Paint.Style.FILL); p.setColor(l.line); c.drawRoundRect(x0, y - 1, x1, y + 1, 1, 1, p);
        p.setColor(l.accent); c.drawRoundRect(x0, y - 1, x0 + (x1 - x0) * prog, y + 1, 1, 1, p);
    }

    private static void quickArt(Canvas c, Paint p, Look l, int w, int h) {
        boolean tall = h > w * 0.9f;
        quickButton(c, p, l, tall ? new RectF(0, 0, w, h / 2f) : new RectF(0, 0, w / 2f, h), true);
        quickButton(c, p, l, tall ? new RectF(0, h / 2f, w, h) : new RectF(w / 2f, 0, w, h), false);
        p.setStyle(Paint.Style.FILL); p.setColor(l.line);
        if (tall) c.drawRect(w * 0.25f, h / 2f - 0.5f, w * 0.75f, h / 2f + 0.5f, p); else c.drawRect(w / 2f - 0.5f, h * 0.28f, w / 2f + 0.5f, h * 0.72f, p);
    }

    private static void quickButton(Canvas c, Paint p, Look l, RectF r, boolean wish) {
        String label = wish ? "Wish" : "Letter"; float ix = r.centerX(), iy = r.centerY();
        if (r.height() > 80) { iy -= 12; text(c, p, label, r.centerX(), r.centerY() + 24, 14, l.text, Typeface.DEFAULT, r.width() - 16, Paint.Align.CENTER); }
        else if (r.width() >= 92) {
            p.setTypeface(Typeface.DEFAULT); p.setTextSize(15);
            float tw = p.measureText(label), x = r.centerX() - (20 + 10 + tw) / 2; ix = x + 10;
            text(c, p, label, x + 30, r.centerY() + 5.3f, 15, l.text, Typeface.DEFAULT, 0, Paint.Align.LEFT);
        }
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.5f); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(l.accent);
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
        if (b == null) { p.setColor(0xFF000000); c.drawRoundRect(0, 0, w, h, 24, 24, p); text(c, p, "Add pictures in HER", w / 2f, h / 2f + 5, 14, 0xFF98989D, Typeface.DEFAULT, w - 20, Paint.Align.CENTER); return; }
        if (design == 1 || design == 4) { // thin even frame
            p.setColor(design == 1 ? 0xFFFFFFFF : 0xFF000000); c.drawRoundRect(0, 0, w, h, 24, 24, p);
            Path in = new Path(); in.addRoundRect(8, 8, w - 8, h - 8, 16, 16, Path.Direction.CW);
            clipped(c, p, b, o, in, new RectF(8, 8, w - 8, h - 8));
        } else if (design == 2) {
            round(c, p, b, o, w / 2f, h / 2f, Math.min(w, h) / 2f);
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
        }
    }

    // ---- design chooser, used in the settings and when a widget is placed ----
    static LinearLayout chooser(Activity a, int type, int selected, java.util.function.IntConsumer onPick) {
        float d = a.getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(a); box.setOrientation(LinearLayout.VERTICAL);
        int pw = type == COUNT ? 160 : type == PHOTO ? 200 : 300, ph = type == COUNT ? 160 : type == PHOTO ? 200 : type == QUICK ? 80 : 96;
        ImageView prev = new ImageView(a); prev.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout stage = new FrameLayout(a);
        stage.addView(prev, new FrameLayout.LayoutParams(Math.round(pw * d), Math.round(ph * d), Gravity.CENTER));
        box.addView(stage, new LinearLayout.LayoutParams(-1, Math.round((ph + 36) * d)));
        HorizontalScrollView hs = new HorizontalScrollView(a); hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(a); hs.addView(chips);
        String[] names = designs(type); TextView[] cv = new TextView[names.length];
        View[] dots = new View[type == PHOTO ? 0 : ACCENTS.length];
        final int[] pick = {selected % 10, selected / 10};
        Runnable paint = () -> {
            int design = pick[0] + 10 * pick[1];
            boolean dark = type == PHOTO ? Theme.dark : look(a, design).dark;
            stage.setBackground(Sheet.rect(dark ? 0xFF2C2C2E : 0xFFDCDCE0, 20 * d));
            prev.setImageBitmap(render(a, type, design, pw, ph));
            for (int i = 0; i < cv.length; i++) { cv[i].setTextColor(i == pick[0] ? Theme.onAccent : Theme.text); cv[i].setBackground(Sheet.rect(i == pick[0] ? Theme.accent : Theme.fill, 18 * d)); }
            for (int i = 0; i < dots.length; i++) {
                android.graphics.drawable.GradientDrawable ring = Sheet.rect(0, 18 * d), dot = Sheet.rect((Theme.dark ? ON_DARK : ON_LIGHT)[i], 13 * d);
                if (i == pick[1]) ring.setStroke(Math.round(2 * d), Theme.text);
                android.graphics.drawable.LayerDrawable both = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{ring, dot});
                int in = Math.round(5 * d); both.setLayerInset(1, in, in, in, in); dots[i].setBackground(both);
            }
        };
        for (int i = 0; i < names.length; i++) {
            final int k = i; TextView t = new TextView(a); t.setText(names[i]); t.setTextSize(14); t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setPadding(Math.round(14 * d), Math.round(8 * d), Math.round(14 * d), Math.round(8 * d)); cv[i] = t;
            t.setOnClickListener(v -> { pick[0] = k; paint.run(); onPick.accept(pick[0] + 10 * pick[1]); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.rightMargin = Math.round(8 * d); chips.addView(t, lp);
        }
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2); hl.topMargin = Math.round(10 * d); box.addView(hs, hl);
        if (dots.length > 0) {
            LinearLayout row = new LinearLayout(a);
            for (int i = 0; i < dots.length; i++) {
                final int k = i; dots[i] = new View(a); dots[i].setContentDescription(ACCENTS[i]);
                dots[i].setOnClickListener(v -> { pick[1] = k; paint.run(); onPick.accept(pick[0] + 10 * pick[1]); });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Math.round(36 * d), Math.round(36 * d)); lp.rightMargin = Math.round(10 * d); row.addView(dots[i], lp);
            }
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2); rl.topMargin = Math.round(12 * d); box.addView(row, rl);
        }
        paint.run();
        return box;
    }

    static boolean pin(Context c, int type) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        return m.isRequestPinAppWidgetSupported() && m.requestPinAppWidget(new ComponentName(c, CLASSES[type]), null, null);
    }
}
