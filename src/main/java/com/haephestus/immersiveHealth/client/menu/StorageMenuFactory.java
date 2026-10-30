package com.haephestus.immersiveHealth.client.menu;

import com.haephestus.immersiveHealth.content.IHBlock;
import com.haephestus.immersiveHealth.content.IHContainerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Menu provider for the two storage boxes.
 *
 * <p><b>Why this carries the position over the network and the zero-slot menus do not.</b>
 * A slot menu must bind to the actual block entity so {@link net.minecraft.world.inventory.Slot}
 * can read and write it; a zero-slot screen has nothing to bind. {@link IHBlock#use} is
 * therefore given an {@link IHBlock.ExtraDataMenuProvider} for these boxes and sends the
 * position as extra data when opening the screen — without it the client-side menu
 * constructor would receive no way to find the container.
 *
 * <p><b>Title comes from the block, not a new translation key.</b> The two containers reuse
 * the existing {@code block.immersivehealth.*} names ("Medicalbox", "Medical Anti-collision
 * Box") rather than inventing {@code container.*} keys that would say the same thing twice
 * on the same screen.
 */
public final class StorageMenuFactory {

    private StorageMenuFactory() {}

    /**
     * Declines ({@code null} — the click falls through) only when the box has no block
     * entity; a box with one always opens, exactly like upstream, empty or not.
     */
    public static MenuProvider maybeCreate(Level level, BlockPos pos, BlockState state,
                                           Player player, InteractionHand hand) {
        if (!(level.getBlockEntity(pos) instanceof IHContainerBlockEntity container)) {
            return null;
        }
        return new IHBlock.ExtraDataMenuProvider() {
            @Override
            public Component getDisplayName() {
                return state.getBlock().getName();
            }

            @Override
            public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player p) {
                return new StorageMenu(containerId, inventory, container);
            }

            @Override
            public void writeClientData(FriendlyByteBuf buf) {
                buf.writeBlockPos(pos);
            }
        };
    }
}