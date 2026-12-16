package com.her.nativeapp;

import android.graphics.*;
import java.util.ArrayList;

/**
 * Flowering vines (port of vine.js): garland, hanging strands, corner clusters and a wreath. Units are dp.
 * Every part knows when it grows (seconds on the intro clock), so the start animation can draw them stem by stem.
 */
final class Vines {
    static final float DONE = 99f; // clock value meaning "fully grown"
    final ArrayList<Path> stems = new ArrayList<>();
    final ArrayList<float[]> stemT = new ArrayList<>(); // t0, duration
    final ArrayList<float[]> leaves = new ArrayList<>(), flowers = new ArrayList<>(), buds = new ArrayList<>();
    private static final Path LEAF = new Path();
    static { LEAF.moveTo(0, 0); LEAF.cubicTo(3, -4.6f, 9, -5.2f, 13.5f, 0); LEAF.cubicTo(9, 5.2f, 3, 4.6f, 0, 0); LEAF.close(); }
    private float bt0, bdur = 0.001f;

    private void branch(Path path, float leafGap, float leafScale, float[][] fl, float[] bu, long seed, float skipStart) {
        PathMeasure pm = new PathMeasure(path, false); float L = pm.getLength();
        stems.add(path); stemT.add(new float[]{bt0, bdur});
        float[] pos = new float[2], tan = new float[2];
        long[] r = {seed};
        java.util.function.Supplier<Float> rnd = () -> { r[0] = (r[0] * 16807L) % 2147483647L; return r[0] / 2147483647f; };
        float side = 1;
        for (float s = skipStart; s < L - 6; s += leafGap) {
            boolean near = false; for (float[] f : fl) if (Math.abs(f[0] * L - s) < 14) near = true;
            if (near) continue;
            pm.getPosTan(s, pos, tan); side = -side;
            float ang = (float) Math.toDegrees(Math.atan2(tan[1], tan[0]));
            leaves.add(new float[]{pos[0], pos[1], ang + side * (38 + rnd.get() * 12), leafScale * (0.75f + rnd.get() * 0.45f), bt0 + bdur * s / L});
        }
        for (float[] f : fl) { pm.getPosTan(Math.min(L, f[0] * L), pos, tan); flowers.add(new float[]{pos[0], pos[1], f[1], Math.round(rnd.get() * 72), bt0 + bdur * f[0] + 0.1f}); }
        for (float b : bu) { pm.getPosTan(b * L, pos, tan); buds.add(new float[]{pos[0], pos[1], bt0 + bdur * b + 0.1f}); }
    }

    private void at(float t0, float dur) { bt0 = t0; bdur = dur; }

    private static float[][] F(float... v) { float[][] o = new float[v.length / 2][]; for (int i = 0; i < o.length; i++) o[i] = new float[]{v[2 * i], v[2 * i + 1]}; return o; }

    static Vines garden(float W, float H, float top, float bottom) {
        Vines v = new Vines();
        float sag = Math.max(26, Math.min(56, H * 0.055f)), y0 = top, mid = W / 2;
        Path l = new Path(); l.moveTo(-12, y0); l.quadTo(W * 0.25f, y0 + sag * 2, mid, y0 + sag * 0.35f);
        v.at(0, 1.0f); v.branch(l, 19, 1, F(0.34f, 1.0f, 0.97f, 1.45f), new float[]{0.62f}, 5, 6);
        Path r = new Path(); r.moveTo(W + 12, y0); r.quadTo(W * 0.75f, y0 + sag * 2, mid, y0 + sag * 0.35f);
        v.at(0, 1.0f); v.branch(r, 19, 1, F(0.4f, 1.1f), new float[]{0.7f}, 11, 6);
        v.flowers.add(new float[]{mid + 13, y0 + sag * 0.35f + 9, 0.95f, 20, 1.0f});
        float lg = Math.max(60, Math.min(170, H * 0.17f));
        float[][] st = {{W * 0.075f, lg, 9, 7}, {W * 0.19f, lg * 0.5f, -6, 13}, {W * 0.925f, lg * 0.75f, -9, 17}};
        for (float[] s : st) {
            float x = s[0], len = s[1], w = s[2];
            boolean left = x < mid; float x0 = left ? -12 : W + 12; float t = Math.abs(x - x0) / Math.abs(mid - x0);
            float a = y0, c = y0 + sag * 2, b = y0 + sag * 0.35f;
            float ys = (1 - t) * (1 - t) * a + 2 * (1 - t) * t * c + t * t * b;
            Path p = new Path(); p.moveTo(x, ys); p.cubicTo(x + w, ys + len * 0.35f, x - w, ys + len * 0.7f, x + w * 0.4f, ys + len);
            v.at(t, 0.7f); v.branch(p, 17, 0.85f, F(1, 1.15f), new float[0], (long) s[3], 10);
        }
        float[][] cl = {{W * 0.07f, 1, 21}, {W * 0.93f, -1, 31}};
        float[][] stems = {{0, 62, 10}, {14, 42, -6}, {-12, 34, 8}};
        for (float[] c : cl) for (int i = 0; i < 3; i++) {
            float dir = c[1], x = c[0] + stems[i][0] * dir, h = stems[i][1], bend = stems[i][2], g = bottom;
            Path p = new Path(); p.moveTo(x, g); p.quadTo(x + bend * dir, g - h * 0.6f, x + bend * 0.4f * dir, g - h);
            v.at(1.9f + i * 0.12f, 0.8f); v.branch(p, 15, 0.8f, i == 2 ? new float[0][] : F(1, i > 0 ? 0.95f : 1.2f), i == 2 ? new float[]{1} : new float[0], (long) c[2] + i, 8);
        }
        return v;
    }

