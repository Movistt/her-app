package com.her.nativeapp;

import android.graphics.*;
import java.util.HashMap;

/** Decorations that can be pinned on the picture wall. Sizes are wall units; draw() paints into (0,0,w,h). */
final class Deco {
    static final String[] TYPES = {"flowers", "lights", "colorlights", "bulb", "wreath"};
    static final String[] NAMES = {"Flower garland", "String lights", "Colour lights", "Hanging bulb", "Flower wreath"};
    static final float[][] SIZE = {{300, 80}, {300, 80}, {300, 80}, {50, 150}, {150, 150}};

    private static final Paint stem = new Paint(Paint.ANTI_ALIAS_FLAG), leaf = new Paint(Paint.ANTI_ALIAS_FLAG), petal = new Paint(Paint.ANTI_ALIAS_FLAG), inner = new Paint(Paint.ANTI_ALIAS_FLAG), core = new Paint(Paint.ANTI_ALIAS_FLAG), p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final HashMap<String, Vines> cache = new HashMap<>();
    static {
        stem.setStyle(Paint.Style.STROKE); stem.setStrokeWidth(1.6f); stem.setStrokeCap(Paint.Cap.ROUND); stem.setColor(0xFFA9B39A);
        leaf.setColor(0xFFB9C3A8); petal.setColor(0xFFE8735F); petal.setAlpha(230); inner.setColor(0xFFD4604E); core.setColor(0xFFF2D39C);
    }
    private static final int[] RAINBOW = {0xFFFF8A80, 0xFFFFD27A, 0xFF9BE28F, 0xFF7FC8FF, 0xFFC59BFF};

    static int index(String type) { for (int i = 0; i < TYPES.length; i++) if (TYPES[i].equals(type)) return i; return 0; }
    static float w(String type) { return SIZE[index(type)][0]; }
    static float h(String type) { return SIZE[index(type)][1]; }

    private static float bez(float a, float b, float c, float t) { float u = 1 - t; return u * u * a + 2 * u * t * b + t * t * c; }

    static void draw(Canvas c, String type, float w, float h) {
        switch (type) {
            case "flowers": swag(c, w, h); break;
            case "wreath": Vines v = cache.get("wreath"); if (v == null) { v = Vines.wreath(w); cache.put("wreath", v); } v.draw(c, stem, leaf, petal, inner, core); break;
            case "bulb": bulb(c, w, h); break;
            default: lights(c, w, h, type.equals("colorlights"));
        }
    }

    private static void swag(Canvas c, float w, float h) {
        Vines v = cache.get("swag"); if (v == null) { v = Vines.swag(w, h); cache.put("swag", v); }
        v.draw(c, stem, leaf, petal, inner, core);
    }

    private static void lights(Canvas c, float w, float h, boolean colour) {
        float y0 = 6, cy = h * 1.7f;
        Path wire = new Path(); wire.moveTo(4, y0); wire.quadTo(w / 2, cy, w - 4, y0);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.4f); p.setColor(0xFF6B625A); c.drawPath(wire, p);
        p.setStyle(Paint.Style.FILL);
        int n = 9;
        for (int i = 0; i < n; i++) {
            float t = (i + 0.7f) / (n + 0.4f), x = bez(4, w / 2, w - 4, t), y = bez(y0, cy, y0, t) + 6;
            int col = colour ? RAINBOW[i % RAINBOW.length] : 0xFFFFD27A;
            p.setColor(col); p.setAlpha(45); c.drawCircle(x, y + 2, 13, p);
            p.setColor(col); p.setAlpha(100); c.drawCircle(x, y + 2, 8.5f, p);
            p.setColor(0xFF4A423C); c.drawRect(x - 2, y - 4, x + 2, y - 1, p);
            p.setColor(col); c.drawOval(x - 3.6f, y - 2, x + 3.6f, y + 8, p);
            p.setColor(0xFFFFFFFF); p.setAlpha(150); c.drawCircle(x - 1, y + 1, 1.2f, p);
        }
    }

    private static void bulb(Canvas c, float w, float h) {
        float x = w / 2, by = h * 0.62f, r = w * 0.36f;
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.4f); p.setColor(0xFF6B625A); c.drawLine(x, 0, x, by - r - 12, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFD27A); p.setAlpha(40); c.drawCircle(x, by, r * 2.4f, p);
        p.setAlpha(90); c.drawCircle(x, by, r * 1.55f, p);
        p.setColor(0xFF4A423C); c.drawRoundRect(x - 5, by - r - 12, x + 5, by - r + 1, 2, 2, p);
        p.setColor(0xFFFFD27A); c.drawCircle(x, by, r, p);
        p.setColor(0xFFFFFFFF); p.setAlpha(140); c.drawCircle(x - r * 0.3f, by - r * 0.3f, r * 0.25f, p);
    }
}
