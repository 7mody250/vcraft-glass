package com.vcraft.glass.ui;

import com.vcraft.glass.core.Easing;

import java.util.ArrayList;
import java.util.List;

/** Rounded, gradient and glass drawing helpers built only on {@link Canvas#fill}. */
public final class Painter {
    private Painter() {}

    /** Multiplies the alpha of an ARGB colour. */
    public static int mulAlpha(int argb, float m) {
        int a = (int) ((argb >>> 24) * Easing.clamp01(m) + 0.5f);
        return (a << 24) | (argb & 0xFFFFFF);
    }

    public static int argb(int rgb, float alpha) { return Easing.withAlpha(rgb, alpha); }

    /** Horizontal inset (px) of the corner arc at row i from the top, for radius r. */
    private static int inset(int r, int i) {
        float dy = r - i - 0.5f;
        return r - Math.round((float) Math.sqrt(Math.max(0f, r * r - dy * dy)));
    }

    public static void roundRect(Canvas c, int x, int y, int w, int h, int r, int argb) {
        if (w <= 0 || h <= 0 || (argb >>> 24) == 0) return;
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        if (h - 2 * r > 0) c.fill(x, y + r, x + w, y + h - r, argb);
        for (int i = 0; i < r; i++) {
            int in = inset(r, i);
            c.fill(x + in, y + i, x + w - in, y + i + 1, argb);
            c.fill(x + in, y + h - 1 - i, x + w - in, y + h - i, argb);
        }
    }

    /** Vertical gradient inside a rounded rectangle. */
    public static void roundRectV(Canvas c, int x, int y, int w, int h, int r, int top, int bottom) {
        if (w <= 0 || h <= 0) return;
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        final int strip = 3;
        for (int i = 0; i < r; i++) {
            int in = inset(r, i);
            c.fill(x + in, y + i, x + w - in, y + i + 1, Easing.lerpColor(top, bottom, (i + 0.5f) / h));
            int j = h - 1 - i;
            c.fill(x + in, y + j, x + w - in, y + j + 1, Easing.lerpColor(top, bottom, (j + 0.5f) / h));
        }
        for (int yy = r; yy < h - r; yy += strip) {
            int hh = Math.min(strip, h - r - yy);
            c.fill(x, y + yy, x + w, y + yy + hh, Easing.lerpColor(top, bottom, (yy + hh * 0.5f) / h));
        }
    }

    /** 1px rounded outline with a vertical colour ramp. */
    public static void roundOutline(Canvas c, int x, int y, int w, int h, int r, int top, int bottom) {
        if (w <= 2 || h <= 2) return;
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        for (int i = 0; i < h; i++) {
            int col = Easing.lerpColor(top, bottom, (i + 0.5f) / h);
            int d = Math.min(i, h - 1 - i);
            if (d == 0) {                       // top / bottom edge
                int in = r > 0 ? inset(r, 0) : 0;
                c.fill(x + in, y + i, x + w - in, y + i + 1, col);
            } else if (d < r) {                 // corner arc rows
                int in = inset(r, d), prev = inset(r, d - 1);
                int run = Math.max(in + 1, prev);
                c.fill(x + in, y + i, x + run, y + i + 1, col);
                c.fill(x + w - run, y + i, x + w - in, y + i + 1, col);
            } else {                            // straight sides
                c.fill(x, y + i, x + 1, y + i + 1, col);
                c.fill(x + w - 1, y + i, x + w, y + i + 1, col);
            }
        }
    }

    /** Soft drop shadow made of a few expanding translucent rounded rects. */
    public static void shadow(Canvas c, int x, int y, int w, int h, int r, int rgb, float strength) {
        for (int k = 8; k >= 1; k--) {
            float a = strength * 0.028f * (9 - k) / 8f;
            roundRect(c, x - k, y - k + 5, w + 2 * k, h + 2 * k, r + k, argb(rgb, a));
        }
    }

    /**
     * The liquid-glass surface: shadow, tinted gradient body, soft inner glow, a specular gloss band
     * across the top, and a gradient rim that is bright at the top edge and faint at the bottom.
     */
    public static void glass(Canvas c, int x, int y, int w, int h, int r, Palette p, float opacity, boolean withShadow) {
        if (withShadow) shadow(c, x, y, w, h, r, 0x000000, p.dark ? 1.0f : 0.55f);
        roundRectV(c, x, y, w, h, r, argb(p.panelTop, opacity), argb(p.panelBottom, Math.min(1f, opacity * 0.9f)));
        // gloss: bright cap fading out
        int gh = Math.max(6, h / 5);
        roundRectV(c, x + 2, y + 2, w - 4, gh, Math.max(1, r - 2), p.gloss, p.gloss & 0x00FFFFFF);
        // inner bottom glow
        roundRectV(c, x + 3, y + h - Math.max(8, h / 8) - 2, w - 6, Math.max(8, h / 8), Math.max(1, r - 3),
                argb(p.accent, 0f), argb(p.accent, p.dark ? 0.07f : 0.05f));
        roundOutline(c, x, y, w, h, r, p.edgeTop, p.edgeBottom);
    }

    // ------------------------------------------------------------ text helpers

    public static String ellipsize(Canvas c, String s, int maxW) {
        if (c.textWidth(s) <= maxW) return s;
        String dots = "...";
        int dw = c.textWidth(dots);
        int end = s.length();
        while (end > 0 && c.textWidth(s.substring(0, end)) + dw > maxW) end--;
        return s.substring(0, Math.max(0, end)).stripTrailing() + dots;
    }

    public static List<String> wrap(Canvas c, String s, int maxW) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : s.split(" ")) {
            String t = line.isEmpty() ? word : line + " " + word;
            if (c.textWidth(t) <= maxW || line.isEmpty()) line = new StringBuilder(t);
            else { out.add(line.toString()); line = new StringBuilder(word); }
        }
        if (!line.isEmpty()) out.add(line.toString());
        return out;
    }

    public static int hsv(float h, float s, float v) {
        h = ((h % 360f) + 360f) % 360f / 60f;
        int i = (int) h;
        float f = h - i, p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f));
        float r, g, b;
        switch (i) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return ((int) (r * 255 + .5f) << 16) | ((int) (g * 255 + .5f) << 8) | (int) (b * 255 + .5f);
    }
          }
