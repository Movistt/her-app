package com.her.nativeapp;

import android.content.Context;
import android.view.*;
import android.view.animation.PathInterpolator;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Page changes: the pages stay where they are, only the things on them fly (out to one side, in from the other,
 * spinning, with a small stagger and overshoot). pos is fractional (1.5 = halfway) and drives everything,
 * so a dragging finger scrubs the flight.
 */
final class Pager extends ViewGroup {
    interface Listener { void onPos(float pos); void onSettled(int index); }

    // chosen in the preview: 350 ms, 50 ms stagger, 180°, overshoot 1.1
    static final float DUR = 350, DUR_IN = 430, GAP = 50, ROT = 180;
    private static final PathInterpolator OUT = new PathInterpolator(.5f, 0f, 1f, .6f), IN = new PathInterpolator(.3f, 1.1f, .5f, 1f);

    static float gap(int n) { return n <= 1 ? 0 : Math.min(GAP, 300f / (n - 1)); }
    static float tOut(int n) { return DUR + (n - 1) * gap(n); }
    static float tIn(int n) { return DUR_IN + (n - 1) * gap(n); }

    /** Signed flight of object k of n, in screen widths, for a page that is `off` pages away from the front (0 = at rest). */
    static float frac(float off, int k, int n) {
        float u = Math.abs(off), s = Math.min(1f, u * 2f), f;
        if (off < 0) { // leaving to the left (accelerating)
            float local = Math.max(0f, Math.min(1f, (s * tOut(n) - k * gap(n)) / DUR));
            f = OUT.getInterpolation(local);
        } else { // coming in from the right (overshoot)
            float local = Math.max(0f, Math.min(1f, ((1f - s) * tIn(n) - k * gap(n)) / DUR_IN));
            f = 1f - IN.getInterpolation(local);
        }
        return off < 0 ? -f : f;
    }

    private float pos, target;
    private boolean animating, dragging;
    private float downX, downY, startPos;
    private int startPage;
    private VelocityTracker vt;
    private final int slop;
    Listener listener;
    private float[] legs; private float legTotal, legLen1, legDir, dur; private long t0;
    private final Choreographer.FrameCallback tick = new Choreographer.FrameCallback() {
        @Override public void doFrame(long ns) {
            if (!animating) return;
            if (t0 == 0) t0 = ns;
            float f = Math.min(1f, (ns - t0) / 1e6f / dur), covered = f * legTotal, p;
            if (legs.length == 2) p = legs[0] + legDir * covered;
            else p = covered <= legLen1 ? legs[0] + legDir * covered : legs[2] + legDir * (covered - legLen1);
            if (f >= 1f) { pos = target; animating = false; t0 = 0; setPos(pos); settled(); return; }
            setPos(p);
            Choreographer.getInstance().postFrameCallback(this);
        }
    };

    Pager(Context c) { super(c); slop = ViewConfiguration.get(c).getScaledTouchSlop(); }

    int count() { return getChildCount(); }
    int index() { return Math.round(pos); }
    float pos() { return pos; }

    void jump(int i) { stop(); pos = target = i; setPos(pos); settled(); }

    private int objectCount(int page) { List<View> l = new ArrayList<>(); if (page >= 0 && page < count()) collect(getChildAt(page), l); return Math.max(1, l.size()); }

    void animateTo(int i) {
        i = Math.max(0, Math.min(count() - 1, i));
        target = i;
        float a = pos;
        if (Math.abs(i - a) < 0.001f) { stop(); pos = i; setPos(pos); settled(); return; }
        legDir = i > a ? 1 : -1;
        if (Math.abs(i - a) > 1f) { float m1 = Math.round(a) + legDir * 0.5f, m2 = i - legDir * 0.5f; legs = new float[]{a, m1, m2, i}; legLen1 = Math.abs(m1 - a); legTotal = legLen1 + Math.abs(i - m2); }
        else { legs = new float[]{a, i}; legTotal = Math.abs(i - a); legLen1 = legTotal; }
        float unit = tOut(objectCount(Math.round(a))) + tIn(objectCount(i));
        dur = Math.max(160f, legTotal * unit);
        animating = true; t0 = 0;
        Choreographer.getInstance().postFrameCallback(tick);
    }

    private void stop() { animating = false; t0 = 0; }

    private void settled() { if (listener != null) listener.onSettled(Math.round(pos)); }

    // ---- the things that fly ----
    static void collect(View v, List<View> out) {
        if (v instanceof HomeView) { ((HomeView) v).flyers(out); return; }
        if (v instanceof ScrollView) { View c = ((ScrollView) v).getChildAt(0); if (c instanceof ViewGroup) addKids((ViewGroup) c, out); else if (c != null) out.add(c); return; }
        if (v instanceof FrameLayout) { FrameLayout g = (FrameLayout) v; if (g.getChildCount() == 1) { collect(g.getChildAt(0), out); return; } addKids(g, out); return; }
        if (v instanceof LinearLayout && ((LinearLayout) v).getOrientation() == LinearLayout.VERTICAL && ((LinearLayout) v).getChildCount() > 1) { addKids((ViewGroup) v, out); return; }
        out.add(v);
    }
    private static void addKids(ViewGroup g, List<View> out) { for (int i = 0; i < g.getChildCount(); i++) if (g.getChildAt(i).getVisibility() != GONE) out.add(g.getChildAt(i)); }

    private static void reset(View page) { List<View> l = new ArrayList<>(); collect(page, l); for (View v : l) fly(v, 0, 0, 1, 1, 1); }

    private static void fly(View v, float off, int k, int n, int w, float rotScale) {
        if (v instanceof BoardView) { ((BoardView) v).fly(off); return; }
        float f = off == 0 ? 0 : frac(off, k, n);
        v.setTranslationX(f * w); v.setRotation(f * ROT * rotScale);
    }

    void setPos(float p) {
        pos = p;
        int w = getWidth(), h = getHeight(), near = Math.round(p);
        for (int i = 0; i < count(); i++) {
            View pg = getChildAt(i);
            boolean show = i == near;
            pg.setVisibility(show ? VISIBLE : INVISIBLE);
            if (!show) continue;
            float off = i - p;
            List<View> l = new ArrayList<>(); collect(pg, l);
            for (int k = 0; k < l.size(); k++) {
                View v = l.get(k);
                float big = (v.getWidth() > w * 0.6f && v.getHeight() > h * 0.35f) ? 0.12f : 1f; // wall-sized things barely spin
                fly(v, Math.abs(off) < 0.0005f ? 0 : off, k, l.size(), w, big);
            }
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
                if (animating) { stop(); beginDrag(e); return true; } // catch a page that is still flying
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = e.getX() - downX, dy = e.getY() - downY;
                if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.1f) { beginDrag(e); return true; }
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
        if (!dragging) { int am = e.getActionMasked(); if (am == MotionEvent.ACTION_DOWN) { downX = e.getX(); downY = e.getY(); if (animating) { stop(); beginDrag(e); } return true; } if (am == MotionEvent.ACTION_MOVE) { float dx = e.getX() - downX, dy = e.getY() - downY; if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.1f) beginDrag(e); } return true; }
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
                float prog = pos - startPage + v * 0.12f; int t = prog > 0.22f ? startPage + 1 : prog < -0.22f ? startPage - 1 : startPage;
                t = Math.max(startPage - 1, Math.min(startPage + 1, t));
                animateTo(t);
                return true;
            }
        }
        return true;
    }
}
