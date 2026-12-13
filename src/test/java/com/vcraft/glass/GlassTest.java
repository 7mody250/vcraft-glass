package com.vcraft.glass;

import com.vcraft.glass.bridge.VCraftBridge;
import com.vcraft.glass.core.*;
import com.vcraft.reborn.client.gui.living.LivingGuiSettings;
import com.vcraft.reborn.client.gui.scroll.ScrollSettings;
import com.vcraft.reborn.client.gui.typing.TypingSettings;
import com.vcraft.reborn.client.performance.Config;
import com.vcraft.reborn.client.performance.FeatureSettingsSync;

import java.nio.file.*;
import java.util.*;

/** Dependency-free test runner (also runnable under JUnit by wrapping). Exits non-zero on failure. */
public final class GlassTest {
    static int failures, checks;

    static void check(boolean ok, String what) {
        checks++;
        if (!ok) { failures++; System.err.println("FAIL: " + what); }
    }

    public static void main(String[] a) throws Exception {
        registry();
        persistence();
        presets();
        resets();
        corruptFile();
        listenersAndAutosave();
        fx();
        bridge();
        easing();
        System.out.println(checks + " checks, " + failures + " failures");
        System.exit(failures == 0 ? 0 : 1);
    }

    static Path tmp() throws Exception { return Files.createTempDirectory("glass").resolve("vcraft-glass.json"); }

    static void registry() {
        check(Features.ALL.size() == 36, "36 features");
        for (int i = 0; i < 36; i++) check(Features.ALL.get(i).index() == i + 1, "index order " + (i + 1));
        check(Features.of(Category.COMBAT).size() == 12, "12 combat");
        check(Features.of(Category.ITEM_ENV).size() == 14, "14 item/env");
        check(Features.of(Category.ANIM_UI).size() == 10, "10 anim/ui");
        Set<String> ids = new HashSet<>();
        for (FeatureDef d : Features.ALL) check(ids.add(d.id()), "unique id " + d.id());
        check(Features.byId("caret_glide").index() == 36, "lookup by id");
    }

    static void persistence() throws Exception {
        Path f = tmp();
        GlassConfig c = new GlassConfig(f);
        c.load();
        FeatureDef sparks = Features.byId("crit_spark");
        c.setEnabled(sparks, false);
        c.set(sparks, Param.INTENSITY, 1.7f);
        c.set(sparks, Param.SIZE, 99f); // clamps
        c.setColor(sparks, 0x112233);
        c.setQuality(sparks, Preset.ULTRA);
        c.setTheme(Theme.LIGHT);
        c.setGlassOpacity(0.7f);
        c.flush();
        check(Files.exists(f), "file written");
        GlassConfig d = new GlassConfig(f);
        d.load();
        FeatureState s = d.state(sparks);
        check(!s.enabled(), "enabled persisted");
        check(s.get(Param.INTENSITY) == 1.7f, "intensity persisted");
        check(s.get(Param.SIZE) == Param.SIZE.max, "size clamped");
        check(s.color() == 0x112233, "color persisted");
        check(s.quality() == Preset.ULTRA, "quality persisted");
        check(d.theme() == Theme.LIGHT && Math.abs(d.glassOpacity() - 0.7f) < 1e-6, "ui settings persisted");
        // params not applicable to a feature are ignored
        FeatureDef wrap = Features.byId("hotbar_wrap");
        c.set(wrap, Param.INTENSITY, 2f);
        check(c.state(wrap).get(Param.INTENSITY) == 1f, "inapplicable param ignored");
        c.setColor(wrap, 0xFF0000);
        check(c.state(wrap).color() == FeatureState.NO_COLOR, "inapplicable colour ignored");
    }

