package com.vcraft.glass.core;

import java.util.EnumSet;
import java.util.Set;

/**
 * Static description of one of the 36 features.
 *
 * @param index      1-based number from the feature list (stable, used for ordering)
 * @param id         the VCraft Lite effect id (see ParticleEffect in the VCraft jar); also the config key
 * @param name       display name
 * @param description one-line explanation shown in the UI
 * @param category   group
 * @param params     which numeric knobs apply
 * @param colorable  whether a colour override applies
 * @param optIn      VCraft ships this one switched off; it must be explicitly enabled
 * @param minPreset  lowest preset at which the feature is switched on
 */
public record FeatureDef(int index, String id, String name, String description, Category category,
                         Set<Param> params, boolean colorable, boolean optIn, Preset minPreset) {

    public FeatureDef {
        params = Set.copyOf(params.isEmpty() ? EnumSet.noneOf(Param.class) : EnumSet.copyOf(params));
    }

    public boolean has(Param p) { return params.contains(p); }
}
