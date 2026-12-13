package com.vcraft.glass.ui;

/**
 * Minimal 2D drawing surface. The Minecraft screen adapts GuiGraphicsExtractor to this, and the
 * headless test adapts a BufferedImage, so all layout, painting and input logic is shared and testable.
 */
public interface Canvas {
    /** Fills [x1,x2) x [y1,y2) with an ARGB colour (alpha-blended). */
    void fill(int x1, int y1, int x2, int y2, int argb);

    void text(String s, int x, int y, int argb, boolean shadow);

    int textWidth(String s);

    int fontHeight();

    /** Restricts drawing to the rectangle until {@link #popClip()}. Clips nest (intersect). */
    void pushClip(int x1, int y1, int x2, int y2);

    void popClip();
}
