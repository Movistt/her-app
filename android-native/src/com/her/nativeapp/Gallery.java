package com.her.nativeapp;

import android.Manifest;
import android.app.Activity;
import android.content.ContentUris;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.util.LruCache;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** The app's own picker: a full-screen page with the phone's pictures and the decorations, switchable at the top. */
final class Gallery extends FrameLayout {
    static Gallery current;
    static final int REQ = 11;

    private final Activity a; private final float d; private final boolean decos;
    private final Consumer<Uri> onPicture; private final Consumer<String> onDeco;
    private final ArrayList<Uri> uris = new ArrayList<>();
    private final ExecutorService pool = Executors.newFixedThreadPool(3);
    private final LruCache<Uri, Bitmap> cache = new LruCache<>(120);
    private final FrameLayout body; private TextView tabPic, tabDeco; private boolean showDeco;

    static void show(Activity a, boolean decos, Consumer<Uri> onPicture, Consumer<String> onDeco) {
        dismiss();
        ViewGroup root = a.findViewById(android.R.id.content);
        Gallery g = new Gallery(a, decos, onPicture, onDeco); current = g;
        root.addView(g, new FrameLayout.LayoutParams(-1, -1));
        g.setTranslationY(root.getHeight()); g.animate().translationY(0).setDuration(260).setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start();
    }

    static boolean dismiss() {
        Gallery g = current; if (g == null) return false;
        current = null;
        g.animate().translationY(g.getHeight()).setDuration(200).withEndAction(() -> { if (g.getParent() != null) ((ViewGroup) g.getParent()).removeView(g); g.pool.shutdown(); }).start();
        return true;
    }

    static void permissionResult() { if (current != null) current.load(); }

