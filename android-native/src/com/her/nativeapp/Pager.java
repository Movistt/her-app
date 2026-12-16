package com.her.nativeapp;

import android.content.Context;
import android.view.*;

/** Swipe between pages: they stick to the finger 1:1, release settles with a spring. pos is fractional (1.5 = halfway). */
final class Pager extends ViewGroup {
    interface Listener { void onPos(float pos); void onSettled(int index); default void onTarget(int index) {} }

    private float pos, vel, target;
    private boolean animating, dragging;
    private float downX, downY, startPos;
    private int startPage;
    private VelocityTracker vt;
    private final int slop;
    Listener listener;
    private long lastFrame;
    private final Choreographer.FrameCallback tick = new Choreographer.FrameCallback() {
        @Override public void doFrame(long ns) {
            if (!animating) return;
            float dt = lastFrame == 0 ? 1f / 60 : Math.min(0.034f, (ns - lastFrame) / 1e9f);
            lastFrame = ns;
            final float k = 420f, c = 2f * (float) Math.sqrt(k) * 0.93f;
            vel += (-k * (pos - target) - c * vel) * dt;
            pos += vel * dt;
            if (Math.abs(pos - target) < 0.0006f && Math.abs(vel) < 0.01f) { pos = target; vel = 0; animating = false; lastFrame = 0; setPos(pos); settled(); return; }
            setPos(pos);
            Choreographer.getInstance().postFrameCallback(this);
        }
    };

    Pager(Context c) { super(c); slop = ViewConfiguration.get(c).getScaledTouchSlop(); }

    int count() { return getChildCount(); }
    int index() { return Math.round(pos); }
    float pos() { return pos; }

    void jump(int i) { stop(); pos = target = i; setPos(pos); settled(); }

    void animateTo(int i) {
        int old = Math.round(target);
        target = Math.max(0, Math.min(count() - 1, i));
        if (listener != null && Math.round(target) != old && Math.round(target) != Math.round(pos)) listener.onTarget(Math.round(target));
        if (animating) return;
        animating = true; lastFrame = 0; layers(true);
        Choreographer.getInstance().postFrameCallback(tick);
    }

    private void stop() { animating = false; lastFrame = 0; vel = 0; }

    private void settled() { layers(false); if (listener != null) listener.onSettled(Math.round(pos)); }

    private void layers(boolean on) {
        for (int i = 0; i < count(); i++) getChildAt(i).setLayerType(on ? LAYER_TYPE_HARDWARE : LAYER_TYPE_NONE, null);
    }

    void setPos(float p) {
        pos = p;
        int w = getWidth();
        for (int i = 0; i < count(); i++) {
            View v = getChildAt(i);
            float off = i - p;
            boolean show = Math.abs(off) < 1f;
            v.setVisibility(show ? VISIBLE : INVISIBLE);
            v.setTranslationX(off * w);
        }
        if (listener != null) listener.onPos(p);
    }

    @Override protected void onLayout(boolean ch, int l, int t, int r, int b) {
        for (int i = 0; i < count(); i++) getChildAt(i).layout(0, 0, r - l, b - t);
        setPos(pos);
    }

    @Override protected void onMeasure(int wm, int hm) {
        int w = MeasureSpec.getSize(wm), h = MeasureSpec.getSize(hm);
        setMeasuredDimension(w, h);
        for (int i = 0; i < count(); i++) getChildAt(i).measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX(); downY = e.getY();
                if (animating) { stop(); layers(true); beginDrag(e); return true; } // catch a page that is still flying
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = e.getX() - downX, dy = e.getY() - downY;
                if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.1f) { layers(true); beginDrag(e); return true; }
                break;
        }
        return false;
    }

    private void beginDrag(MotionEvent e) {
        dragging = true; startPos = pos; startPage = Math.round(pos);
        downX = e.getX(); downY = e.getY();
        if (vt != null) vt.recycle();
        vt = VelocityTracker.obtain(); vt.addMovement(e);
        getParent().requestDisallowInterceptTouchEvent(true);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!dragging) { int am = e.getActionMasked(); if (am == MotionEvent.ACTION_DOWN) { downX = e.getX(); downY = e.getY(); if (animating) { stop(); layers(true); beginDrag(e); } return true; } if (am == MotionEvent.ACTION_MOVE) { float dx = e.getX() - downX, dy = e.getY() - downY; if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.1f) { layers(true); beginDrag(e); } } return true; }
        vt.addMovement(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_MOVE: {
                float p = startPos - (e.getX() - downX) / getWidth();
                int max = count() - 1;
                if (p < 0) p = p * 0.3f; else if (p > max) p = max + (p - max) * 0.3f; // rubber band at the ends
                setPos(p);
                return true;
            }
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL: {
                vt.computeCurrentVelocity(1000);
                float v = -vt.getXVelocity() / getWidth(); // pages per second
                vt.recycle(); vt = null; dragging = false;
                vel = v;
                float prog = pos - startPage + v * 0.12f; int t = prog > 0.22f ? startPage + 1 : prog < -0.22f ? startPage - 1 : startPage;
                t = Math.max(startPage - 1, Math.min(startPage + 1, t));
                animateTo(t);
                return true;
            }
        }
        return true;
    }
}
