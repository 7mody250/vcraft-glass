package com.vcraft.glass.core;

import com.google.gson.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Central settings store for all 36 features plus UI options.
 * <ul>
 *   <li>Every feature has independent state ({@link FeatureState}).</li>
 *   <li>Changes notify listeners immediately (so effects update without a restart) and are
 *       autosaved shortly afterwards via {@link #tick()} / {@link #flush()}.</li>
 *   <li>Loading is tolerant: unknown keys are ignored, bad values are clamped, a corrupt file is
 *       moved aside and replaced by defaults.</li>
 * </ul>
 */
public final class GlassConfig {
    public static final int VERSION = 1;
    private static final long AUTOSAVE_DELAY_NANOS = 400_000_000L;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public interface Listener {
        /** Called after a single feature changed (any field). */
        void onFeatureChanged(FeatureDef def, FeatureState state);
        /** Called after bulk or UI-level changes (preset, reset all, theme...). */
        default void onBulkChanged() {}
    }

    private static volatile GlassConfig instance;

    public static GlassConfig get() {
        GlassConfig c = instance;
        if (c == null) throw new IllegalStateException("GlassConfig not initialised");
        return c;
    }

    public static boolean isInitialised() { return instance != null; }

    public static synchronized GlassConfig init(Path file) {
        GlassConfig c = new GlassConfig(file);
        c.load();
        instance = c;
        return c;
    }

    private final Path file;
    private final Map<String, FeatureState> states;
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();

    private volatile Preset preset = Preset.HIGH;
    private volatile boolean customised = false;
    private volatile Theme theme = Theme.DARK;
    private volatile float glassOpacity = 0.55f;
    private volatile boolean uiAnimations = true;
    private volatile boolean dirty;
    private volatile long dirtySince;

    public GlassConfig(Path file) {
        this.file = file;
        Map<String, FeatureState> m = new HashMap<>();
        for (FeatureDef d : Features.ALL) m.put(d.id(), defaultState(d));
        this.states = Map.copyOf(m);
    }

    // ------------------------------------------------------------------ access

    public FeatureState state(FeatureDef d) { return states.get(d.id()); }

    public FeatureState state(String id) { return states.get(id); }

    public Preset preset() { return preset; }
    /** True once the user changed anything after applying a preset. */
    public boolean customised() { return customised; }
    public Theme theme() { return theme; }
    public float glassOpacity() { return glassOpacity; }
    public boolean uiAnimations() { return uiAnimations; }

    public void addListener(Listener l) { listeners.add(l); }
    public void removeListener(Listener l) { listeners.remove(l); }

    // ------------------------------------------------------------------ feature edits

    public void setEnabled(FeatureDef d, boolean on) {
        FeatureState s = states.get(d.id());
        if (s.enabled == on) return;
        s.enabled = on;
        featureChanged(d, s);
    }

    public void set(FeatureDef d, Param p, float v) {
        if (!d.has(p)) return;
        FeatureState s = states.get(d.id());
        float nv = p.clamp(v);
        if (s.get(p) == nv) return;
        s.put(p, nv);
        featureChanged(d, s);
    }

    public void setColor(FeatureDef d, int rgbOrNone) {
        if (!d.colorable()) return;
        FeatureState s = states.get(d.id());
        int nv = rgbOrNone == FeatureState.NO_COLOR ? rgbOrNone : (rgbOrNone & 0xFFFFFF);
        if (s.color == nv) return;
        s.color = nv;
        featureChanged(d, s);
    }

    public void setQuality(FeatureDef d, Preset q) {
        FeatureState s = states.get(d.id());
        if (s.quality == q) return;
        s.quality = q;
        featureChanged(d, s);
    }

    // ------------------------------------------------------------------ resets & presets

    /** True if this feature differs from its default. */
    public boolean isModified(FeatureDef d) {
        FeatureState a = states.get(d.id()), b = defaultState(d);
        return a.enabled != b.enabled || a.intensity != b.intensity || a.size != b.size
                || a.speed != b.speed || a.duration != b.duration || a.opacity != b.opacity
                || a.color != b.color || a.quality != b.quality;
    }

    public boolean isModified(FeatureDef d, Param p) {
        return d.has(p) && states.get(d.id()).get(p) != defaultState(d).get(p);
    }

    public void resetParam(FeatureDef d, Param p) { set(d, p, defaultState(d).get(p)); }

    public void resetFeature(FeatureDef d) {
        FeatureState s = states.get(d.id());
        FeatureState def = defaultState(d);
        if (!isModified(d)) return;
        s.copyFrom(def);
        featureChanged(d, s);
    }

    public void resetAll() {
        for (FeatureDef d : Features.ALL) states.get(d.id()).copyFrom(defaultState(d));
        preset = Preset.HIGH;
        customised = false;
        theme = Theme.DARK;
        glassOpacity = 0.55f;
        uiAnimations = true;
        bulkChanged();
    }

    /** Applies a preset: on/off per feature, intensity, size and quality. Speed/duration/opacity/colour are kept. */
    public void applyPreset(Preset p) {
        for (FeatureDef d : Features.ALL) {
            FeatureState s = states.get(d.id());
            s.enabled = p.ordinal() >= d.minPreset().ordinal();
            if (d.has(Param.INTENSITY)) s.intensity = Param.INTENSITY.clamp(p.intensity);
            if (d.has(Param.SIZE)) s.size = Param.SIZE.clamp(p.size);
            s.quality = p;
        }
        preset = p;
        customised = false;
        bulkChanged();
    }

    // ------------------------------------------------------------------ UI-level settings

    public void setTheme(Theme t) {
        if (theme == t) return;
        theme = t;
        bulkChanged();
    }

    public void setGlassOpacity(float v) {
        v = Math.max(0.15f, Math.min(0.95f, v));
        if (glassOpacity == v) return;
        glassOpacity = v;
        bulkChanged();
    }

    public void setUiAnimations(boolean on) {
        if (uiAnimations == on) return;
        uiAnimations = on;
        bulkChanged();
    }

    // ------------------------------------------------------------------ persistence

    /** Call once per client tick; writes the file shortly after the last change. */
    public void tick() {
        if (dirty && System.nanoTime() - dirtySince >= AUTOSAVE_DELAY_NANOS) flush();
    }

    /** Writes immediately if there are unsaved changes. Safe to call from any thread. */
    public synchronized void flush() {
        if (!dirty) return;
        dirty = false;
        try {
            Path dir = file.toAbsolutePath().getParent();
            if (dir != null) Files.createDirectories(dir);
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(toJson()), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            dirty = true; // retry later
            dirtySince = System.nanoTime();
            System.err.println("[VCraft Glass] could not save settings: " + e);
        }
    }

    public synchronized void load() {
        if (!Files.isRegularFile(file)) {
            applyDefaults();
            return;
        }
        try {
            JsonElement root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            if (!root.isJsonObject()) throw new JsonParseException("root is not an object");
            fromJson(root.getAsJsonObject());
        } catch (IOException | RuntimeException e) {
            System.err.println("[VCraft Glass] settings unreadable, using defaults: " + e);
            try {
                Files.move(file, file.resolveSibling(file.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignored) { }
            applyDefaults();
        }
    }

    private void applyDefaults() {
        for (FeatureDef d : Features.ALL) states.get(d.id()).copyFrom(defaultState(d));
        preset = Preset.HIGH;
        customised = false;
        theme = Theme.DARK;
        glassOpacity = 0.55f;
        uiAnimations = true;
    }

    JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("version", VERSION);
        o.addProperty("preset", preset.name());
        o.addProperty("customised", customised);
        o.addProperty("theme", theme.name());
        o.addProperty("glassOpacity", glassOpacity);
        o.addProperty("uiAnimations", uiAnimations);
        JsonObject f = new JsonObject();
        for (FeatureDef d : Features.ALL) {
            FeatureState s = states.get(d.id());
            JsonObject j = new JsonObject();
            j.addProperty("enabled", s.enabled);
            for (Param p : d.params()) j.addProperty(p.name().toLowerCase(Locale.ROOT), s.get(p));
            if (d.colorable()) j.addProperty("color", s.color);
            j.addProperty("quality", s.quality.name());
            f.add(d.id(), j);
        }
        o.add("features", f);
        return o;
    }

    private void fromJson(JsonObject o) {
        applyDefaults();
        preset = Preset.byName(str(o, "preset"), Preset.HIGH);
        customised = bool(o, "customised", false);
        theme = Theme.byName(str(o, "theme"), Theme.DARK);
        glassOpacity = Math.max(0.15f, Math.min(0.95f, num(o, "glassOpacity", 0.55f)));
        uiAnimations = bool(o, "uiAnimations", true);
        JsonElement fe = o.get("features");
        if (fe == null || !fe.isJsonObject()) return;
        JsonObject f = fe.getAsJsonObject();
        for (FeatureDef d : Features.ALL) {
            JsonElement je = f.get(d.id());
            if (je == null || !je.isJsonObject()) continue;
            JsonObject j = je.getAsJsonObject();
            FeatureState s = states.get(d.id());
            s.enabled = bool(j, "enabled", s.enabled);
            for (Param p : d.params()) s.put(p, num(j, p.name().toLowerCase(Locale.ROOT), s.get(p)));
            if (d.colorable()) {
                int c = (int) num(j, "color", FeatureState.NO_COLOR);
                s.color = c == FeatureState.NO_COLOR ? c : (c & 0xFFFFFF);
            }
            s.quality = Preset.byName(str(j, "quality"), s.quality);
        }
    }

    private static String str(JsonObject o, String k) {
        JsonElement e = o.get(k);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
    }

    private static boolean bool(JsonObject o, String k, boolean def) {
        JsonElement e = o.get(k);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean() ? e.getAsBoolean() : def;
    }

    private static float num(JsonObject o, String k, float def) {
        JsonElement e = o.get(k);
        try {
            return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsFloat() : def;
        } catch (RuntimeException ex) {
            return def;
        }
    }

    // ------------------------------------------------------------------ internals

    static FeatureState defaultState(FeatureDef d) {
        FeatureState s = new FeatureState();
        s.enabled = !d.optIn();
        for (Param p : Param.values()) s.put(p, p.def);
        s.color = FeatureState.NO_COLOR;
        s.quality = Preset.HIGH;
        return s;
    }

    private void featureChanged(FeatureDef d, FeatureState s) {
        customised = true;
        markDirty();
        for (Listener l : listeners) {
            try {
                l.onFeatureChanged(d, s);
            } catch (RuntimeException e) {
                System.err.println("[VCraft Glass] listener failed for " + d.id() + ": " + e);
            }
        }
    }

    private void bulkChanged() {
        markDirty();
        for (Listener l : listeners) {
            try {
                for (FeatureDef d : Features.ALL) l.onFeatureChanged(d, states.get(d.id()));
                l.onBulkChanged();
            } catch (RuntimeException e) {
                System.err.println("[VCraft Glass] listener failed: " + e);
            }
        }
    }

    private void markDirty() {
        dirtySince = System.nanoTime();
        dirty = true;
    }
                           }
