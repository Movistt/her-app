package com.her.nativeapp;

import android.app.Activity;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;

/** The app's own preview page: the picture in its frame, crop it with drag/pinch, write the caption right into the frame. */
final class PinEditor extends FrameLayout {
    static PinEditor current;
    private final Activity a; private final float d;
    private float z = 1, fx = .5f, fy = .5f; private Bitmap bmp;

    static boolean dismiss() {
        PinEditor g = current; if (g == null) return false;
        current = null;
        android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager) g.a.getSystemService(Activity.INPUT_METHOD_SERVICE);
        im.hideSoftInputFromWindow(g.getWindowToken(), 0);
        g.animate().alpha(0).setDuration(160).withEndAction(() -> { if (g.getParent() != null) ((ViewGroup) g.getParent()).removeView(g); }).start();
        return true;
    }

    static void show(Activity a, Store st, JSONObject item, boolean isNew, Runnable onSave, Runnable onDelete) {
        dismiss();
        ViewGroup root = a.findViewById(android.R.id.content);
        PinEditor e = new PinEditor(a, st, item, isNew, onSave, onDelete); current = e;
        root.addView(e, new FrameLayout.LayoutParams(-1, -1));
        e.setAlpha(0); e.animate().alpha(1).setDuration(180).start();
    }

    private int dp(float v) { return Math.round(v * d); }

    private PinEditor(Activity a, Store st, JSONObject item, boolean isNew, Runnable onSave, Runnable onDelete) {
        super(a); this.a = a; d = a.getResources().getDisplayMetrics().density;
        setBackgroundColor(Theme.bg); setClickable(true);
        z = Math.max(1f, (float) item.optDouble("cz", 1)); fx = (float) item.optDouble("fx", .5); fy = (float) item.optDouble("fy", .5);
        LinearLayout col = new LinearLayout(a); col.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(a); sv.setFillViewport(true); sv.setOverScrollMode(OVER_SCROLL_NEVER);
        LinearLayout mid = new LinearLayout(a); mid.setOrientation(LinearLayout.VERTICAL); mid.setGravity(Gravity.CENTER_HORIZONTAL); mid.setPadding(dp(28), dp(20), dp(28), dp(20));
        TextView title = new TextView(a); title.setText(isNew ? "Pin picture" : "Picture"); title.setTextSize(22); title.setTypeface(Typeface.DEFAULT_BOLD); title.setTextColor(Theme.text); mid.addView(title);
        TextView hint = new TextView(a); hint.setText("Drag and pinch the picture to choose the crop. Write below it."); hint.setTextSize(13); hint.setTextColor(Theme.text2); hint.setPadding(0, dp(4), 0, dp(18)); hint.setGravity(Gravity.CENTER); mid.addView(hint);
        LinearLayout frame = new LinearLayout(a); frame.setOrientation(LinearLayout.VERTICAL); frame.setPadding(dp(12), dp(12), dp(12), dp(8));
        frame.setBackground(Sheet.rect(0xFFF6F0E6, dp(6))); frame.setElevation(dp(8));
        JSONObject img = item.optJSONObject("image");
        float ar = BoardView.imgH(img) / (BoardView.PIN_W - 14);
        Crop crop = new Crop(a, ar); frame.addView(crop, new LinearLayout.LayoutParams(-1, -2));
        EditText cap = new EditText(a); cap.setHint("Write something …"); cap.setText(item.optString("caption", "")); cap.setTextSize(18); cap.setTextColor(0xFF3A2E26); cap.setHintTextColor(0x883A2E26);
        cap.setBackground(null); cap.setPadding(dp(2), dp(10), dp(2), dp(4)); cap.setMaxLines(4); cap.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        cap.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        frame.addView(cap, new LinearLayout.LayoutParams(-1, -2));
        mid.addView(frame, new LinearLayout.LayoutParams(-1, -2));
        sv.addView(mid, new FrameLayout.LayoutParams(-1, -2)); col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout bar = new LinearLayout(a); bar.setPadding(dp(20), dp(8), dp(20), dp(14));
        TextView left = btn(isNew ? "Cancel" : "Delete", false); left.setTextColor(isNew ? Theme.text : 0xFFE5594E);
        TextView right = btn(isNew ? "Pin" : "Save", true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1); lp.rightMargin = dp(6); bar.addView(left, lp);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, dp(48), 1); rp.leftMargin = dp(6); bar.addView(right, rp);
        col.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        addView(col, new FrameLayout.LayoutParams(-1, -1));
        setOnApplyWindowInsetsListener((v, ins) -> { col.setPadding(0, ins.getSystemWindowInsetTop(), 0, ins.getSystemWindowInsetBottom()); return ins; });
        left.setOnClickListener(v -> {
            if (isNew) dismiss();
            else Sheet.confirm(a, "This can't be undone.", "Delete", () -> { dismiss(); if (onDelete != null) onDelete.run(); });
        });
        right.setOnClickListener(v -> {
            try { item.put("caption", cap.getText().toString().trim()); item.put("cz", Math.round(z * 100) / 100.0); item.put("fx", Math.round(fx * 1000) / 1000.0); item.put("fy", Math.round(fy * 1000) / 1000.0); } catch (Exception ignored) {}
            dismiss(); if (onSave != null) onSave.run();
        });
        java.io.File f = st.imageFile(img);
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

    /** the picture area of the frame: drag to move, pinch to zoom */
    private final class Crop extends View {
        private final float ar; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final ScaleGestureDetector sg; private float lx, ly; private boolean one;
        Crop(Activity c, float ar) {
            super(c); this.ar = ar;
            sg = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScale(ScaleGestureDetector g) { z = Math.max(1f, Math.min(5f, z * g.getScaleFactor())); clamp(); invalidate(); return true; }
            });
        }
        private void clamp() { fx = Math.max(.5f / z, Math.min(1 - .5f / z, fx)); fy = Math.max(.5f / z, Math.min(1 - .5f / z, fy)); }
        @Override protected void onMeasure(int w, int h) { int ww = MeasureSpec.getSize(w); setMeasuredDimension(ww, Math.round(ww * ar)); }
        @Override protected void onDraw(Canvas c) {
            RectF dst = new RectF(0, 0, getWidth(), getHeight());
            p.setColor(0xFFE9E1D6); c.drawRect(dst, p);
            if (bmp == null) return;
            JSONObject o = new JSONObject(); try { o.put("cz", z); o.put("fx", fx); o.put("fy", fy); } catch (Exception ignored) {}
            BoardView.drawCrop(c, p, bmp, dst, o);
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
