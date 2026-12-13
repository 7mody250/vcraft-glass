package com.vcraft.glass.ui;

import com.vcraft.glass.core.Theme;

/** Colour set for one theme. All values are ARGB; glass fills take their alpha from the user's opacity setting. */
public final class Palette {
    public final int panelTop, panelBottom;     // RGB only
    public final int edgeTop, edgeBottom;       // ARGB
    public final int gloss;                     // ARGB highlight band
    public final int text, sub;                 // ARGB
    public final int accent, accent2;           // RGB
    public final int card, cardHover, track;    // ARGB
    public final int backdropTop, backdropBottom; // ARGB
    public final int danger;                    // RGB
    public final boolean dark;

    private Palette(boolean dark, int panelTop, int panelBottom, int edgeTop, int edgeBottom, int gloss, int text, int sub,
                    int accent, int accent2, int card, int cardHover, int track, int backdropTop, int backdropBottom, int danger) {
        this.dark = dark;
        this.panelTop = panelTop; this.panelBottom = panelBottom;
        this.edgeTop = edgeTop; this.edgeBottom = edgeBottom; this.gloss = gloss;
        this.text = text; this.sub = sub; this.accent = accent; this.accent2 = accent2;
        this.card = card; this.cardHover = cardHover; this.track = track;
        this.backdropTop = backdropTop; this.backdropBottom = backdropBottom; this.danger = danger;
    }

    private static final Palette DARK = new Palette(true,
            0x2B3752, 0x121827, 0x70FFFFFF, 0x1EFFFFFF, 0x1CFFFFFF,
            0xFFF3F6FC, 0xFF9FAAC0, 0x4FB3FF, 0x8A7BFF,
            0x14FFFFFF, 0x24FFFFFF, 0x26FFFFFF, 0x66050914, 0x99050914, 0xFF6B6B);

    private static final Palette LIGHT = new Palette(false,
            0xFAFCFF, 0xD7E3F6, 0xCCFFFFFF, 0x66FFFFFF, 0x66FFFFFF,
            0xFF1B2536, 0xFF55627A, 0x1F7BFF, 0x7B5CFF,
            0x70FFFFFF, 0xA0FFFFFF, 0x30000000, 0x33FFFFFF, 0x55203050, 0xE0405A);

    public static Palette of(Theme t) { return t == Theme.DARK ? DARK : LIGHT; }
}
