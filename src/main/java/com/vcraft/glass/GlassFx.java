package com.vcraft.glass;

import com.vcraft.glass.core.*;

/**
 * Cheap, allocation-free read API for effect code and mixins.
 * <pre>
 *   if (!GlassFx.enabled(Fx.SPARKS)) return;      // one volatile read when disabled
 *   int n = GlassFx.scaled(Fx.SPARKS, 8);          // particle count * intensity * quality
 * </pre>
 * Disabled features cost a single map-free array read.
 */
public final class GlassFx {
    private GlassFx() {}

    private static final FeatureState[] BY_INDEX = new FeatureState[Features.ALL.size() + 1];
    private static final FeatureState DISABLED = new FeatureState();

    /** Binds the lookup table to a config. Call once after {@link GlassConfig#init}. */
    public static void bind(GlassConfig cfg) {
        for (FeatureDef d : Features.ALL) BY_INDEX[d.index()] = cfg.state(d);
    }

    private static FeatureState s(int index) {
        FeatureState st = index > 0 && index < BY_INDEX.length ? BY_INDEX[index] : null;
        return st != null ? st : DISABLED;
    }

    public static boolean enabled(int featureIndex) { return s(featureIndex).enabled(); }

    public static float get(int featureIndex, Param p) { return s(featureIndex).get(p); }

    /** @return 0xRRGGBB or -1 for "use the effect's own colour" */
    public static int color(int featureIndex) { return s(featureIndex).color(); }

    public static Preset quality(int featureIndex) { return s(featureIndex).quality(); }

    /** Scales a base particle count by intensity and quality (never negative, 0 when disabled). */
    public static int scaled(int featureIndex, int base) {
        FeatureState st = s(featureIndex);
        if (!st.enabled()) return 0;
        float q = st.quality().intensity;
        return Math.max(0, Math.round(base * st.get(Param.INTENSITY) * q));
    }

    /** Alpha 0..1 combining a base alpha with the feature's opacity. */
    public static float alpha(int featureIndex, float base) {
        return Math.max(0f, Math.min(1f, base * s(featureIndex).get(Param.OPACITY)));
    }

    /** Tints an ARGB colour with the user override (keeps alpha) when one is set. */
    public static int tint(int featureIndex, int argb) {
        int c = s(featureIndex).color();
        return c == FeatureState.NO_COLOR ? argb : (argb & 0xFF000000) | c;
    }
}
