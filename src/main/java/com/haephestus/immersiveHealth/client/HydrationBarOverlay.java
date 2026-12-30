package com.haephestus.immersiveHealth.client;

import com.haephestus.immersiveHealth.config.IHConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

/**
 * Hydration bar drawn in the vanilla experience-bar slot.
 *
 * <p>Uses the same vanilla XP bar texture/geometry, tinted blue, and fills it by hydration
 * fraction (full = hydrated, empty = dehydrated). Vanilla XP rendering is cancelled separately
 * when {@link IHConfig#SHOW_EXPERIENCE_HUD} is enabled.
 */
@OnlyIn(Dist.CLIENT)
public final class HydrationBarOverlay implements IGuiOverlay {

    private static final ResourceLocation ICONS = new ResourceLocation("textures/gui/icons.png");
    private static final int BAR_W = 182;
    private static final int BAR_H = 5;

    @Override
    public void render(ForgeGui gui, GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        if (!IHConfig.SHOW_EXPERIENCE_HUD.get()) return;
        if (!ClientHydration.hasData()) return;
        ClientHydration state = ClientHydration.latest();

        int x = g.guiWidth() / 2 - 91;
        int y = g.guiHeight() - 32 + 3;

        double fill = Math.max(0.0, Math.min(1.0, state.hydrationFraction()));
        int filled = (int) Math.round(fill * BAR_W);

        // Same texture as vanilla XP bar, tinted blue.
        RenderSystem.setShaderColor(0.35f, 0.75f, 1.0f, 1.0f);
        g.blit(ICONS, x, y, 0, 64, BAR_W, BAR_H);
        if (filled > 0) {
            g.blit(ICONS, x, y, 0, 69, filled, BAR_H);
        }
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
    }
}
