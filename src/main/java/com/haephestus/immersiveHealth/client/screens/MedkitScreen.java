package com.haephestus.immersiveHealth.client.screens;

import com.haephestus.immersiveHealth.client.menu.MedkitMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/**
 * Screen shared by both medkits.
 *
 * <p>Two purpose-built textures, {@code medkit_small.png} and {@code medkit_large.png} (both
 * 176x150), carry the slot frames for the 2x2 and 4x2 medkit grids; the player inventory area is
 * the standard two-row-plus-hotbar layout baked into both. The screen picks the texture from the
 * menu's slot count, so the art and the slot grid cannot disagree — the same "derive from the
 * one number" choice the storage screen makes.
 *
 * <p>The labels are vanilla's: the title (the kit's own name, so "Medkit Bag" or "Survival
 * Medkit") at the top and "Inventory" above the player grid, both drawn by
 * {@code AbstractContainerScreen}. The generated art carries no baked text, so nothing is
 * painted over.
 */
public class MedkitScreen extends AbstractContainerScreen<MedkitMenu> {

    private static final ResourceLocation SMALL =
            new ResourceLocation("immersivehealth", "textures/screens/medkit_small.png");
    private static final ResourceLocation LARGE =
            new ResourceLocation("immersivehealth", "textures/screens/medkit_large.png");

    public MedkitScreen(MedkitMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 150;
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        ResourceLocation texture = menu.medkitSize() <= 4 ? SMALL : LARGE;
        graphics.blit(texture, leftPos, topPos, 0, 0, imageWidth, imageHeight, imageWidth, imageHeight);
    }
}
