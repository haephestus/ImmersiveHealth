package com.haephestus.immersiveHealth.client.menu;

import com.haephestus.immersiveHealth.content.MenuTypes;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/**
 * Menu for the disease information board.
 *
 * <p>Zero slots: the board is a reference, not a container. It reads the disease and syndrome
 * registries, which both sides build identically — the disease set is static and the syndrome set
 * is loaded from the same datapacks on the client and the server — so the screen needs no server
 * payload at all. It is the same shape as {@link BloodPanelMenu} minus the network push.
 *
 * <p>Consequence of "no payload": a client-side point of truth could differ from the server's if a
 * pack ships syndromes the other side lacks, but the board shows the shared <em>model</em>, never
 * this player's state, so a mismatch cannot misreport a body. That is what keeps it clear of the
 * diagnostic-readout concern D-020 was written for.
 *
 * <p>{@link #stillValid} returns {@code true}: walking away does not blank a reference sheet. The
 * blood panel made the same call for the same reason.
 */
public final class DiseaseBoardMenu extends AbstractContainerMenu {

    public DiseaseBoardMenu(int containerId, Inventory inventory, FriendlyByteBuf data) {
        this(containerId, inventory);
    }

    public DiseaseBoardMenu(int containerId, Inventory inventory) {
        super(MenuTypes.DISEASE_BOARD_MENU.get(), containerId);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }
}
