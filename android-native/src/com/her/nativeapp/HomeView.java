package com.her.nativeapp;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.widget.FrameLayout;

/** Home: garland across the top, wreath around the photo (drawn behind the content), swaying gently. */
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

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); anim.start(); }
    @Override protected void onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow(); }

    @Override protected void dispatchDraw(Canvas cv) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) { super.dispatchDraw(cv); return; }
        if (garden == null || w != lw || h != lh) { lw = w; lh = h; float W = w / d, H = h / d; garden = Vines.garden(W, H, top + 2, H - bottomInset - 4); wreath = Vines.wreath(196); }
        float t = (float) anim.getAnimatedValue();
        cv.save(); cv.scale(d, d);
        cv.save(); cv.translate((float) Math.sin(t) * 2f, 0); cv.skew((float) Math.sin(t) * -0.012f, 0); garden.draw(cv, stem, leaf, petal, inner, core); cv.restore();
        float cx = (((View) slot.getParent()).getLeft() + slot.getLeft() + slot.getWidth() / 2f) / d, cy = (((View) slot.getParent()).getTop() + slot.getTop() + slot.getHeight() / 2f) / d;
        cv.save(); cv.translate(cx - 98, cy - 98); cv.rotate((float) Math.sin(t * 1f) * 1.5f, 98, 98); wreath.draw(cv, stem, leaf, petal, inner, core); cv.restore();
        cv.restore();
        super.dispatchDraw(cv);
    }
}
