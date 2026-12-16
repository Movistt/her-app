package com.her.nativeapp;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import java.util.List;

/**
 * Home: garland across the top, wreath around the photo (drawn behind the content), swaying gently.
 * On a page change the vines are real springs: they lag behind the swipe, swing like hanging cords,
 * overshoot and settle.
 */
final class HomeView extends FrameLayout {
    private final float d; private final View slot; private final float top, bottomInset;
    private Vines garden, wreath; private int lw, lh;
    private final Paint stem = new Paint(Paint.ANTI_ALIAS_FLAG), leaf = new Paint(Paint.ANTI_ALIAS_FLAG), petal = new Paint(Paint.ANTI_ALIAS_FLAG), inner = new Paint(Paint.ANTI_ALIAS_FLAG), core = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.animation.ValueAnimator anim;

    // spring state: swing (shear) and lift (garland pulled up / dropping back)
    private float swing, swingV, lift, liftV, pv, lastPos, drive;
    private long lastNs, lastPosNs, lastUpd;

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

    /** Called by the pager with its fractional position; the speed of the swipe drives the springs. */
    void pagerPos(float p) {
        long now = System.nanoTime();
        if (lastPosNs != 0) { float dt = (now - lastPosNs) / 1e9f; if (dt > 0.001f) pv = pv * 0.5f + 0.5f * ((p - lastPos) / dt); }
        lastPos = p; lastPosNs = now; lastUpd = now;
        drive = Math.min(1f, Math.abs(p) * 2f);
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); anim.start(); }
    @Override protected void onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow(); }

    private void physics(long now) {
        float dt = lastNs == 0 ? 1f / 60 : Math.min(0.05f, (now - lastNs) / 1e9f); lastNs = now;
        if (now - lastUpd > 80_000_000L) pv *= 0.85f; // the swipe stopped
        int steps = Math.max(1, (int) Math.ceil(dt / 0.008f)); float h = dt / steps;
        float swTarget = Math.max(-0.55f, Math.min(0.55f, -pv * 0.2f));
        for (int i = 0; i < steps; i++) {
            float k = 42f, c = 3.2f; // lightly damped: a few visible swings
            swingV += (-k * (swing - swTarget) - c * swingV) * h; swing += swingV * h;
            float k2 = 75f, c2 = 4.2f;
            liftV += (-k2 * (lift - drive) - c2 * liftV) * h; lift += liftV * h;
        }
    }

    @Override protected void dispatchDraw(Canvas cv) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) { super.dispatchDraw(cv); return; }
        if (garden == null || w != lw || h != lh) { lw = w; lh = h; float W = w / d, H = h / d; garden = Vines.garden(W, H, top + 2, H - bottomInset - 4); wreath = Vines.wreath(196); }
        physics(System.nanoTime());
        float t = (float) anim.getAnimatedValue();
        cv.save(); cv.scale(d, d);
        // the garland hangs from its top edge: shear sideways with the swing, squash up while the page is leaving
        cv.save(); cv.translate((float) Math.sin(t) * 2f + swing * 90f, top);
        cv.scale(1f, 1f - 0.5f * lift); cv.skew(swing * 0.9f + (float) Math.sin(t) * -0.012f, 0); cv.translate(0, -top);
        garden.draw(cv, stem, leaf, petal, inner, core); cv.restore();
        float cx = (((View) slot.getParent()).getLeft() + slot.getLeft() + slot.getWidth() / 2f + slot.getTranslationX()) / d, cy = (((View) slot.getParent()).getTop() + slot.getTop() + slot.getHeight() / 2f + slot.getTranslationY()) / d;
        cv.save(); cv.translate(cx - 98, cy - 98);
        cv.rotate((float) Math.sin(t) * 1.5f + slot.getRotation(), 98, 98);
        cv.rotate((float) Math.toDegrees(swing) * 0.7f, 98, 0); // the ring swings from its top like on a nail
        wreath.draw(cv, stem, leaf, petal, inner, core); cv.restore();
        cv.restore();
        super.dispatchDraw(cv);
        if (Math.abs(swing) > 0.0005f || Math.abs(swingV) > 0.002f || Math.abs(lift) > 0.0005f || Math.abs(liftV) > 0.002f) invalidate();
    }
}
