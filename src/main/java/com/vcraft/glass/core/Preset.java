package com.vcraft.glass.core;

/** Quality presets. Ordinal order matters (LOW &lt; MEDIUM &lt; HIGH &lt; ULTRA). */
public enum Preset {
    LOW("Low", 0.50f, 0.60f),
    MEDIUM("Medium", 0.80f, 0.85f),
    HIGH("High", 1.00f, 1.00f),
    ULTRA("Ultra", 1.40f, 1.15f);

    public final String title;
    /** Particle intensity multiplier this preset applies. */
    public final float intensity;
    /** Particle size multiplier this preset applies. */
    public final float size;

    Preset(String title, float intensity, float size) {
        this.title = title;
        this.intensity = intensity;
        this.size = size;
    }

    public static Preset byName(String name, Preset fallback) {
        if (name == null) return fallback;
        for (Preset p : values()) if (p.name().equalsIgnoreCase(name)) return p;
        return fallback;
    }
}
