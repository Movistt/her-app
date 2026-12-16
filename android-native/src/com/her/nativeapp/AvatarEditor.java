package com.her.nativeapp;

import android.app.Activity;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;

/** The app's own crop page for the round Home picture: drag and pinch, the circle shows what stays. */
final class AvatarEditor extends FrameLayout {
    static AvatarEditor current;
    private final Activity a; private final float d;
    private float z = 1, fx = .5f, fy = .5f; private Bitmap bmp;

    static boolean dismiss() {
        AvatarEditor g = current; if (g == null) return false;
        current = null;
        g.animate().alpha(0).setDuration(160).withEndAction(() -> { if (g.getParent() != null) ((ViewGroup) g.getParent()).removeView(g); }).start();
        return true;
    }

    static void show(Activity a, Store st, JSONObject photo, Runnable onSave) {
        dismiss();
        ViewGroup root = a.findViewById(android.R.id.content);
        AvatarEditor e = new AvatarEditor(a, st, photo, onSave); current = e;
        root.addView(e, new FrameLayout.LayoutParams(-1, -1));
        e.setAlpha(0); e.animate().alpha(1).setDuration(180).start();
    }

    private int dp(float v) { return Math.round(v * d); }

    private AvatarEditor(Activity a, Store st, JSONObject photo, Runnable onSave) {
        super(a); this.a = a; d = a.getResources().getDisplayMetrics().density;
        setBackgroundColor(Theme.bg); setClickable(true);
        z = Math.max(1f, (float) photo.optDouble("cz", 1)); fx = (float) photo.optDouble("fx", .5); fy = (float) photo.optDouble("fy", .5);
        LinearLayout col = new LinearLayout(a); col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout mid = new LinearLayout(a); mid.setOrientation(LinearLayout.VERTICAL); mid.setGravity(Gravity.CENTER_HORIZONTAL); mid.setPadding(dp(28), dp(20), dp(28), dp(20));
        TextView title = new TextView(a); title.setText("Choose the crop"); title.setTextSize(22); title.setTypeface(Typeface.DEFAULT_BOLD); title.setTextColor(Theme.text); mid.addView(title);
        TextView hint = new TextView(a); hint.setText("Drag and pinch the picture. The circle is what stays."); hint.setTextSize(13); hint.setTextColor(Theme.text2); hint.setPadding(0, dp(4), 0, dp(18)); hint.setGravity(Gravity.CENTER); mid.addView(hint);
        Crop crop = new Crop(a); mid.addView(crop, new LinearLayout.LayoutParams(-1, -2));
        col.addView(mid, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout bar = new LinearLayout(a); bar.setPadding(dp(20), dp(8), dp(20), dp(14));
        TextView left = btn("Cancel", false), right = btn("Save", true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1); lp.rightMargin = dp(6); bar.addView(left, lp);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, dp(48), 1); rp.leftMargin = dp(6); bar.addView(right, rp);
        col.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        addView(col, new FrameLayout.LayoutParams(-1, -1));
        setOnApplyWindowInsetsListener((v, ins) -> { col.setPadding(0, ins.getSystemWindowInsetTop(), 0, ins.getSystemWindowInsetBottom()); return ins; });
        left.setOnClickListener(v -> dismiss());
        right.setOnClickListener(v -> {
            try { photo.put("cz", Math.round(z * 100) / 100.0); photo.put("fx", Math.round(fx * 1000) / 1000.0); photo.put("fy", Math.round(fy * 1000) / 1000.0); } catch (Exception ignored) {}
            dismiss(); if (onSave != null) onSave.run();
        });
        java.io.File f = st.imageFile(photo);
        if (f != null) new Thread(() -> {
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o);
            int s = 1; while (o.outWidth / (s * 2) >= 1100) s *= 2;
            o.inJustDecodeBounds = false; o.inSampleSize = s;
            Bitmap b = BitmapFactory.decodeFile(f.getPath(), o);
            a.runOnUiThread(() -> { bmp = b; crop.invalidate(); });
        }).start();
    }

    private TextView btn(String s, boolean primary) {
        TextView t = new TextView(a); t.setText(s); t.setTextSize(16); t.setTypeface(Typeface.DEFAULT_BOLD); t.setGravity(Gravity.CENTER);
        t.setTextColor(primary ? Theme.onAccent : Theme.text); t.setBackground(Sheet.rect(primary ? Theme.accent : Theme.fill, dp(24))); return t;
    }

    private final class Crop extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final ScaleGestureDetector sg; private float lx, ly; private boolean one;
        Crop(Activity c) {
            super(c); setLayerType(LAYER_TYPE_SOFTWARE, null);
            sg = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScale(ScaleGestureDetector g) { z = Math.max(1f, Math.min(5f, z * g.getScaleFactor())); clamp(); invalidate(); return true; }
            });
        }
        private void clamp() { fx = Math.max(.5f / z, Math.min(1 - .5f / z, fx)); fy = Math.max(.5f / z, Math.min(1 - .5f / z, fy)); }
        @Override protected void onMeasure(int w, int h) { int ww = MeasureSpec.getSize(w); setMeasuredDimension(ww, ww); }
        @Override protected void onDraw(Canvas c) {
            RectF dst = new RectF(0, 0, getWidth(), getHeight());
            p.setColor(Theme.surface2); c.drawRect(dst, p);
            if (bmp == null) return;
            JSONObject o = new JSONObject(); try { o.put("cz", z); o.put("fx", fx); o.put("fy", fy); } catch (Exception ignored) {}
            BoardView.drawCrop(c, p, bmp, dst, o);
            // dim everything outside the circle
            Path out = new Path(); out.addRect(dst, Path.Direction.CW); out.addCircle(getWidth() / 2f, getHeight() / 2f, getWidth() / 2f - dp(3), Path.Direction.CCW);
            p.setStyle(Paint.Style.FILL); p.setColor(Theme.dark ? 0xCC0D0B0A : 0xD9FBF6EF); c.drawPath(out, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(2)); p.setColor(Theme.accent); c.drawCircle(getWidth() / 2f, getHeight() / 2f, getWidth() / 2f - dp(3), p);
            p.setStyle(Paint.Style.FILL);
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            getParent().requestDisallowInterceptTouchEvent(true);
            sg.onTouchEvent(e);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: lx = e.getX(); ly = e.getY(); one = true; break;
                case MotionEvent.ACTION_POINTER_DOWN: one = false; break;
                case MotionEvent.ACTION_POINTER_UP: lx = e.getX(e.getActionIndex() == 0 ? 1 : 0); ly = e.getY(e.getActionIndex() == 0 ? 1 : 0); one = true; break;
                case MotionEvent.ACTION_MOVE:
                    if (one && e.getPointerCount() == 1) { fx -= (e.getX() - lx) / getWidth() / z; fy -= (e.getY() - ly) / getHeight() / z; lx = e.getX(); ly = e.getY(); clamp(); invalidate(); }
                    break;
            }
            return true;
        }
    }
}
