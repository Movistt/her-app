package com.her.nativeapp;

import android.graphics.*;
import java.util.ArrayList;

/** Flowering vines (port of vine.js): garland, hanging strands, corner clusters and a wreath. Units are dp. */
final class Vines {
    final ArrayList<Path> stems = new ArrayList<>();
    final ArrayList<float[]> leaves = new ArrayList<>(), flowers = new ArrayList<>(), buds = new ArrayList<>();
    private static final Path LEAF = new Path();
    static { LEAF.moveTo(0, 0); LEAF.cubicTo(3, -4.6f, 9, -5.2f, 13.5f, 0); LEAF.cubicTo(9, 5.2f, 3, 4.6f, 0, 0); LEAF.close(); }

    private void branch(Path path, float leafGap, float leafScale, float[][] fl, float[] bu, long seed, float skipStart) {
        PathMeasure pm = new PathMeasure(path, false); float L = pm.getLength();
        stems.add(path);
        float[] pos = new float[2], tan = new float[2];
        long[] r = {seed};
        java.util.function.Supplier<Float> rnd = () -> { r[0] = (r[0] * 16807L) % 2147483647L; return r[0] / 2147483647f; };
        float side = 1;
        for (float s = skipStart; s < L - 6; s += leafGap) {
            boolean near = false; for (float[] f : fl) if (Math.abs(f[0] * L - s) < 14) near = true;
            if (near) continue;
            pm.getPosTan(s, pos, tan); side = -side;
            float ang = (float) Math.toDegrees(Math.atan2(tan[1], tan[0]));
            leaves.add(new float[]{pos[0], pos[1], ang + side * (38 + rnd.get() * 12), leafScale * (0.75f + rnd.get() * 0.45f)});
        }
        for (float[] f : fl) { pm.getPosTan(Math.min(L, f[0] * L), pos, tan); flowers.add(new float[]{pos[0], pos[1], f[1], Math.round(rnd.get() * 72)}); }
        for (float b : bu) { pm.getPosTan(b * L, pos, tan); buds.add(new float[]{pos[0], pos[1]}); }
    }

    private static float[][] F(float... v) { float[][] o = new float[v.length / 2][]; for (int i = 0; i < o.length; i++) o[i] = new float[]{v[2 * i], v[2 * i + 1]}; return o; }

    static Vines garden(float W, float H, float top, float bottom) {
        Vines v = new Vines();
        float sag = Math.max(26, Math.min(56, H * 0.055f)), y0 = top, mid = W / 2;
        Path l = new Path(); l.moveTo(-12, y0); l.quadTo(W * 0.25f, y0 + sag * 2, mid, y0 + sag * 0.35f);
        v.branch(l, 19, 1, F(0.34f, 1.0f, 0.97f, 1.45f), new float[]{0.62f}, 5, 6);
        Path r = new Path(); r.moveTo(W + 12, y0); r.quadTo(W * 0.75f, y0 + sag * 2, mid, y0 + sag * 0.35f);
        v.branch(r, 19, 1, F(0.4f, 1.1f), new float[]{0.7f}, 11, 6);
        v.flowers.add(new float[]{mid + 13, y0 + sag * 0.35f + 9, 0.95f, 20});
        float lg = Math.max(60, Math.min(170, H * 0.17f));
        float[][] st = {{W * 0.075f, lg, 9, 7}, {W * 0.19f, lg * 0.5f, -6, 13}, {W * 0.925f, lg * 0.75f, -9, 17}};
        for (float[] s : st) {
            float x = s[0], len = s[1], w = s[2];
            boolean left = x < mid; float x0 = left ? -12 : W + 12; float t = Math.abs(x - x0) / Math.abs(mid - x0);
            float a = y0, c = y0 + sag * 2, b = y0 + sag * 0.35f;
            float ys = (1 - t) * (1 - t) * a + 2 * (1 - t) * t * c + t * t * b;
            Path p = new Path(); p.moveTo(x, ys); p.cubicTo(x + w, ys + len * 0.35f, x - w, ys + len * 0.7f, x + w * 0.4f, ys + len);
            v.branch(p, 17, 0.85f, F(1, 1.15f), new float[0], (long) s[3], 10);
        }
        float[][] cl = {{W * 0.07f, 1, 21}, {W * 0.93f, -1, 31}};
        float[][] stems = {{0, 62, 10}, {14, 42, -6}, {-12, 34, 8}};
        for (float[] c : cl) for (int i = 0; i < 3; i++) {
            float dir = c[1], x = c[0] + stems[i][0] * dir, h = stems[i][1], bend = stems[i][2], g = bottom;
            Path p = new Path(); p.moveTo(x, g); p.quadTo(x + bend * dir, g - h * 0.6f, x + bend * 0.4f * dir, g - h);
            v.branch(p, 15, 0.8f, i == 2 ? new float[0][] : F(1, i > 0 ? 0.95f : 1.2f), i == 2 ? new float[]{1} : new float[0], (long) c[2] + i, 8);
        }
        return v;
    }

    static Vines wreath(float size) {
        Vines v = new Vines();
        float c = size / 2, R = c - 12;
        double a0 = Math.toRadians(112);
        Path p = new Path(); p.moveTo((float) (c + R * Math.cos(a0)), (float) (c + R * Math.sin(a0)));
        p.arcTo(new RectF(c - R, c - R, c + R, c + R), 112, 316);
        v.branch(p, 15, 0.9f, F(0.07f, 1.35f, 0.15f, 1.0f, 0.56f, 1.15f, 0.93f, 1.05f), new float[]{0.62f, 0.86f}, 9, 4);
        return v;
    }

    void draw(Canvas cv, Paint stem, Paint leaf, Paint petal, Paint inner, Paint core) {
        for (Path p : stems) cv.drawPath(p, stem);
        for (float[] l : leaves) { cv.save(); cv.translate(l[0], l[1]); cv.rotate(l[2]); cv.scale(l[3], l[3]); cv.drawPath(LEAF, leaf); cv.restore(); }
        for (float[] b : buds) { cv.save(); cv.translate(b[0], b[1]); cv.drawOval(-3.2f, -4.4f, 3.2f, 4.4f, petal); cv.drawCircle(0, -1, 1.3f, core); cv.restore(); }
        for (float[] f : flowers) {
            cv.save(); cv.translate(f[0], f[1]); cv.rotate(f[3]); cv.scale(f[2], f[2]);
            for (int k = 0; k < 5; k++) { cv.save(); cv.rotate(k * 72); cv.drawOval(-4.3f, -12.6f, 4.3f, 0.2f, petal); cv.restore(); }
            for (int k = 0; k < 5; k++) { cv.save(); cv.rotate(k * 72 + 36); cv.drawOval(-2.4f, -7.4f, 2.4f, 0.2f, inner); cv.restore(); }
            cv.drawCircle(0, 0, 2.4f, core); cv.restore();
        }
    }
}
