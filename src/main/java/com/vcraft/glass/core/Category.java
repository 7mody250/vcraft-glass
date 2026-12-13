package com.vcraft.glass.core;

/** The three feature groups shown in the settings screen. */
public enum Category {
    COMBAT("Combat & Particle Effects"),
    ITEM_ENV("Item & Environment Effects"),
    ANIM_UI("Animations & UI");

    public final String title;

    Category(String title) { this.title = title; }
}