    static void presets() throws Exception {
        GlassConfig c = new GlassConfig(tmp());
        c.load();
        FeatureDef puffs = Features.byId("sword_hit_puffs"), sparks = Features.byId("crit_spark"), streak = Features.byId("projectile_streak");
        check(!c.state(puffs).enabled(), "opt-in off by default");
        c.applyPreset(Preset.LOW);
        check(c.state(sparks).enabled() && !c.state(streak).enabled(), "LOW enables light only");
        check(c.state(sparks).get(Param.INTENSITY) == 0.5f, "LOW intensity");
        c.applyPreset(Preset.ULTRA);
        check(c.state(puffs).enabled() && c.state(streak).enabled(), "ULTRA enables everything");
        check(c.state(sparks).get(Param.INTENSITY) == 1.4f, "ULTRA intensity");
        int on = 0;
        for (FeatureDef d : Features.ALL) if (c.state(d).enabled()) on++;
        check(on == 36, "ULTRA all 36 on");
        c.set(sparks, Param.SPEED, 2f);
        c.applyPreset(Preset.MEDIUM);
        check(c.state(sparks).get(Param.SPEED) == 2f, "preset keeps speed");
        check(c.preset() == Preset.MEDIUM && !c.customised(), "preset recorded");
        c.setEnabled(sparks, false);
        check(c.customised(), "marked customised after edit");
    }

    static void resets() throws Exception {
        GlassConfig c = new GlassConfig(tmp());
        c.load();
        FeatureDef f = Features.byId("totem_burst"), g = Features.byId("xp_gain");
        c.set(f, Param.DURATION, 2f); c.set(f, Param.OPACITY, .3f); c.setEnabled(g, false);
        check(c.isModified(f) && c.isModified(f, Param.DURATION), "modified detected");
        c.resetParam(f, Param.DURATION);
        check(c.state(f).get(Param.DURATION) == 1f && c.state(f).get(Param.OPACITY) == .3f, "reset single param");
        c.resetFeature(f);
        check(!c.isModified(f), "reset feature");
        check(!c.state(g).enabled(), "other feature untouched by single reset");
        c.setTheme(Theme.LIGHT);
        c.resetAll();
        check(c.state(g).enabled() && c.theme() == Theme.DARK && c.preset() == Preset.HIGH, "reset all");
        for (FeatureDef d : Features.ALL) check(!c.isModified(d), "clean after reset all " + d.id());
    }

    static void corruptFile() throws Exception {
        Path f = tmp();
        Files.writeString(f, "{ not json");
        GlassConfig c = new GlassConfig(f);
        c.load();
        check(c.state("crit_spark").enabled(), "defaults after corrupt");
        check(Files.exists(f.resolveSibling(f.getFileName() + ".broken")), "corrupt file kept as .broken");
        Files.writeString(f, "{\"features\":{\"crit_spark\":{\"enabled\":\"yes\",\"intensity\":\"x\",\"size\":-5,\"quality\":\"BOGUS\"},\"unknown\":{}},\"theme\":42}");
        GlassConfig d = new GlassConfig(f);
        d.load();
        FeatureState s = d.state("crit_spark");
        check(s.enabled() && s.get(Param.INTENSITY) == 1f && s.get(Param.SIZE) == Param.SIZE.min && s.quality() == Preset.HIGH,
                "bad values fall back / clamp");
        check(d.theme() == Theme.DARK, "bad theme falls back");
    }

    static void listenersAndAutosave() throws Exception {
        Path f = tmp();
        GlassConfig c = new GlassConfig(f);
        c.load();
        List<String> seen = new ArrayList<>();
        c.addListener((def, st) -> seen.add(def.id()));
        c.addListener((def, st) -> { throw new IllegalStateException("boom"); });
        c.setEnabled(Features.byId("death_puff"), false);
        check(seen.equals(List.of("death_puff")), "listener fired, throwing listener isolated");
        c.setEnabled(Features.byId("death_puff"), false);
        check(seen.size() == 1, "no-op change does not notify");
        check(!Files.exists(f), "not written immediately");
        Thread.sleep(450);
        c.tick();
        check(Files.exists(f), "autosaved after delay");
        seen.clear();
        c.applyPreset(Preset.LOW);
        check(seen.size() == 36, "preset notifies every feature");
    }

    static void fx() throws Exception {
        GlassConfig c = new GlassConfig(tmp());
        c.load();
        GlassFx.bind(c);
        FeatureDef d = Features.byId("tnt_explosion_blast");
        check(GlassFx.enabled(d.index()), "fx enabled");
        c.set(d, Param.INTENSITY, 0.5f);
        c.setQuality(d, Preset.HIGH);
        check(GlassFx.scaled(d.index(), 20) == 10, "scaled count");
        c.setEnabled(d, false);
        check(GlassFx.scaled(d.index(), 20) == 0 && !GlassFx.enabled(d.index()), "disabled costs zero");
        c.set(d, Param.OPACITY, 0.5f);
        check(GlassFx.alpha(d.index(), 1f) == 0.5f, "alpha");
        FeatureDef col = Features.byId("crit_spark");
        check(GlassFx.tint(col.index(), 0x80FFFFFF) == 0x80FFFFFF, "no tint by default");
        c.setColor(col, 0x00FF00);
        check(GlassFx.tint(col.index(), 0x80FFFFFF) == 0x8000FF00, "tint keeps alpha");
        c.setColor(d, 0x00FF00);
        check(c.state(d).color() == FeatureState.NO_COLOR, "non-colourable ignores colour");
        check(!GlassFx.enabled(0) && !GlassFx.enabled(99) && !GlassFx.enabled(-1), "out-of-range index safe");
    }

