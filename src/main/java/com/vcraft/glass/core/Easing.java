package com.vcraft.glass.core;

/** Small easing helpers for UI animation. */
public final class Easing {
    private Easing() {}

    public static float clamp01(float t) { return t < 0f ? 0f : Math.min(t, 1f); }

    public static float outCubic(float t) {
        t = clamp01(t);
        float u = 1f - t;
        return 1f - u * u * u;
    }

    public static float inOutCubic(float t) {
        t = clamp01(t);
        return t < 0.5f ? 4f * t * t * t : 1f - (float) Math.pow(-2f * t + 2f, 3) / 2f;
    }

    /** Overshooting ease used for pop-in animations. */
    public static float outBack(float t) {
        t = clamp01(t);
        float c1 = 1.70158f, c3 = c1 + 1f;
        float u = t - 1f;
        return 1f + c3 * u * u * u + c1 * u * u;
    }

    /** Frame-rate independent exponential smoothing toward a target. */
    public static float damp(float current, float target, float sharpness, float dtSeconds) {
        float k = 1f - (float) Math.exp(-sharpness * dtSeconds);
        return current + (target - current) * k;
    }

    public static int lerpColor(int a, int b, float t) {
        t = clamp01(t);
        int aa = (a >>> 24), ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int ba = (b >>> 24), br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return ((int) (aa + (ba - aa) * t) << 24) | ((int) (ar + (br - ar) * t) << 16)
                | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }

    public static int withAlpha(int rgb, float alpha) {
        return ((int) (clamp01(alpha) * 255f + 0.5f) << 24) | (rgb & 0xFFFFFF);
    }
}
