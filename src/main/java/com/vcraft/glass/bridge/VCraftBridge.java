package com.vcraft.glass.bridge;

import com.vcraft.glass.core.*;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Drives VCraft Lite's own switches from {@link GlassConfig}, so the on/off state of every one of the
 * 36 features really changes the running mod, instantly and without a restart.
 *
 * <p>VCraft is reached by reflection (class/field names taken from the 2.0.6 jar) so this mod keeps
 * loading even if VCraft changes: a missing member is logged once and that part is skipped.
 *
 * <p>What it drives:
 * <ul>
 *   <li>{@code Config.setParticleEffectDisabled(id, disabled)} for every feature id</li>
 *   <li>{@code Config.enabledOptInParticleEffects} for opt-in features (e.g. 3D sword hit puffs)</li>
 *   <li>the public static flags in {@code LivingGuiSettings}, {@code ScrollSettings}, {@code TypingSettings}</li>
 *   <li>{@code FeatureSettingsSync.apply()} so VCraft re-reads its state, then {@code Config.save()}</li>
 * </ul>
 */
public final class VCraftBridge implements GlassConfig.Listener {
    static final String P = "com.vcraft.reborn.client.";
    static final String CONFIG = P + "performance.Config";
    static final String SYNC = P + "performance.FeatureSettingsSync";

    /** feature id -> {class, static boolean field} */
    private static final Map<String, String[]> STATIC_FLAGS = Map.ofEntries(
            Map.entry("living_hover_zoom", new String[]{P + "gui.living.LivingGuiSettings", "hoverZoom"}),
            Map.entry("living_carried_motion", new String[]{P + "gui.living.LivingGuiSettings", "carriedMotion"}),
            Map.entry("living_wiggle", new String[]{P + "gui.living.LivingGuiSettings", "matchWiggle"}),
            Map.entry("living_result_shake", new String[]{P + "gui.living.LivingGuiSettings", "resultShake"}),
            Map.entry("cursed_names", new String[]{P + "gui.living.LivingGuiSettings", "cursedNames"}),
            Map.entry("smooth_scroll", new String[]{P + "gui.scroll.ScrollSettings", "enabled"}),
            Map.entry("hotbar_wrap", new String[]{P + "gui.scroll.ScrollSettings", "hotbarWrap"}),
            Map.entry("typing_fx", new String[]{P + "gui.typing.TypingSettings", "enabled"}),
            Map.entry("typing_signs", new String[]{P + "gui.typing.TypingSettings", "signs"}),
            Map.entry("caret_glide", new String[]{P + "gui.typing.TypingSettings", "caretGlide"}));

    private final Set<String> warned = new HashSet<>();
    private final ClassLoader loader;
    private volatile boolean needsSync;

    public VCraftBridge() { this(VCraftBridge.class.getClassLoader()); }

    public VCraftBridge(ClassLoader loader) { this.loader = loader; }

    /** @return true when VCraft's config class can be found. */
    public boolean isAttached() { return find(CONFIG) != null; }

    /** Pushes every feature once (call after startup). */
    public void applyAll(GlassConfig cfg) {
        for (FeatureDef d : Features.ALL) push(d, cfg.state(d));
        needsSync = true;
        tick();
    }

    @Override
    public void onFeatureChanged(FeatureDef def, FeatureState state) {
        push(def, state);
        needsSync = true;
    }

    /** Coalesces VCraft re-sync + save to once per client tick no matter how many features changed. */
    public void tick() {
        if (!needsSync) return;
        needsSync = false;
        Object cfg = vcraftConfig();
        if (cfg == null) return;
        invokeStatic(SYNC, "apply", true);
        invoke(cfg, "save");
    }

    // ------------------------------------------------------------------

    private void push(FeatureDef d, FeatureState s) {
        boolean on = s.enabled();
        Object cfg = vcraftConfig();
        if (cfg != null) {
            invoke(cfg, "setParticleEffectDisabled", d.id(), !on);
            if (d.optIn()) updateOptIn(cfg, d.id(), on);
        }
        String[] flag = STATIC_FLAGS.get(d.id());
        if (flag != null) setStaticBoolean(flag[0], flag[1], on);
    }

    @SuppressWarnings("unchecked")
    private void updateOptIn(Object cfg, String id, boolean on) {
        try {
            Field f = cfg.getClass().getField("enabledOptInParticleEffects");
            Set<String> cur = (Set<String>) f.get(cfg);
            Set<String> next = new HashSet<>(cur == null ? Set.of() : cur);
            if (on) next.add(id); else next.remove(id);
            f.set(cfg, next);
        } catch (ReflectiveOperationException | RuntimeException e) {
            warnOnce("optin", "cannot update enabledOptInParticleEffects: " + e);
        }
    }

    private Object vcraftConfig() {
        Class<?> c = find(CONFIG);
        if (c == null) return null;
        try {
            return c.getMethod("get").invoke(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            warnOnce("cfg", "Config.get() failed: " + e);
            return null;
        }
    }

    private void setStaticBoolean(String cls, String field, boolean v) {
        Class<?> c = find(cls);
        if (c == null) return;
        try {
            c.getField(field).setBoolean(null, v);
        } catch (ReflectiveOperationException | RuntimeException e) {
            warnOnce(cls + "." + field, "cannot set " + cls + "." + field + ": " + e);
        }
    }

    private void invokeStatic(String cls, String name, boolean declared) {
        Class<?> c = find(cls);
        if (c == null) return;
        try {
            Method m = declared ? c.getDeclaredMethod(name) : c.getMethod(name);
            m.setAccessible(true);
            m.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            warnOnce(cls + "#" + name, "cannot call " + cls + "." + name + "(): " + e);
        }
    }

    private void invoke(Object target, String name, Object... args) {
        try {
            for (Method m : target.getClass().getMethods()) {
                if (m.getName().equals(name) && m.getParameterCount() == args.length) {
                    m.invoke(target, args);
                    return;
                }
            }
            warnOnce("m:" + name, "method not found: " + name);
        } catch (ReflectiveOperationException | RuntimeException e) {
            warnOnce("i:" + name, "call to " + name + " failed: " + e);
        }
    }

    private Class<?> find(String name) {
        try {
            return Class.forName(name, true, loader);
        } catch (ClassNotFoundException | LinkageError e) {
            warnOnce("c:" + name, "VCraft class not found: " + name);
            return null;
        }
    }

    private void warnOnce(String key, String msg) {
        if (warned.add(key)) System.err.println("[VCraft Glass] " + msg);
    }
}