    static void bridge() throws Exception {
        GlassConfig c = new GlassConfig(tmp());
        c.load();
        VCraftBridge b = new VCraftBridge();
        check(b.isAttached(), "bridge finds VCraft");
        c.addListener(b);
        b.applyAll(c);
        Config v = Config.get();
        check(v.disabledParticleEffects.contains("sword_hit_puffs"), "opt-in effect disabled by default");
        check(!v.disabledParticleEffects.contains("crit_spark"), "enabled effect not disabled");
        check(FeatureSettingsSync.applies >= 1 && v.saves >= 1, "synced and saved");

        c.setEnabled(Features.byId("crit_spark"), false);
        check(Config.get().disabledParticleEffects.contains("crit_spark"), "toggle off reaches VCraft");
        c.setEnabled(Features.byId("sword_hit_puffs"), true);
        check(v.enabledOptInParticleEffects.contains("sword_hit_puffs") && !v.disabledParticleEffects.contains("sword_hit_puffs"), "opt-in enabled");
        c.setEnabled(Features.byId("sword_hit_puffs"), false);
        check(!v.enabledOptInParticleEffects.contains("sword_hit_puffs"), "opt-in removed");

        c.setEnabled(Features.byId("living_hover_zoom"), false);
        c.setEnabled(Features.byId("smooth_scroll"), false);
        c.setEnabled(Features.byId("hotbar_wrap"), false);
        c.setEnabled(Features.byId("typing_fx"), false);
        c.setEnabled(Features.byId("typing_signs"), false);
        c.setEnabled(Features.byId("caret_glide"), false);
        c.setEnabled(Features.byId("cursed_names"), false);
        check(!LivingGuiSettings.hoverZoom && !LivingGuiSettings.cursedNames, "living flags");
        check(!ScrollSettings.enabled && !ScrollSettings.hotbarWrap, "scroll flags");
        check(!TypingSettings.enabled && !TypingSettings.signs && !TypingSettings.caretGlide, "typing flags");
        check(LivingGuiSettings.carriedMotion, "untouched flag unchanged (independence)");

        int before = Config.get().saves;
        for (int i = 0; i < 20; i++) c.setEnabled(Features.byId("death_puff"), i % 2 == 1);
        b.tick();
        check(Config.get().saves == before + 1, "burst of changes coalesced into one save");
        c.applyPreset(Preset.ULTRA);
        b.tick();
        check(LivingGuiSettings.hoverZoom && ScrollSettings.enabled && TypingSettings.caretGlide, "preset reaches flags");
        check(v.disabledParticleEffects.isEmpty(), "ULTRA leaves nothing disabled");

        // a bridge pointed at a loader without VCraft must not throw
        VCraftBridge none = new VCraftBridge(new ClassLoader(null) {});
        check(!none.isAttached(), "detached bridge reports not attached");
        none.onFeatureChanged(Features.ALL.get(0), c.state(Features.ALL.get(0)));
        none.tick();
        check(true, "detached bridge is safe");
    }

    static void easing() {
        check(Easing.outCubic(0) == 0 && Easing.outCubic(1) == 1, "outCubic ends");
        check(Easing.inOutCubic(0.5f) == 0.5f, "inOut midpoint");
        check(Math.abs(Easing.outBack(1) - 1) < 1e-6, "outBack end");
        check(Easing.damp(0, 10, 12, 10f) > 9.99f, "damp converges");
        check(Easing.lerpColor(0xFF000000, 0xFFFFFFFF, 0.5f) == 0xFF7F7F7F, "lerpColor");
        check(Easing.withAlpha(0xABCDEF, 1f) == 0xFFABCDEF, "withAlpha");
    }
              }
