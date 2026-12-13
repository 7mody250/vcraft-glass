package com.vcraft.glass.client;

import com.vcraft.glass.core.GlassConfig;
import com.vcraft.glass.ui.GlassUi;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Thin Minecraft shell around {@link GlassUi}: forwards events and draws through {@link McCanvas}. */
public final class GlassSettingsScreen extends Screen {
    private final Screen parent;
    private GlassUi ui;
    private long lastNanos;

    public GlassSettingsScreen(Screen parent) {
        super(Component.literal("VCraft Glass"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (ui == null) ui = new GlassUi(GlassConfig.get(), width, height, this::exit, GlassClient::statusLine);
        else ui.resize(width, height);
        lastNanos = System.nanoTime();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick); // vanilla (blurred) world/menu background
        long now = System.nanoTime();
        float dt = (now - lastNanos) / 1_000_000_000f;
        lastNanos = now;
        ui.beginFrame(dt);
        ui.render(new McCanvas(g, font), mouseX, mouseY, dt);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return ui.mouseClicked(event.x(), event.y(), event.button()) || super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return ui.mouseDragged(event.x(), event.y()) || super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        return ui.mouseReleased() || super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        return ui.mouseScrolled(scrollY) || super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        return ui.keyPressed(event.key(), event.isEscape()) || super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return ui.charTyped(event.codepoint()) || super.charTyped(event);
    }

    /** Escape / back: play the close animation, then {@link #exit()} runs. */
    @Override
    public void onClose() {
        if (ui != null) ui.requestClose(); else exit();
    }

    private void exit() {
        GlassConfig.get().flush();
        if (minecraft != null) minecraft.gui.setScreen(parent);
    }
}
