package com.haephestus.immersiveHealth.client;

import com.haephestus.immersiveHealth.config.IHConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

/**
 * The blue hydration bar that can replace the vanilla experience bar.
 *
 * <p>Geometry matches the vanilla experience bar (width 182, height 5) at its usual location:
 * center of the screen (X = guiWidth/2 - 91), Y = guiHeight - 34 (right above the hotbar).
 * The fill is left-aligned and grows right as the hydration fraction rises. Colors are tinted
 * blue, and the overlay only shows when {@link IHConfig#SHOW_EXPERIENCE_HUD} is true.
 *
 * <p>Because it is registered above {@link VanillaGuiOverlay#EXPERIENCE}, it draws on top of
 * whatever the player has for XP.
 */
@OnlyIn(Dist.CLIENT)
public final class HydrationBarOverlay implements IGuiOverlay {

    /** Bar dimensions and position. */
    private static final int BAR_W = 182; // same as vanilla experience bar width
    private static final int BAR_H = 5;
    private static final int BAR_X = 0;   // will be computed; x = center - BAR_W/2
    private static final int BAR_Y = 0;   // will be computed; y = bottom - 34

    /** Track colour (dark slate) and filled colour (bright cyan). */
    private static final int TRACK_COLOUR = 0x30344A;
    private static final int FILLED_COLOUR = 0x0095FF; // bright blue
    private static final int BORDER_COLOUR = 0x707080;

    @Override
    public void render(ForgeGui gui, GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        if (!IHConfig.SHOW_EXPERIENCE_HUD.get()) return;
        ClientHydration state = ClientHydration.latest();
        if (!ClientHydration.hasData()) return;

        int x = g.guiWidth() / 2 - BAR_W / 2;
        int y = g.guiHeight() - 34;

        // border and track
        g.fill(x - 1, y - 1, x + BAR_W + 1, y + BAR_H + 1, BORDER_COLOUR);
        g.fill(x, y, x + BAR_W, y + BAR_H, TRACK_COLOUR);

        // filled portion: left-aligned bar (full when hydrated) — same fill semantics as the
        // thirsty bar above the food bar, just a differentervoir shown.
        double fill = state.hydrationFraction();
        int raw = (int) Math.round(fill * BAR_W);
        int filled = raw < 0 ? 0 : raw > BAR_W ? BAR_W : raw;
        if (filled > 0) {
            g.fill(x, y, x + filled, y + BAR_H, FILLED_COLOUR);
        }
    }
}
