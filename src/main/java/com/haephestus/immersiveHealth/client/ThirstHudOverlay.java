package com.haephestus.immersiveHealth.client;

import com.haephestus.immersiveHealth.config.IHConfig;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

/**
 * The thirst readout: a single bar for the drive, and nothing else.
 *
 * <p><b>Only the drive is on the HUD.</b> The reservoir — hydration — belongs on the nutrition
 * panel's {@code MOISTURE} row, which is a body-composition reading and stays a faithful port of
 * the original. Thirst is a <em>drive</em>, in the same family as hunger, so it belongs next to
 * the food bar rather than on a panel describing what the body contains. Putting both here
 * instead would give the player two bars to watch and no reason to prefer either.
 *
 * <p><b>Direction.</b> The drive runs 0 (satisfied) to 1 (parched), which is the opposite sense
 * to the reservoir. The bar is drawn in the <em>hunger</em> direction — full when satisfied,
 * emptying as the player gets thirstier — so the fill is {@code 1 - thirstFraction}. Colour is
 * keyed to the drive fraction directly (green when low, red when high), which is why the two
 * cannot both be inverted: the fill inverts, the colour does not.
 *
 * <p><b>No symptom caption.</b> The bar used to print the current symptom — "Dry throat",
 * "Dizzy", "Severely dehydrated" — underneath itself. That line is gone: the fill length already
 * carries the severity, and a caption that rewrites itself as the drive crosses four thresholds
 * reads as churn on a HUD element the player is not meant to be staring at. The sim still
 * computes the symptom and still applies its body effects; only the on-screen text is removed.
 *
 * <p><b>Everything is read from {@link ClientHydration}, never from the capability.</b> See that
 * class for why a client-side capability read would render a permanently satisfied player.
 *
 * <p>Toggleable via {@code showThirstHud}. It hides itself entirely rather than drawing an empty
 * frame, so a player who does not want it gets no HUD element and not a gap in one.
 */
@OnlyIn(Dist.CLIENT)
public final class ThirstHudOverlay implements IGuiOverlay {

    /** Bar geometry. Sized to sit directly above the vanilla food bar without colliding with it. */
    private static final int BAR_W = 81;
    private static final int BAR_H = 5;
    private static final int TRACK = 0x40000000;
    private static final int BORDER = 0x80000000;

    @Override
    public void render(ForgeGui gui, GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        if (!IHConfig.SHOW_THIRST_HUD.get()) return;

        // Hidden until the server has actually spoken. Drawing the "unknown" snapshot would show
        // a full bar for a body we have not heard about yet, which is the one case where a wrong
        // reading is worse than no reading.
        if (!ClientHydration.hasData()) return;

        ClientHydration state = ClientHydration.latest();

        int barX = g.guiWidth() / 2 + 10;
        int barY = g.guiHeight() - 50; // directly above the vanilla food bar

        drawBar(g, barX, barY, state.driveFraction());
    }

    /**
     * Draws the drive as a depleting bar, in the hunger direction: full when satisfied, empty
     * when parched.
     *
     * <p>The argument is the <em>drive</em> fraction (0 satisfied, 1 parched), and the fill is
     * its complement — {@code 1 - thirstFraction} — so a satisfied player sees a full bar and a
     * parched one sees nothing left. Right-aligned in fill, so the bar empties toward the food
     * bar and the remaining length always sits against the player's centre line, which is what
     * the eye tracks. Depleting from the left would make the moving edge the part that jumps
     * around.
     *
     * <p>Colour is keyed to the raw drive fraction, <em>not</em> the inverted fill: this bar is
     * the one place in the HUD where the fill and the severity run opposite, and passing the
     * complement into {@link #colourFor} would paint a parched player green.
     */
    private void drawBar(GuiGraphics g, int x, int y, double thirstFraction) {
        g.fill(x - 1, y - 1, x + BAR_W + 1, y + BAR_H + 1, BORDER);
        g.fill(x, y, x + BAR_W, y + BAR_H, TRACK);

        double fill = 1.0 - thirstFraction;
        int filled = Mth.clamp((int) Math.round(fill * BAR_W), 0, BAR_W);
        if (filled <= 0) return;
        g.fill(x + BAR_W - filled, y, x + BAR_W, y + BAR_H, colourFor(thirstFraction));
    }

    /**
     * Bar colour by how thirsty it is. Green when satisfied, warming to red as the drive rises,
     * so the bar reads as urgency without a number on it. Severity is not conveyed by colour
     * alone: the fill length already shrinks as the drive rises, which is the primary cue.
     */
    private static int colourFor(double thirstFraction) {
        if (thirstFraction < 0.35) return 0xFF3FA34D; // cool: not thirsty
        if (thirstFraction < 0.6) return 0xFFE0A030;  // warming
        if (thirstFraction < 0.9) return 0xFFD2691E;  // thirsty
        return 0xFFB00020;                            // parched
    }
}
