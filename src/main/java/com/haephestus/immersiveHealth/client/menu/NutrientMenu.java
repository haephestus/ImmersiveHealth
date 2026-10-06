package com.haephestus.immersiveHealth.client.menu;

import com.haephestus.immersiveHealth.content.MenuTypes;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/**
 * Menu behind the health analyser screen.
 *
 * <p>This menu carries <b>no data and has no slots</b>. It exists only so that
 * {@code Block#use} can hand Forge a {@code MenuProvider}, which is the supported way to open a
 * screen from a block; Forge's own open-screen packet does the opening.
 *
 * <p>Why no packet: the analyser shows a reading that was captured when the sample was drawn,
 * and that reading lives in the sample's NBT. The client's own inventory is already
 * synchronised with full NBT, so the screen can read it directly. Adding a packet would move
 * bytes the client already holds and would introduce a window where the screen renders before
 * its data arrives. {@link #stillValid} stays permissive for the same reason — there is no
 * server-side invariant to enforce, and a container that pretends to validate something it does
 * not is worse than one that admits it has nothing to validate.
 *
 * <p>Distinct from {@link BloodPanelMenu}, which does send: the examination table reads the
 * panel on the server and pushes it, because its screen is registered against a
 * {@code ClientPanelHolder} that predates the analyser's direct-read approach.
 */
public final class NutrientMenu extends AbstractContainerMenu {

    public NutrientMenu(int containerId, Inventory inventory) {
        super(MenuTypes.NUTRIENT_MENU.get(), containerId);
    }

    public NutrientMenu(int containerId, Inventory inventory, FriendlyByteBuf data) {
        this(containerId, inventory);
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