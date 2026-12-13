package com.vcraft.glass.core;

/** The independent knobs a feature can expose. Each feature declares which ones apply to it. */
public enum Param {
    INTENSITY("Intensity", "How many particles / how strong the effect is", 0.0f, 2.0f, 1.0f),
    SIZE("Size", "Scale of the effect", 0.25f, 3.0f, 1.0f),
    SPEED("Animation speed", "How fast the animation plays", 0.25f, 3.0f, 1.0f),
    DURATION("Duration", "How long the effect lasts", 0.25f, 3.0f, 1.0f),
    OPACITY("Opacity", "Transparency of the effect", 0.05f, 1.0f, 1.0f);

    public final String title;
    public final String description;
    public final float min, max, def;

    Param(String title, String description, float min, float max, float def) {
        this.title = title;
        this.description = description;
        this.min = min;
        this.max = max;
        this.def = def;
    }

    public float clamp(float v) {
        if (Float.isNaN(v)) return def;
        return Math.max(min, Math.min(max, v));
    }
}
