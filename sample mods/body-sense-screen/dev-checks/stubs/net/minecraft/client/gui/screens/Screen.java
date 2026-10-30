package net.minecraft.client.gui.screens;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public abstract class Screen {
    public int width = 640;
    public int height = 360;
    protected Font font = new Font();

    protected Screen(Component title) {
    }

    protected void init() {
    }

    public void tick() {
    }

    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    }

    public void renderBackground(GuiGraphics g) {
    }

    protected <T> T addRenderableWidget(T widget) {
        return widget;
    }

    public boolean mouseClicked(double mx, double my, int button) {
        return false;
    }

    public boolean isPauseScreen() {
        return true;
    }
}