    static Vines swag(float W, float H) {
        Vines v = new Vines(); Path p = new Path(); p.moveTo(4, 6); p.quadTo(W / 2, H * 1.7f, W - 4, 6);
        v.at(0, 1); v.branch(p, 17, 1, F(0.14f, 1.1f, 0.3f, 0.85f, 0.5f, 1.3f, 0.7f, 0.85f, 0.86f, 1.1f), new float[]{0.22f, 0.4f, 0.6f, 0.78f, 0.96f}, 3, 6);
        return v;
    }

    static Vines wreath(float size) {
        Vines v = new Vines();
        float c = size / 2, R = c - 12;
        double a0 = Math.toRadians(112);
        Path p = new Path(); p.moveTo((float) (c + R * Math.cos(a0)), (float) (c + R * Math.sin(a0)));
        p.arcTo(new RectF(c - R, c - R, c + R, c + R), 112, 316);
        v.at(1.0f, 1.1f); v.branch(p, 15, 0.9f, F(0.07f, 1.35f, 0.15f, 1.0f, 0.56f, 1.15f, 0.93f, 1.05f), new float[]{0.62f, 0.86f}, 9, 4);
        return v;
    }

    private static float pop(float k) { // 0 -> 1.35 -> 1 over 0.45 s
        k = k / 0.45f; if (k <= 0) return 0; if (k >= 1) return 1;
        return k < 0.6f ? 1.35f * (k / 0.6f) : 1.35f - 0.35f * ((k - 0.6f) / 0.4f);
    }

    void draw(Canvas cv, Paint stem, Paint leaf, Paint petal, Paint inner, Paint core) { draw(cv, stem, leaf, petal, inner, core, DONE); }

    /** tv = seconds on the vine clock; DONE draws everything. */
    void draw(Canvas cv, Paint stem, Paint leaf, Paint petal, Paint inner, Paint core, float tv) {
        for (int i = 0; i < stems.size(); i++) {
            float[] tt = stemT.get(i); float k = (tv - tt[0]) / tt[1];
            if (k <= 0) continue;
            if (k >= 1) { cv.drawPath(stems.get(i), stem); continue; }
            float e = k < 0.5f ? 2 * k * k : 1 - 2 * (1 - k) * (1 - k); // ease in-out
            PathMeasure pm = new PathMeasure(stems.get(i), false); Path seg = new Path(); pm.getSegment(0, pm.getLength() * e, seg, true); cv.drawPath(seg, stem);
        }
        for (float[] l : leaves) { float s = tv >= DONE ? 1 : pop(tv - l[4]); if (s <= 0) continue; cv.save(); cv.translate(l[0], l[1]); cv.rotate(l[2]); cv.scale(l[3] * s, l[3] * s); cv.drawPath(LEAF, leaf); cv.restore(); }
        for (float[] b : buds) { float s = tv >= DONE ? 1 : pop(tv - b[2]); if (s <= 0) continue; cv.save(); cv.translate(b[0], b[1]); cv.scale(s, s); cv.drawOval(-3.2f, -4.4f, 3.2f, 4.4f, petal); cv.drawCircle(0, -1, 1.3f, core); cv.restore(); }
        for (float[] f : flowers) {
            float s = 1, rot = 0;
            if (tv < DONE) { float k = (tv - f[4]) / 0.6f; if (k <= 0) continue; if (k < 1) { s = k < 0.65f ? 1.3f * (k / 0.65f) : 1.3f - 0.3f * ((k - 0.65f) / 0.35f); rot = k < 0.65f ? -90 + 98 * (k / 0.65f) : 8 * (1 - (k - 0.65f) / 0.35f); } }
            cv.save(); cv.translate(f[0], f[1]); cv.rotate(f[3] + rot); cv.scale(f[2] * s, f[2] * s);
            for (int k = 0; k < 5; k++) { cv.save(); cv.rotate(k * 72); cv.drawOval(-4.3f, -12.6f, 4.3f, 0.2f, petal); cv.restore(); }
            for (int k = 0; k < 5; k++) { cv.save(); cv.rotate(k * 72 + 36); cv.drawOval(-2.4f, -7.4f, 2.4f, 0.2f, inner); cv.restore(); }
            cv.drawCircle(0, 0, 2.4f, core); cv.restore();
        }
    }
}
