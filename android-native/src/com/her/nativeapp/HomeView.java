package com.her.nativeapp;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import java.util.List;

/**
 * Home: garland across the top, wreath around the photo (drawn behind the content), swaying gently.
 */
final class HomeView extends FrameLayout {
    private final float d; private final View slot; private final float top, bottomInset;
    private Vines garden, wreath; private int lw, lh;
    private final Paint stem = new Paint(Paint.ANTI_ALIAS_FLAG), leaf = new Paint(Paint.ANTI_ALIAS_FLAG), petal = new Paint(Paint.ANTI_ALIAS_FLAG), inner = new Paint(Paint.ANTI_ALIAS_FLAG), core = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.animation.ValueAnimator anim;


    HomeView(Context c, View wreathSlot, float topDp, float bottomInsetDp) {
        super(c); d = c.getResources().getDisplayMetrics().density; slot = wreathSlot; top = topDp; bottomInset = bottomInsetDp;
        setWillNotDraw(false); setClipChildren(false);
        stem.setStyle(Paint.Style.STROKE); stem.setStrokeWidth(1.6f); stem.setStrokeCap(Paint.Cap.ROUND); stem.setStrokeJoin(Paint.Join.ROUND);
        stem.setColor(Theme.dark ? 0xFF56604C : 0xFFA9B39A); leaf.setColor(Theme.dark ? 0xFF4C5643 : 0xFFB9C3A8);
        petal.setColor(Theme.accent); petal.setAlpha(230); inner.setColor(Theme.dark ? 0xFFF08B79 : 0xFFD4604E); core.setColor(0xFFF2D39C);
        anim = android.animation.ValueAnimator.ofFloat(0, (float) (2 * Math.PI)); anim.setDuration(7000); anim.setRepeatCount(-1); anim.setInterpolator(null);
        anim.addUpdateListener(a -> invalidate());
    }

    /** Everything on this page that flies on a page change. */
    void flyers(List<View> out) {
        for (int i = 0; i < getChildCount(); i++) {
            View c = getChildAt(i);
            if (c instanceof ViewGroup && c instanceof android.widget.LinearLayout) { ViewGroup g = (ViewGroup) c; for (int k = 0; k < g.getChildCount(); k++) if (g.getChildAt(k).getVisibility() != GONE) out.add(g.getChildAt(k)); }
            else out.add(c);
        }
    }

    // ---- start animation: a heart beats, rises to the photo and opens into the vines; the content follows ----
    private long intro; private Runnable introEnd;
    private final Path heart = new Path(); private final Paint hp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final java.util.ArrayList<View> iv = new java.util.ArrayList<>();
    { heart.moveTo(0, 14); heart.cubicTo(-26, -4, -18, -26, 0, -12); heart.cubicTo(18, -26, 26, -4, 0, 14); heart.close(); }

    void startIntro(Runnable lastStep) {
        intro = System.nanoTime(); introEnd = lastStep; iv.clear();
        List<View> l = new java.util.ArrayList<>(); flyers(l); iv.addAll(l);
        for (View v : iv) fade(v, 0f);
        invalidate();
    }

    /** the slot holds the ribbon that hangs below its bounds, so fade its children (a fading layer would crop it) */
    private void fade(View v, float a) { if (v == slot && v instanceof ViewGroup) { ViewGroup g = (ViewGroup) v; for (int i = 0; i < g.getChildCount(); i++) g.getChildAt(i).setAlpha(a); } else v.setAlpha(a); }

    private static float ease(float k) { k = Math.max(0, Math.min(1, k)); return 1f - (1f - k) * (1f - k) * (1f - k); }

    private void stepIntro(float T) {
        // order of flyers: photo slot, name block, days block (inside the centre column), then date text and gear
        int n = iv.size();
        for (int i = 0; i < n; i++) {
            View v = iv.get(i);
            float start = v == slot ? 1.7f : v instanceof android.widget.LinearLayout ? 2.9f + 0.15f * Math.max(0, i - 1) : 2.5f;
            float k = ease((T - start) / 0.6f);
            fade(v, k);
            if (v != slot && start >= 2.9f) v.setTranslationY((1 - k) * 14 * d);
        }
        if (T > 4.3f) { intro = 0; for (View v : iv) { fade(v, 1f); if (v != slot) v.setTranslationY(0); } if (introEnd != null) { Runnable r = introEnd; introEnd = null; r.run(); } }
    }

    private void drawHeart(Canvas cv, float T, float cxPx, float cyPx) {
        float k = T / 1.7f; if (k >= 1f) return;
        float[] ko = {0, .28f, .42f, .56f, .7f, .86f, 1}, sc = {0, 2.9f, 2.2f, 2.8f, 2.2f, 2.2f, 6f};
        float s = 0; for (int i = 1; i < ko.length; i++) if (k <= ko[i]) { float f = (k - ko[i - 1]) / (ko[i] - ko[i - 1]); s = sc[i - 1] + (sc[i] - sc[i - 1]) * f; break; }
        float y0 = getHeight() / 2f, y = k <= .7f ? y0 : k >= .86f ? cyPx : y0 + (cyPx - y0) * ease((k - .7f) / .16f);
        hp.setColor(Theme.accent); hp.setAlpha(k > .86f ? Math.round(255 * (1 - (k - .86f) / .14f)) : 255);
        cv.save(); cv.translate(getWidth() / 2f, y); cv.scale(s * d, s * d); cv.drawPath(heart, hp); cv.restore();
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); anim.start(); }
    @Override protected void onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow(); }

    @Override protected void dispatchDraw(Canvas cv) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) { super.dispatchDraw(cv); return; }
        if (garden == null || w != lw || h != lh) { lw = w; lh = h; float W = w / d, H = h / d; garden = Vines.garden(W, H, top + 2, H - bottomInset - 4); wreath = Vines.wreath(196); }
        long nowNs = System.nanoTime();
        float T = intro == 0 ? 99f : (nowNs - intro) / 1e9f, tv = intro == 0 ? Vines.DONE : T - 0.8f;
        if (intro != 0) { stepIntro(T); invalidate(); }
        float t = (float) anim.getAnimatedValue();
        cv.save(); cv.scale(d, d);
        // the garland hangs from its top edge: only a gentle sway
        cv.save(); cv.translate((float) Math.sin(t) * 2f, top);
        cv.skew((float) Math.sin(t) * -0.012f, 0); cv.translate(0, -top);
        garden.draw(cv, stem, leaf, petal, inner, core, tv); cv.restore();
        float cx = (((View) slot.getParent()).getLeft() + slot.getLeft() + slot.getWidth() / 2f + slot.getTranslationX()) / d, cy = (((View) slot.getParent()).getTop() + slot.getTop() + slot.getHeight() / 2f + slot.getTranslationY()) / d;
        cv.save(); cv.translate(cx - 98, cy - 98);
        cv.rotate((float) Math.sin(t) * 1.5f + slot.getRotation(), 98, 98);
        wreath.draw(cv, stem, leaf, petal, inner, core, tv); cv.restore();
        cv.restore();
        super.dispatchDraw(cv);
        if (intro != 0) drawHeart(cv, T, cx * d, cy * d);
    }
}
