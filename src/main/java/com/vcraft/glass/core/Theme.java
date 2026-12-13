package com.vcraft.glass.core;

public enum Theme {
    DARK, LIGHT;

    public Theme toggled() { return this == DARK ? LIGHT : DARK; }

    public static Theme byName(String n, Theme fallback) {
        if (n == null) return fallback;
        for (Theme t : values()) if (t.name().equalsIgnoreCase(n)) return t;
        return fallback;
    }
}
