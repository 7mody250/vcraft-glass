package com.vcraft.glass.core;

import java.util.*;

import static com.vcraft.glass.core.Category.*;
import static com.vcraft.glass.core.Param.*;
import static com.vcraft.glass.core.Preset.*;

/** The 36 features. Ids are VCraft Lite's own effect ids so the bridge can drive them directly. */
public final class Features {
    private Features() {}

    private static final Set<Param> PARTICLE = EnumSet.of(INTENSITY, SIZE, SPEED, DURATION, OPACITY);
    private static final Set<Param> TRAIL = EnumSet.of(INTENSITY, SIZE, DURATION, OPACITY);
    private static final Set<Param> ANIM = EnumSet.of(SPEED, DURATION, INTENSITY);
    private static final Set<Param> SPEED_ONLY = EnumSet.of(SPEED);
    private static final Set<Param> NONE = EnumSet.noneOf(Param.class);

    public static final List<FeatureDef> ALL;
    private static final Map<String, FeatureDef> BY_ID;

    static {
        List<FeatureDef> l = new ArrayList<>();
        // ---- Category 1: Combat & Particle Effects
        l.add(new FeatureDef(1, "crit_spark", "Sparks", "Sparks and a flash where a melee hit or projectile lands; bigger on crits.", COMBAT, PARTICLE, true, false, LOW));
        l.add(new FeatureDef(2, "sword_hit_puffs", "3D Sword Hit Puffs", "Small 3D puffs that fly off where a melee hit lands.", COMBAT, PARTICLE, true, true, ULTRA));
        l.add(new FeatureDef(3, "parry_sweep", "Sweep Slash", "A slash trail and flash on a successful sweep attack.", COMBAT, TRAIL, true, false, MEDIUM));
        l.add(new FeatureDef(4, "lunge_trail", "Lunge Trail", "A motion trail behind you when using a spear with Lunge.", COMBAT, TRAIL, true, false, MEDIUM));
        l.add(new FeatureDef(5, "mace_slam", "Mace Slam", "A shockwave and debris when a mace smash lands.", COMBAT, PARTICLE, true, false, MEDIUM));
        l.add(new FeatureDef(6, "tnt_explosion_blast", "Explosions", "Fireball, smoke, shockwave and a short camera shake.", COMBAT, PARTICLE, false, false, LOW));
        l.add(new FeatureDef(7, "totem_burst", "Totem Burst", "A burst of particles when a Totem of Undying pops.", COMBAT, PARTICLE, true, false, LOW));
        l.add(new FeatureDef(8, "death_puff", "Death Puff", "A puff of smoke when a mob dies.", COMBAT, PARTICLE, true, false, LOW));
        l.add(new FeatureDef(9, "arrow_trail", "Projectile Trails", "Glowing trails behind arrows, pearls, fireballs and XP orbs.", COMBAT, TRAIL, true, false, MEDIUM));
        l.add(new FeatureDef(10, "projectile_streak", "Projectile Streak", "A motion streak along fast projectiles.", COMBAT, TRAIL, true, false, HIGH));
        l.add(new FeatureDef(11, "flat_arrows", "Flat Arrows", "Draws arrows as clean flat sprites that face the camera.", COMBAT, SPEED_ONLY, false, false, LOW));
        l.add(new FeatureDef(12, "flat_fireworks", "Flat Fireworks", "Draws firework rockets as flat sprites.", COMBAT, SPEED_ONLY, false, false, LOW));
        // ---- Category 2: Item & Environment Effects
        l.add(new FeatureDef(13, "golden_apple_aura", "Golden Apple Aura", "A golden aura ring around you after eating a golden apple.", ITEM_ENV, PARTICLE, true, false, MEDIUM));
        l.add(new FeatureDef(14, "potion_drink_ring", "Potion Drink Ring", "A glowing ring spinning around you while drinking a potion.", ITEM_ENV, PARTICLE, true, false, MEDIUM));
        l.add(new FeatureDef(15, "ender_pearl_blink", "Ender Pearl Teleport Effects", "A short flash where an Ender Pearl teleports you.", ITEM_ENV, PARTICLE, true, false, MEDIUM));
        l.add(new FeatureDef(16, "item_drop_glow", "Dropped Item Glow", "Light rising from items on the ground.", ITEM_ENV, PARTICLE, true, false, HIGH));
        l.add(new FeatureDef(17, "ender_chest_glow", "Ender Chest Glow", "A purple glow around an Ender Chest when it opens.", ITEM_ENV, PARTICLE, true, false, MEDIUM));
        l.add(new FeatureDef(18, "enchanting_table_glyph", "Enchanting Table Glyphs", "Enchanting glyphs floating around the table.", ITEM_ENV, PARTICLE, true, false, MEDIUM));
        l.add(new FeatureDef(19, "end_portal_activation_ray", "End Portal Rays", "Light rays when an End Portal is activated.", ITEM_ENV, PARTICLE, true, false, MEDIUM));
        l.add(new FeatureDef(20, "end_portal_frame_eye", "End Portal Frame Eye Effects", "Glowing particles when an Eye of Ender is placed in a frame.", ITEM_ENV, PARTICLE, true, false, MEDIUM));
        l.add(new FeatureDef(21, "fire_overlay", "Screen Fire", "A custom fire effect along the bottom of the screen while burning.", ITEM_ENV, EnumSet.of(INTENSITY, SPEED, OPACITY), true, false, LOW));
        l.add(new FeatureDef(22, "xp_gain", "XP Pickup Effects", "Green particles fly into the XP bar when you pick up orbs.", ITEM_ENV, PARTICLE, true, false, LOW));
        l.add(new FeatureDef(23, "hotbar_slot_gain", "Hotbar Pickup Effects", "Glowing particles fly into the hotbar slot on pickup.", ITEM_ENV, PARTICLE, true, false, LOW));
        l.add(new FeatureDef(24, "gui_enchanted_item_particles", "Enchanted Item Particles", "Sparkles around the slot when enchanting at a table or anvil.", ITEM_ENV, PARTICLE, true, false, MEDIUM));
        l.add(new FeatureDef(25, "enchanted_outline", "Enchanted Item Outline", "A glowing outline around enchanted items in the HUD and inventory.", ITEM_ENV, EnumSet.of(INTENSITY, SPEED, OPACITY), true, false, MEDIUM));
        l.add(new FeatureDef(26, "cursed_names", "Cursed Names", "Shaking, tinted names for items carrying curses.", ITEM_ENV, EnumSet.of(INTENSITY, SPEED), true, false, MEDIUM));
        // ---- Category 3: Animations & UI
        l.add(new FeatureDef(27, "living_hover_zoom", "Hover Zoom", "Items gently zoom when the cursor hovers them.", ANIM_UI, ANIM, false, false, LOW));
        l.add(new FeatureDef(28, "living_carried_motion", "Carried Item Motion", "The item on your cursor sways and tilts as you move it.", ANIM_UI, ANIM, false, false, LOW));
        l.add(new FeatureDef(29, "living_wiggle", "Matching Item Wiggle", "Matching items wiggle when you hold one over the inventory.", ANIM_UI, ANIM, false, false, MEDIUM));
        l.add(new FeatureDef(30, "living_result_shake", "Anvil and Smithing Shake", "The result slot shakes when anvil or smithing finishes.", ANIM_UI, ANIM, false, false, MEDIUM));
        l.add(new FeatureDef(31, "inventory_item_bounce", "Inventory Item Bounce", "Items bounce when placed into a slot.", ANIM_UI, ANIM, false, false, LOW));
        l.add(new FeatureDef(32, "smooth_scroll", "Smooth Scrolling", "Lists, chat and menus glide instead of snapping.", ANIM_UI, SPEED_ONLY, false, false, LOW));
        l.add(new FeatureDef(33, "hotbar_wrap", "Hotbar Wrap-Around", "Scrolling past the last hotbar slot wraps to the first.", ANIM_UI, NONE, false, false, LOW));
        l.add(new FeatureDef(34, "typing_fx", "Typing Animation", "Characters pop in smoothly as you type.", ANIM_UI, ANIM, false, false, LOW));
        l.add(new FeatureDef(35, "typing_signs", "Sign Typing Animation", "The same typing animation on sign editing.", ANIM_UI, ANIM, false, false, LOW));
        l.add(new FeatureDef(36, "caret_glide", "Caret Glide", "The text caret glides between positions.", ANIM_UI, SPEED_ONLY, false, false, LOW));

        ALL = List.copyOf(l);
        Map<String, FeatureDef> m = new HashMap<>();
        for (FeatureDef d : ALL) {
            if (m.put(d.id(), d) != null) throw new IllegalStateException("duplicate feature id " + d.id());
        }
        BY_ID = Map.copyOf(m);
        if (ALL.size() != 36) throw new IllegalStateException("expected 36 features, got " + ALL.size());
    }

    public static FeatureDef byId(String id) { return BY_ID.get(id); }

    public static List<FeatureDef> of(Category c) {
        List<FeatureDef> out = new ArrayList<>();
        for (FeatureDef d : ALL) if (d.category() == c) out.add(d);
        return out;
    }
}
