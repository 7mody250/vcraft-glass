package com.vcraft.reborn.client.performance;
import java.util.*;
/** Test double with the same public surface the bridge uses. */
public final class Config {
    static final Config I = new Config();
    public volatile Set<String> disabledParticleEffects = new HashSet<>();
    public volatile Set<String> enabledOptInParticleEffects = Set.of();
    public int saves;
    public static Config get() { return I; }
    public void setParticleEffectDisabled(String id, boolean d) {
        Set<String> n = new HashSet<>(disabledParticleEffects);
        if (d) n.add(id); else n.remove(id);
        disabledParticleEffects = n;
    }
    public synchronized void save() { saves++; }
}
