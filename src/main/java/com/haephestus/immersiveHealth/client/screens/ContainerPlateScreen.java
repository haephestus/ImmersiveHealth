package com.haephestus.immersiveHealth.client.screens;

import com.haephestus.immersiveHealth.client.menu.ContainerMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The one screen behind all five machine GUIs: the extractor, thickener, purifier, tube and implant
 * chair.
 *
 * <p><b>One class, not five.</b> Upstream's five screens are the same ninety lines — blit one or two
 * plates, optionally a tank/label row, override {@code renderLabels} to suppress the title — with
 * only the textures, offsets and label differing. That is data, so it is supplied as a
 * {@link PlateSpec}. See {@link MachineScreens} for the five specs.
 *
 * <p><b>The title is deliberately not drawn.</b> All five upstream screens override
 * {@code renderLabels} <em>without calling super</em>, so none of them paints the menu title or the
 * "Inventory" label — the plates carry whatever labelling the art has. Reproducing that fidelity
 * means {@link #renderLabels} also skips {@code super}; the purifier is the one that additionally
 * draws its "purifying" text.
 *
 * <p><b>What is omitted.</b> The upstream screens also draw live process state — the extractor's five
 * extraction lights, the thickener's tank-level state sprite and its level/capacity text. Those read
 * machine state this mod does not model (a per-block {@code extracttime} counter and a
 * {@code FLUID_HANDLER} at the opening player's remembered tank position), so they are left out
 * rather than faked; see D-056. The plates and slots below are the whole of what is shown.
 */
public class ContainerPlateScreen extends AbstractContainerScreen<ContainerMenu> {

    /** One image blitted at a fixed offset from the GUI origin. */
    public record Plate(ResourceLocation texture, int x, int y, int width, int height) {}

    /** A single line of text drawn at a fixed offset, mirroring an upstream {@code renderLabels}. */
    public record Label(Component text, int x, int y, int color) {}

    /** Everything that distinguishes one machine screen from another. */
    public record PlateSpec(int imageHeight, List<Plate> plates, @Nullable Label label) {
        public PlateSpec {
            plates = List.copyOf(plates);
        }
    }

    private final PlateSpec spec;

    public ContainerPlateScreen(ContainerMenu menu, Inventory inv, Component title, PlateSpec spec) {
        super(menu, inv, title);
        this.spec = spec;
        this.imageWidth = 176;
        this.imageHeight = spec.imageHeight();
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        for (Plate plate : spec.plates()) {
            g.blit(plate.texture(), leftPos + plate.x(), topPos + plate.y(), 0, 0,
                    plate.width(), plate.height(), plate.width(), plate.height());
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        // Deliberately does NOT call super(): upstream's five machine screens all override
        // renderLabels without calling it, so none draws the menu title or the player-inventory
        // label. Reproduced for fidelity rather than "fixed" by drawing a title the originals lack.
        Label label = spec.label();
        if (label != null) {
            g.drawString(this.font, label.text(), label.x(), label.y(), label.color(), false);
        }
    }
}
