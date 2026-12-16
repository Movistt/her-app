package com.her.nativeapp;

import android.content.Context;
import android.graphics.*;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import org.json.JSONObject;
import java.util.*;
import java.util.concurrent.*;

/** The picture wall: free board with pan, pinch-zoom, arrange mode (drag pictures) and tap to open. */
final class BoardView extends View {
    interface Listener { void onTap(JSONObject photo); void onMoved(JSONObject photo); }

    static final float PIN_W = 160, MIN_S = 0.2f, MAX_S = 3f;
    // the view is rebuilt on every change, so keep the camera between rebuilds
    static float tx, ty, sc = 1; static boolean haveView;
    static float vw, vh;

    private final Store store; private final float d;
    private final List<JSONObject> photos;
    private final Map<String, Bitmap> bmps = new HashMap<>();
    private final ExecutorService pool = Executors.newFixedThreadPool(2);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
    Listener listener; boolean arranging; float topInset, bottomInset;

    BoardView(Context c, Store s, List<JSONObject> photos) {
        super(c); store = s; this.photos = photos; d = c.getResources().getDisplayMetrics().density;
        tp.setColor(0xFF3A2E26); tp.setTextSize(13); tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        sortZ();
    }

    private static final android.text.TextPaint CAP = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
    private static final HashMap<String, android.text.StaticLayout> CAPS = new HashMap<>();
    static { CAP.setColor(0xFF3A2E26); CAP.setTextSize(13); CAP.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); }
    static android.text.StaticLayout capLayout(String cap) {
        android.text.StaticLayout l = CAPS.get(cap);
        if (l == null) { l = android.text.StaticLayout.Builder.obtain(cap, 0, cap.length(), CAP, (int) PIN_W - 20).setMaxLines(4).setEllipsize(TextUtils.TruncateAt.END).build(); if (CAPS.size() > 200) CAPS.clear(); CAPS.put(cap, l); }
        return l;
    }
    static float imgH(JSONObject img) {
        float w = img == null ? 3 : img.optInt("w", 3), h = img == null ? 4 : img.optInt("h", 4);
        if (w <= 0) w = 3; if (h <= 0) h = 4;
        return Math.round((PIN_W - 14) * (h / w));
    }
    /** frame: thin border below the picture when nothing is written, a thicker one with the text */
    static float pinH(JSONObject o) {
        String cap = o.optString("caption", "");
        return 7 + imgH(o.optJSONObject("image")) + (cap.isEmpty() ? 7 : capLayout(cap).getHeight() + 15);
    }

    /** draws the picture cropped (zoom cz, centre fx/fy as fractions of the picture) into dst */
    static void drawCrop(Canvas c, Paint p, Bitmap b, RectF dst, JSONObject o) {
        float iw = dst.width(), ih = dst.height(), z = Math.max(1f, (float) o.optDouble("cz", 1));
        float bs = Math.max(iw / b.getWidth(), ih / b.getHeight()), sw = iw / bs / z, sh = ih / bs / z;
        float cx = Math.max(sw / 2, Math.min(b.getWidth() - sw / 2, (float) o.optDouble("fx", 0.5) * b.getWidth()));
        float cy = Math.max(sh / 2, Math.min(b.getHeight() - sh / 2, (float) o.optDouble("fy", 0.5) * b.getHeight()));
        c.drawBitmap(b, new Rect((int) (cx - sw / 2), (int) (cy - sh / 2), (int) (cx + sw / 2), (int) (cy + sh / 2)), dst, p);
    }

    static float sOf(JSONObject o) { return (float) o.optDouble("s", 1); }
    static float wOf(JSONObject o) { return o.has("deco") ? Deco.w(o.optString("deco")) : PIN_W; }
    static float hOf(JSONObject o) { return o.has("deco") ? Deco.h(o.optString("deco")) : pinH(o); }

    private void sortZ() { Collections.sort(photos, (a, b) -> Double.compare(a.optDouble("z", 0), b.optDouble("z", 0))); }

    private Bitmap bmp(JSONObject o) {
        java.io.File f = store.imageFile(o.optJSONObject("image")); if (f == null) return null;
        String k = f.getName();
        if (bmps.containsKey(k)) return bmps.get(k);
        bmps.put(k, null);
        pool.execute(() -> {
            BitmapFactory.Options op = new BitmapFactory.Options(); op.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), op);
            int s = 1; while (op.outWidth / (s * 2) >= 480) s *= 2;
            op.inJustDecodeBounds = false; op.inSampleSize = s; op.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap b = BitmapFactory.decodeFile(f.getPath(), op);
            if (b != null) { post(() -> { bmps.put(k, b); invalidate(); }); }
        });
        return null;
    }

    // ---- camera ----
    void fit() {
        if (photos.isEmpty() || getWidth() == 0) return;
        float x0 = 1e9f, y0 = 1e9f, x1 = -1e9f, y1 = -1e9f;
        for (JSONObject o : photos) { float x = (float) o.optDouble("x"), y = (float) o.optDouble("y"); x0 = Math.min(x0, x); y0 = Math.min(y0, y); x1 = Math.max(x1, x + wOf(o)); y1 = Math.max(y1, y + hOf(o)); }
        float w = getWidth(), h = getHeight() - topInset - bottomInset, pad = 28 * d;
        sc = Math.max(MIN_S, Math.min(MAX_S, Math.min(Math.min((w - pad * 2) / Math.max(1, x1 - x0), (h - pad * 2) / Math.max(1, y1 - y0)), 1.2f * d)));
        tx = (w - (x1 - x0) * sc) / 2 - x0 * sc; ty = topInset + (h - (y1 - y0) * sc) / 2 - y0 * sc; haveView = true;
        invalidate();
    }

    void zoom(float f) { zoomAt(f, getWidth() / 2f, getHeight() / 2f); }
    private void zoomAt(float f, float cx, float cy) {
        float s = Math.max(MIN_S * d, Math.min(MAX_S * d, sc * f)); float bx = (cx - tx) / sc, by = (cy - ty) / sc;
        sc = s; tx = cx - bx * s; ty = cy - by * s; invalidate();
    }

    /** Where a new picture should land: the middle of what is on screen, slightly scattered. */
    static float[] nextSpot(JSONObject o) { return nextSpot(PIN_W, pinH(o)); }
    static float[] nextSpot(float pw, float ph) {
        float j = (float) ((Math.random() - 0.5) * 60), j2 = (float) ((Math.random() - 0.5) * 60);
        if (haveView && vw > 0) return new float[]{(vw / 2 - tx) / sc - pw / 2 + j, (vh / 2 - ty) / sc - ph / 2 + j2};
        return new float[]{40 + j, 40 + j2};
    }

    // ---- drawing ----
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { vw = w; vh = h; if (!haveView) fit(); }

    @Override protected void onDraw(Canvas c) {
        c.drawColor(0xFF000000);
        c.save(); c.translate(tx, ty); c.scale(sc, sc);
        // sc is in px per wall unit; wall units are dp-like, so pins are drawn at wall size * density via sc
        int n = photos.size();
        for (int i = 0; i < n; i++) {
            drawPin(c, photos.get(i));
        }
        c.restore();
    }


    private void drawPin(Canvas c, JSONObject o) {
        float x = (float) o.optDouble("x"), y = (float) o.optDouble("y"), r = (float) o.optDouble("r", 0);
        if (o.has("deco")) { String ty = o.optString("deco"); float dw = Deco.w(ty), dh = Deco.h(ty); c.save(); c.rotate(r, x + dw / 2, y + dh / 2); c.scale(sOf(o), sOf(o), x + dw / 2, y + dh / 2); c.translate(x, y); if (o == dragging) c.scale(1.05f, 1.05f, dw / 2, dh / 2); Deco.draw(c, ty, dw, dh);
            if (arranging) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.5f); p.setColor(Theme.accent); p.setAlpha(150); p.setPathEffect(new DashPathEffect(new float[]{5, 4}, 0)); c.drawRoundRect(-4, -4, dw + 4, dh + 4, 6, 6, p); p.setPathEffect(null); p.setAlpha(255); }
            c.restore(); return; }
        float h = pinH(o);
        c.save(); c.rotate(r, x + PIN_W / 2, y + h / 2); c.scale(sOf(o), sOf(o), x + PIN_W / 2, y + h / 2); c.translate(x, y);
        boolean drag = o == dragging;
        if (drag) c.scale(1.05f, 1.05f, PIN_W / 2, h / 2);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x55000000); c.drawRoundRect(-1, 7, PIN_W + 1, h + 9, 6, 6, p);
        p.setColor(0x66000000); c.drawRoundRect(0, 2, PIN_W, h + 2, 4, 4, p);
        p.setColor(0xFFF6F0E6); c.drawRoundRect(0, 0, PIN_W, h, 4, 4, p);
        float iw = PIN_W - 14, ih = imgH(o.optJSONObject("image"));
        RectF dst = new RectF(7, 7, 7 + iw, 7 + ih);
        p.setColor(0xFFE9E1D6); c.drawRect(dst, p);
        Bitmap b = bmp(o);
        if (b != null) {
            drawCrop(c, p, b, dst, o);
        }
        String cap = o.optString("caption", "");
        if (!cap.isEmpty()) { c.save(); c.translate(10, 7 + ih + 6); capLayout(cap).draw(c); c.restore(); }
        if (arranging) {
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.5f); p.setColor(Theme.accent); p.setAlpha(150);
            p.setPathEffect(new DashPathEffect(new float[]{5, 4}, 0)); c.drawRoundRect(-4, -4, PIN_W + 4, h + 4, 6, 6, p); p.setPathEffect(null); p.setAlpha(255);
        }
        c.restore();
    }

    // ---- touch ----
    private JSONObject dragging; private float sx, sy, stx, sty, ox, oy; private boolean moved, pinching; private JSONObject down;
    private float pd, pmx, pmy, ps, ptx, pty; private boolean multi;
    private JSONObject tItem; private float tAng, tDist, tR, tS, tMx, tMy, tOx, tOy, lastA, accA;
    private static float ang(MotionEvent e) { return (float) Math.toDegrees(Math.atan2(e.getY(1) - e.getY(0), e.getX(1) - e.getX(0))); }
    private void endItem() { if (tItem == null) return; JSONObject o = tItem; tItem = null; try { o.put("r", Math.round(o.optDouble("r") * 10) / 10.0); o.put("x", Math.round(o.optDouble("x"))); o.put("y", Math.round(o.optDouble("y"))); o.put("s", Math.round(o.optDouble("s", 1) * 100) / 100.0); o.put("z", System.currentTimeMillis()); } catch (Exception ignored) {} sortZ(); if (listener != null) listener.onMoved(o); invalidate(); }

    private JSONObject hit(float px, float py) {
        float wx = (px - tx) / sc, wy = (py - ty) / sc;
        for (int i = photos.size() - 1; i >= 0; i--) { JSONObject o = photos.get(i); float x = (float) o.optDouble("x"), y = (float) o.optDouble("y"); float w = wOf(o) * sOf(o), h = hOf(o) * sOf(o), cx = x + wOf(o) / 2, cy = y + hOf(o) / 2; if (Math.abs(wx - cx) <= w / 2 && Math.abs(wy - cy) <= h / 2) return o; }
        return null;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                multi = false;
                sx = e.getX(); sy = e.getY(); stx = tx; sty = ty; moved = false; pinching = false; down = hit(sx, sy);
                if (down != null && arranging) { getParent().requestDisallowInterceptTouchEvent(true); dragging = down; ox = (float) down.optDouble("x"); oy = (float) down.optDouble("y"); invalidate(); }
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (e.getPointerCount() == 2) {
                    if (dragging != null) { try { dragging.put("x", ox); dragging.put("y", oy); } catch (Exception ignored) {} dragging = null; }
                    getParent().requestDisallowInterceptTouchEvent(true); multi = true; moved = true;
                    if (arranging && down != null && !down.optBoolean("demo")) { tItem = down; tAng = ang(e); lastA = tAng; accA = 0; tDist = Math.max(dist(e), 1f); tR = (float) down.optDouble("r", 0); tS = sOf(down); tMx = (e.getX(0) + e.getX(1)) / 2; tMy = (e.getY(0) + e.getY(1)) / 2; tOx = (float) down.optDouble("x"); tOy = (float) down.optDouble("y"); return true; }
                    pinching = true; pd = dist(e); pmx = (e.getX(0) + e.getX(1)) / 2; pmy = (e.getY(0) + e.getY(1)) / 2; ps = sc; ptx = tx; pty = ty;
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (tItem != null && e.getPointerCount() >= 2) { float an = ang(e), dl = an - lastA; while (dl > 180) dl -= 360; while (dl < -180) dl += 360; accA += dl; lastA = an; float mx = (e.getX(0) + e.getX(1)) / 2, my = (e.getY(0) + e.getY(1)) / 2; try { tItem.put("r", tR + accA); tItem.put("s", Math.max(0.3f, Math.min(4f, tS * dist(e) / tDist))); tItem.put("x", tOx + (mx - tMx) / sc); tItem.put("y", tOy + (my - tMy) / sc); } catch (Exception ignored) {} invalidate(); return true; }
                if (pinching && e.getPointerCount() >= 2) {
                    float s = Math.max(MIN_S * d, Math.min(MAX_S * d, ps * dist(e) / pd));
                    float mx = (e.getX(0) + e.getX(1)) / 2, my = (e.getY(0) + e.getY(1)) / 2;
                    float bx = (pmx - ptx) / ps, by = (pmy - pty) / ps;
                    sc = s; tx = mx - bx * s; ty = my - by * s; haveView = true; invalidate(); return true;
                }
                if (pinching || multi || tItem != null) return true;
                float dx = e.getX() - sx, dy = e.getY() - sy;
                if (!moved && Math.hypot(dx, dy) > 8 * d) moved = true;
                if (!moved) return true;
                if (dragging != null) { try { dragging.put("x", ox + dx / sc); dragging.put("y", oy + dy / sc); } catch (Exception ignored) {} }
                else return true; // one finger never pans: it swipes between pages
                invalidate(); return true;
            case MotionEvent.ACTION_POINTER_UP:
                if (tItem != null) { endItem(); down = null; moved = true; return true; }
                if (pinching && e.getPointerCount() == 2) { pinching = false; int k = e.getActionIndex() == 0 ? 1 : 0; sx = e.getX(k); sy = e.getY(k); stx = tx; sty = ty; moved = true; down = null; }
                return true;
            case MotionEvent.ACTION_UP:
                if (tItem != null) endItem();
                if (dragging != null) {
                    JSONObject o = dragging; dragging = null;
                    if (moved) { try { o.put("x", Math.round(o.optDouble("x"))); o.put("y", Math.round(o.optDouble("y"))); o.put("z", System.currentTimeMillis()); } catch (Exception ignored) {} sortZ(); if (listener != null) listener.onMoved(o); }
                    else if (listener != null) listener.onTap(o);
                    invalidate();
                } else if (!moved && down != null && listener != null) listener.onTap(down);
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (dragging != null) { try { dragging.put("x", ox); dragging.put("y", oy); } catch (Exception ignored) {} dragging = null; invalidate(); }
                return true;
        }
        return true;
    }

    private static float dist(MotionEvent e) { return (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1)); }
}
