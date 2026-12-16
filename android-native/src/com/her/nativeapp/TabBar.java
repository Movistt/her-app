package com.her.nativeapp;

import android.content.Context;
import android.graphics.*;
import android.view.*;

/** Floating tab bar. The pill is driven by the pager position, so it follows your finger exactly. */
final class TabBar extends View {
    private static final String[] LABELS = {"Home", "Pictures", "Letters", "About her", "Wishlist"};
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), tp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float d;
    private float pos;
    private final float[] x = new float[5], w = new float[5];
    Pager pager;

    TabBar(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        tp.setTextSize(14 * d); tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        setClickable(true);
    }

    private float target, vel, sq; private boolean running; private long lastNs;
    private final Choreographer.FrameCallback tick = new Choreographer.FrameCallback() {
        @Override public void doFrame(long ns) {
            float dt = lastNs == 0 ? 1f / 60 : Math.min(0.034f, (ns - lastNs) / 1e9f); lastNs = ns;
            final float k = 190f, c = 2f * (float) Math.sqrt(k) * 0.8f;
            vel += (-k * (pos - target) - c * vel) * dt; pos += vel * dt;
            sq = Math.min(0.14f, Math.abs(vel) * 0.035f);
            if (Math.abs(pos - target) < 0.002f && Math.abs(vel) < 0.02f) { pos = target; vel = 0; sq = 0; running = false; lastNs = 0; invalidate(); return; }
            invalidate(); Choreographer.getInstance().postFrameCallback(this);
        }
    };

    /** liquid pill: chases the pager position with a springy overshoot and squashes while moving */
    private boolean inited;
    void setPos(float p) { target = p; if (!inited) { inited = true; pos = p; invalidate(); return; } if (!running) { running = true; lastNs = 0; Choreographer.getInstance().postFrameCallback(tick); } }

    private void layoutTabs() {
        float base = 44 * d, inner = getWidth() - 20 * d, sum = 0;
        for (int i = 0; i < 5; i++) {
            float act = Math.max(0, 1 - Math.abs(pos - i));
            w[i] = base + act * (tp.measureText(LABELS[i]) + 7 * d);
            sum += w[i];
        }
        float gap = Math.max(0, (inner - sum) / 4), cx = 10 * d;
        for (int i = 0; i < 5; i++) { x[i] = cx; cx += w[i] + gap; }
    }

    @Override protected void onDraw(Canvas c) {
        layoutTabs();
        float h = getHeight(), th = 44 * d, top = (h - th) / 2;
        p.setStyle(Paint.Style.FILL); p.setColor(Theme.bar);
        c.drawRoundRect(0, 0, getWidth(), h, h / 2, h / 2, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(0.5f * d); p.setColor(Theme.sep);
        c.drawRoundRect(0, 0, getWidth(), h, h / 2, h / 2, p);
        int a = Math.max(0, Math.min(3, (int) Math.floor(pos))); float f = Math.max(0, Math.min(1, pos - a));
        if (pos < 0) { a = 0; f = 0; } if (pos > 4) { a = 3; f = 1; }
        float pl = x[a] + (x[a + 1] - x[a]) * f, pw = w[a] + (w[a + 1] - w[a]) * f;
        p.setStyle(Paint.Style.FILL); p.setColor(Theme.accent);
        float sh = th * sq / 2; c.drawRoundRect(pl, top + sh, pl + pw, top + th - sh, th / 2, th / 2, p);
        for (int i = 0; i < 5; i++) {
            float act = Math.max(0, 1 - Math.abs(pos - i)), tw = tp.measureText(LABELS[i]);
            float cw = 21 * d + act * (7 * d + tw), sx = x[i] + (w[i] - cw) / 2, cy = h / 2;
            int col = blend(Theme.text2, Theme.onAccent, act);
            drawIcon(c, i, sx + 10.5f * d, cy, col, act);
            if (act > 0.02f) {
                float ta = Math.max(0f, Math.min(1f, (act - 0.55f) / 0.4f)), tsl = Math.max(0f, Math.min(1f, (act - 0.4f) / 0.6f));
                if (ta <= 0f) continue;
                tp.setColor(col); tp.setAlpha((int) (255 * ta));
                c.save(); c.clipRect(Math.max(sx + 26 * d, pl + 10 * d), 0, Math.min(sx + cw, pl + pw - 8 * d), h); c.drawText(LABELS[i], sx + 28 * d - (1 - tsl) * 40 * d, cy + 5 * d, tp); c.restore();
            }
        }
    }

    private static int blend(int a, int b, float t) {
        return Color.argb(255, (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t), (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t), (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    private void drawIcon(Canvas c, int i, float cx, float cy, int col, float act) {
        float s = 21 * d / 24f;
        c.save(); c.translate(cx - 12 * s, cy - 12 * s); c.scale(s, s);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.8f + act * .2f); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(col);
        path.reset();
        switch (i) {
            case 0: path.moveTo(3.5f, 11f); path.lineTo(12, 4f); path.lineTo(20.5f, 11f); path.moveTo(5.5f, 9.8f); path.lineTo(5.5f, 20f); path.lineTo(18.5f, 20f); path.lineTo(18.5f, 9.8f); path.moveTo(10, 20f); path.lineTo(10, 14f); path.lineTo(14, 14f); path.lineTo(14, 20f); break;
            case 1: path.addRoundRect(new RectF(3.5f, 4.5f, 20.5f, 19.5f), 3, 3, Path.Direction.CW); path.moveTo(3.5f, 15.5f); path.lineTo(9, 10.5f); path.lineTo(14, 15f); path.lineTo(16.5f, 12.8f); path.lineTo(20.5f, 16.5f); path.addCircle(15.5f, 9f, 1.4f, Path.Direction.CW); break;
            case 2: path.addRoundRect(new RectF(3, 5.5f, 21, 18.5f), 2.5f, 2.5f, Path.Direction.CW); path.moveTo(3.8f, 7f); path.lineTo(12, 13f); path.lineTo(20.2f, 7f); break;
            case 3: path.moveTo(12, 20f); path.cubicTo(5, 15f, 3, 11.5f, 3, 8.5f); path.cubicTo(3, 5.8f, 5.1f, 4f, 7.4f, 4f); path.cubicTo(9.3f, 4f, 11f, 5.2f, 12, 7f); path.cubicTo(13, 5.2f, 14.7f, 4f, 16.6f, 4f); path.cubicTo(18.9f, 4f, 21, 5.8f, 21, 8.5f); path.cubicTo(21, 11.5f, 19, 15f, 12, 20f); break;
            default: path.addRoundRect(new RectF(4, 9.5f, 20, 20f), 2, 2, Path.Direction.CW); path.addRect(3, 6.5f, 21, 9.5f, Path.Direction.CW); path.moveTo(12, 6.5f); path.lineTo(12, 20f); path.moveTo(12, 6.5f); path.cubicTo(9, 6.5f, 7, 5f, 8.2f, 3.8f); path.cubicTo(9.6f, 2.6f, 12, 4.5f, 12, 6.5f); path.moveTo(12, 6.5f); path.cubicTo(15, 6.5f, 17, 5f, 15.8f, 3.8f); path.cubicTo(14.4f, 2.6f, 12, 4.5f, 12, 6.5f);
        }
        p.setStrokeWidth((1.8f + act * .2f) * 1f);
        c.drawPath(path, p);
        c.restore();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_UP && pager != null) {
            layoutTabs();
            int best = 0; float bd = 1e9f;
            for (int i = 0; i < 5; i++) { float dd = Math.abs(e.getX() - (x[i] + w[i] / 2)); if (dd < bd) { bd = dd; best = i; } }
            pager.animateTo(best);
        }
        return true;
    }
}