    private Gallery(Activity a, boolean decos, Consumer<Uri> onPicture, Consumer<String> onDeco) {
        super(a); this.a = a; this.decos = decos; this.onPicture = onPicture; this.onDeco = onDeco; d = a.getResources().getDisplayMetrics().density;
        setBackgroundColor(Theme.bg); setClickable(true);
        LinearLayout col = new LinearLayout(a); col.setOrientation(LinearLayout.VERTICAL);
        // header: close, switch
        FrameLayout head = new FrameLayout(a);
        TextView close = t("✕", 20, Theme.text, true); close.setGravity(Gravity.CENTER); close.setBackground(Sheet.rect(Theme.fill, dp(20)));
        close.setOnClickListener(v -> dismiss());
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER_VERTICAL | Gravity.START); cl.leftMargin = dp(16); head.addView(close, cl);
        if (decos) {
            LinearLayout seg = new LinearLayout(a); seg.setBackground(Sheet.rect(Theme.fill, dp(20))); seg.setPadding(dp(3), dp(3), dp(3), dp(3));
            tabPic = t("Pictures", 15, Theme.text, true); tabDeco = t("Decorations", 15, Theme.text, true);
            for (TextView x : new TextView[]{tabPic, tabDeco}) { x.setGravity(Gravity.CENTER); x.setPadding(dp(16), dp(7), dp(16), dp(7)); seg.addView(x); }
            tabPic.setOnClickListener(v -> tab(false)); tabDeco.setOnClickListener(v -> tab(true));
            head.addView(seg, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        } else {
            TextView ti = t("Choose a picture", 17, Theme.text, true); head.addView(ti, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        }
        col.addView(head, new LinearLayout.LayoutParams(-1, dp(64)));
        body = new FrameLayout(a); col.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        addView(col, new FrameLayout.LayoutParams(-1, -1));
        setOnApplyWindowInsetsListener((v, ins) -> { col.setPadding(0, ins.getSystemWindowInsetTop(), 0, ins.getSystemWindowInsetBottom()); return ins; });
        tab(false);
    }

    private int dp(float v) { return Math.round(v * d); }
    private TextView t(String s, float sp, int c, boolean bold) { TextView x = new TextView(a); x.setText(s); x.setTextSize(sp); x.setTextColor(c); if (bold) x.setTypeface(Typeface.DEFAULT_BOLD); return x; }

    private void tab(boolean deco) {
        showDeco = deco; body.removeAllViews();
        if (decos) {
            tabPic.setBackground(deco ? null : Sheet.rect(Theme.accent, dp(17))); tabPic.setTextColor(deco ? Theme.text2 : Theme.onAccent);
            tabDeco.setBackground(deco ? Sheet.rect(Theme.accent, dp(17)) : null); tabDeco.setTextColor(deco ? Theme.onAccent : Theme.text2);
        }
        if (deco) decoGrid(); else load();
    }

    private boolean allowed() {
        if (Build.VERSION.SDK_INT >= 33) return a.checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED;
        return a.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private void load() {
        if (showDeco) return;
        body.removeAllViews();
        if (!allowed()) {
            LinearLayout box = new LinearLayout(a); box.setOrientation(LinearLayout.VERTICAL); box.setGravity(Gravity.CENTER); box.setPadding(dp(40), 0, dp(40), dp(60));
            TextView m = t("HER needs access to your pictures to show them here.", 16, Theme.text2, false); m.setGravity(Gravity.CENTER); box.addView(m);
            TextView b = t("Allow access", 16, Theme.onAccent, true); b.setGravity(Gravity.CENTER); b.setBackground(Sheet.rect(Theme.accent, dp(22)));
            b.setOnClickListener(v -> a.requestPermissions(Build.VERSION.SDK_INT >= 33 ? new String[]{Manifest.permission.READ_MEDIA_IMAGES} : new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, REQ));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(180), dp(46)); lp.topMargin = dp(18); box.addView(b, lp);
            body.addView(box, new FrameLayout.LayoutParams(-1, -1)); return;
        }
        GridView g = grid(3); body.addView(g, new FrameLayout.LayoutParams(-1, -1));
        TextView empty = t("No pictures found", 16, Theme.text2, false); empty.setGravity(Gravity.CENTER); empty.setVisibility(GONE); body.addView(empty, new FrameLayout.LayoutParams(-1, -1));
        pool.execute(() -> {
            ArrayList<Uri> out = new ArrayList<>();
            try (android.database.Cursor c = a.getContentResolver().query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, new String[]{MediaStore.Images.Media._ID}, null, null, MediaStore.Images.Media.DATE_ADDED + " DESC")) {
                while (c != null && c.moveToNext() && out.size() < 1500) out.add(ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c.getLong(0)));
            } catch (Exception ignored) {}
            a.runOnUiThread(() -> { if (showDeco) return; uris.clear(); uris.addAll(out); g.setAdapter(new PicAdapter()); empty.setVisibility(out.isEmpty() ? VISIBLE : GONE); });
        });
    }

    private GridView grid(int cols) {
        GridView g = new GridView(a); g.setNumColumns(cols); g.setHorizontalSpacing(dp(3)); g.setVerticalSpacing(dp(3)); g.setPadding(dp(3), 0, dp(3), dp(8)); g.setClipToPadding(false);
        g.setSelector(new android.graphics.drawable.ColorDrawable(0)); g.setOverScrollMode(OVER_SCROLL_NEVER); return g;
    }

    private final class PicAdapter extends BaseAdapter {
        public int getCount() { return uris.size(); }
        public Object getItem(int i) { return uris.get(i); }
        public long getItemId(int i) { return i; }
        public View getView(int i, View v, ViewGroup parent) {
            Square s = v instanceof Square ? (Square) v : new Square(a);
            Uri u = uris.get(i); s.setTag(u); s.setBackgroundColor(Theme.fill); s.setImageBitmap(null);
            Bitmap b = cache.get(u);
            if (b != null) s.setImageBitmap(b);
            else pool.execute(() -> { Bitmap bb = thumb(u); if (bb == null) return; cache.put(u, bb); s.post(() -> { if (u.equals(s.getTag())) s.setImageBitmap(bb); }); });
            s.setOnClickListener(x -> { Consumer<Uri> cb = onPicture; dismiss(); if (cb != null) cb.accept(u); });
            return s;
        }
    }

    private Bitmap thumb(Uri u) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
            try (java.io.InputStream in = a.getContentResolver().openInputStream(u)) { BitmapFactory.decodeStream(in, null, o); }
            int s = 1; while (o.outWidth / (s * 2) >= 300) s *= 2;
            o.inJustDecodeBounds = false; o.inSampleSize = s; o.inPreferredConfig = Bitmap.Config.RGB_565;
            try (java.io.InputStream in = a.getContentResolver().openInputStream(u)) { return BitmapFactory.decodeStream(in, null, o); }
        } catch (Exception e) { return null; }
    }

    private void decoGrid() {
        GridView g = grid(2); g.setPadding(dp(16), dp(4), dp(16), dp(16)); g.setHorizontalSpacing(dp(12)); g.setVerticalSpacing(dp(12));
        g.setAdapter(new BaseAdapter() {
            public int getCount() { return Deco.TYPES.length; }
            public Object getItem(int i) { return i; }
            public long getItemId(int i) { return i; }
            public View getView(int i, View v, ViewGroup p) {
                LinearLayout cell = new LinearLayout(a); cell.setOrientation(LinearLayout.VERTICAL); cell.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.setBackground(Sheet.rect(0xFF000000, dp(16))); cell.setPadding(dp(8), dp(12), dp(8), dp(12));
                Preview pv = new Preview(a, Deco.TYPES[i]); cell.addView(pv, new LinearLayout.LayoutParams(-1, dp(110)));
                TextView n = t(Deco.NAMES[i], 14, 0xFFF3EBE3, true); n.setGravity(Gravity.CENTER); n.setPadding(0, dp(8), 0, 0); cell.addView(n);
                String type = Deco.TYPES[i];
                cell.setOnClickListener(x -> { Consumer<String> cb = onDeco; dismiss(); if (cb != null) cb.accept(type); });
                return cell;
            }
        });
        body.addView(g, new FrameLayout.LayoutParams(-1, -1));
    }

    /** a square picture cell */
    private static final class Square extends ImageView {
        Square(Activity a) { super(a); setScaleType(ScaleType.CENTER_CROP); }
        @Override protected void onMeasure(int w, int h) { super.onMeasure(w, w); setMeasuredDimension(getMeasuredWidth(), getMeasuredWidth()); }
    }

    /** a decoration drawn to fit */
    private static final class Preview extends View {
        private final String type;
        Preview(Activity a, String type) { super(a); this.type = type; }
        @Override protected void onDraw(Canvas c) {
            float w = Deco.w(type), h = Deco.h(type), s = Math.min(getWidth() / w, getHeight() / h) * 0.92f;
            c.translate((getWidth() - w * s) / 2, (getHeight() - h * s) / 2); c.scale(s, s); Deco.draw(c, type, w, h);
        }
    }
}
