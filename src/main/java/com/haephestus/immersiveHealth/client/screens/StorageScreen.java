package com.haephestus.immersiveHealth.client.screens;

import com.haephestus.immersiveHealth.client.menu.StorageMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/**
 * Screen shared by the two storage boxes.
 *
 * <p>Textures are the upstream {@code boxgui2.png} (176x200, drawn once — the player
 * inventory area is baked into it) and, for the medical box,
 * {@code medi22.png} (176x75) with {@code inventury.png} (176x100) laid over it at
 * +74px, exactly as the upstream {@code BoxguiScreen}/{@code MediScreen} draw them.
 *
 * <p><b>One class for both boxes.</b> The guest-slot grids differ only by container size
 * (see {@link StorageMenu#containerSlots}), so the screen derives its texture, its image
 * height, and which slots exist from the same size. A wrong pairing is impossible; the two
 * upstream screens were two files that could drift apart.
 */
public class StorageScreen extends AbstractContainerScreen<StorageMenu> {

    private static final ResourceLocation BOX =
            new ResourceLocation("immersivehealth", "textures/screens/boxgui2.png");
    private static final ResourceLocation MEDI =
            new ResourceLocation("immersivehealth", "textures/screens/medi22.png");
    private static final ResourceLocation INVENT =
            new ResourceLocation("immersivehealth", "textures/screens/inventury.png");

    public StorageScreen(StorageMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = 176;
        this.imageHeight = menu.containerSize() == StorageMenu.BOX_SIZE ? 200 : 166;
    }

    /**
     * Deliberately does NOT call super(). Upstream's {@code BoxguiScreen} and {@code MediScreen}
     * both override {@code renderLabels} with an empty body, so neither paints the menu title nor
     * the "Inventory" label — the plates carry whatever labelling the art has. Vanilla would
     * otherwise draw the title at (8,6) straight over the cross logo on the box texture, and the
     * player-inventory label at (8, imageHeight-94), over the medical box's guest grid. Same
     * choice as {@link ContainerPlateScreen} for the five machine screens.
     */
    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        // no-op: see the javadoc above.
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        boolean box = menu.containerSize() == StorageMenu.BOX_SIZE;
        if (box) {
            // boxgui2.png is a full 176x200 GUI, player area included.
            g.blit(BOX, leftPos, topPos, 0, 0, 176, imageHeight, 176, imageHeight);
        } else {
            // medi22.png is only 176x75 (guest slots); the player inventory comes from
            // inventury.png (176x100) laid over it at +74, exactly as the upstream
            // MediScreen draws them. Blitting medi22 at imageHeight (166) instead would
            // read 91px past the end of the texture.
            g.blit(MEDI, leftPos, topPos, 0, 0, 176, 75, 176, 75);
            g.blit(INVENT, leftPos, topPos + 74, 0, 0, 176, 100, 176, 100);
        }
    }
}