package com.haephestus.immersiveHealth.client;

import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.content.ImmersiveHealthIds;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.GameType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

/**
 * The felt-symptom readout: the same three icons the disease board draws, at the bottom-left of
 * the player's screen, for the player's own live state.
 *
 * <p><b>What it shows.</b> Fever, pain and fatigue — {@code heat.png}, {@code hurt.png},
 * {@code tired.png} — all three always visible, each drawn as a near-greyscale icon at no
 * symptoms and returning to full colour at a full onslaught, the colour's alpha marking severity
 * all the way up. This is the body's <em>now</em>: the disease board answers "would this disease
 * feel X" from a profile, this answers "is this body feeling X right now" from the server's
 * snapshot ({@link ClientSymptomState}), which is derived from the same model and scaled by the
 * same symptom-strength configs the effects themselves use. A body feeling nothing shows three
 * near-greyscale icons; a body at full fever, pain and fatigue shows three fully coloured ones;
 * a body halfway to septic shows each icon half-desaturated.
 *
 * <p><b>Why shade, not on/off or a fill band.</b> Upstream, the icons were binary: {@code
 * HeatdisplayProcedure} & friends drew the coloured texture only when the player's disease NBT
 * index was in their set, and no grey state existed — the grey-to-colour readout was a separate
 * severity bar ({@code level.png} grey track + {@code level2.png} coloured pips, on the board and
 * the scan screen). The HUD has live severities no upstream screen had, so it folds the two
 * readouts into one: the whole icon is the gauge, grey when the symptom is absent and gaining its
 * colour as the symptom accumulates. This is the mod's own visual language — one icon set, one
 * severity readout.
 *
 * <p><b>Why a desaturated base, not a dark tint.</b> A blit can only tint, and a tint is a
 * multiply — it darkens but cannot remove hue, so a dimmed red fever icon still reads red. To make
 * "no symptom" actually grey, each icon is blitted twice: its derived greyscale copy
 * ({@code heat_grey.png} &c. — colour channels replaced by their luma, alpha untouched) as the
 * dimmed base, then the true-colour icon over it at {@code alpha = severity}, so colour returns as
 * the symptom accumulates. The board's icons are unchanged — it is a per-disease reference, not an
 * accumulator.
 *
 * <p><b>Everything is read from {@link ClientSymptomState}, never from the capability.</b> Same
 * reason as the thirst HUD: a client-side capability read would render a permanently healthy
 * player (see {@link ClientSymptomState}'s javadoc).
 *
 * <p><b>Gamemodes.</b> The icon row is switchable independently for Survival/Adventure
 * ({@code showSymptomHudSurvival}) and Creative ({@code showSymptomHudCreative}), so a builder who
 * wants an undisturbed screen can hide it without disabling the display for survival play. A
 * spectator never sees it — a spectator has no body state to feel anything.
 */
@OnlyIn(Dist.CLIENT)
public final class SymptomHudOverlay implements IGuiOverlay {

    private static final int ICON = 16;
    private static final int STRIDE = 18;
    private static final int X = 2;
    private static final int BOTTOM_PAD = 2;

    /**
     * Brightness the desaturated base icon is drawn at: the greyed-out state. The base is the
     * icon's greyscale copy, so this is a plain darkening of an already colourless icon — muted
     * and grey reads as "inert", and the colour blit above it returns each icon's true hue as
     * severity rises. Tunable; 0.5 keeps the shape clearly visible without reading as any real
     * symptom.
     */
    private static final float GREY = 0.5F;

    /** Suffix of the derived greyscale twin of each icon; see the class javadoc. */
    private static final String GREY_SUFFIX = "_grey";

    private static ResourceLocation tex(String name) {
        return new ResourceLocation(ImmersiveHealthIds.MOD_ID, "textures/screens/" + name + ".png");
    }

    @Override
    public void render(ForgeGui gui, GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        if (gui.getMinecraft().player == null) return;
        if (!showForMode(gui.getMinecraft().gameMode == null
                ? GameType.SURVIVAL
                : gui.getMinecraft().gameMode.getPlayerMode())) return;
        if (!ClientSymptomState.hasData()) return;

        ClientSymptomState state = ClientSymptomState.latest();

        // Bottom-left, stacked upward in the board's order: fever on top, fatigue at the corner.
        int y = g.guiHeight() - BOTTOM_PAD - ICON;
        y = draw(g, "tired", state.fatigue(), y);
        y = draw(g, "hurt", state.pain(), y);
        draw(g, "heat", state.fever(), y);
    }

    /**
     * Draws one icon at its severity shade: the dimmed greyscale base is always laid down, then
     * the true-colour icon is blended over it at {@code alpha = severity}. At no symptom the
     * colour is fully transparent and only grey shows; at a full onslaught it is opaque and the
     * icon is its true colour; in between the icon is partially desaturated. The shade <em>is</em>
     * the severity. Severity is clamped on the client snapshot; the guard here only keeps a bad
     * packet from rendering an over-bright icon.
     */
    private int draw(GuiGraphics g, String name, double severity, int y) {
        double s = Math.max(0.0, Math.min(1.0, severity));
        g.setColor(GREY, GREY, GREY, 1.0F);
        g.blit(tex(name + GREY_SUFFIX), X, y, 0.0F, 0.0F, ICON, ICON, ICON, ICON);
        if (s > 0.0) {
            g.setColor(1.0F, 1.0F, 1.0F, (float) s);
            g.blit(tex(name), X, y, 0.0F, 0.0F, ICON, ICON, ICON, ICON);
        }
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        return y - STRIDE;
    }

    /** Survival and Adventure answer to the survival switch; Creative to its own; spectator never. */
    private static boolean showForMode(GameType mode) {
        return switch (mode) {
            case CREATIVE -> IHConfig.SHOW_SYMPTOM_HUD_CREATIVE.get();
            case SPECTATOR -> false;
            default -> IHConfig.SHOW_SYMPTOM_HUD_SURVIVAL.get();
        };
    }
}