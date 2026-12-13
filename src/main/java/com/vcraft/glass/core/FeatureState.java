package com.vcraft.glass.core;

/**
 * Mutable per-feature settings. Fields are volatile so render threads can read them without locking;
 * all writes go through {@link GlassConfig} which also handles persistence and notification.
 */
public final class FeatureState {
    public static final int NO_COLOR = -1;

    volatile boolean enabled;
    volatile float intensity = 1f, size = 1f, speed = 1f, duration = 1f, opacity = 1f;
    /** 0xRRGGBB, or {@link #NO_COLOR} to keep the effect's own colours. */
    volatile int color = NO_COLOR;
    volatile Preset quality = Preset.HIGH;

    public boolean enabled() { return enabled; }
    public int color() { return color; }
    public Preset quality() { return quality; }

    public float get(Param p) {
        return switch (p) {
            case INTENSITY -> intensity;
            case SIZE -> size;
            case SPEED -> speed;
            case DURATION -> duration;
            case OPACITY -> opacity;
        };
    }

    void put(Param p, float v) {
        v = p.clamp(v);
        switch (p) {
            case INTENSITY -> intensity = v;
            case SIZE -> size = v;
            case SPEED -> speed = v;
            case DURATION -> duration = v;
            case OPACITY -> opacity = v;
        }
    }

    void copyFrom(FeatureState o) {
        enabled = o.enabled; intensity = o.intensity; size = o.size; speed = o.speed;
        duration = o.duration; opacity = o.opacity; color = o.color; quality = o.quality;
    }
}
