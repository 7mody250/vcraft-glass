package com.vcraft.glass.client;

import com.vcraft.glass.ui.Canvas;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Adapts Minecraft's GuiGraphicsExtractor to the engine-independent {@link Canvas}. */
final class McCanvas implements Canvas {
    private final GuiGraphicsExtractor g;
    private final Font font;

    McCanvas(GuiGraphicsExtractor g, Font font) {
        this.g = g;
        this.font = font;
    }

    @Override
    public void fill(int x1, int y1, int x2, int y2, int argb) {
        if ((argb >>> 24) == 0 || x2 <= x1 || y2 <= y1) return;
        g.fill(x1, y1, x2, y2, argb);
    }

    @Override
    public void text(String s, int x, int y, int argb, boolean shadow) {
        // vanilla treats a near-zero alpha as "opaque" for text, so skip fully faded text instead
        if (s.isEmpty() || (argb >>> 24) < 4) return;
        g.text(font, s, x, y, argb, shadow);
    }

    @Override
    public int textWidth(String s) { return font.width(s); }

    @Override
    public int fontHeight() { return 9; }

    @Override
    public void pushClip(int x1, int y1, int x2, int y2) { g.enableScissor(x1, y1, x2, y2); }

    @Override
    public void popClip() { g.disableScissor(); }
}
