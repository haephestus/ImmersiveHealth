package com.haephestus.immersiveHealth.client.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Menu provider for the disease information board.
 *
 * <p>Always opens, like the examination table: there is no precondition on a reference screen, and
 * a {@code null} here would fall the click through and make a working block look broken.
 *
 * <p>The title is the block's own name, as {@link StorageMenuFactory} does — the board already has
 * a {@code block.immersivehealth.disease_information_board} translation, and minting a
 * {@code container.*} key for it would be the same string twice. (The blood test screen's
 * {@code container.immersivehealth.blood_test} key is in fact missing from the lang files; reusing
 * the block name is how this screen avoids inheriting that gap.)
 */
public final class DiseaseBoardMenuFactory {

    private DiseaseBoardMenuFactory() {}

    public static MenuProvider maybeCreate(Level level, BlockPos pos, BlockState state,
                                           Player player, InteractionHand hand) {
        return new MenuProvider() {
            @Override
            public Component getDisplayName() {
                return state.getBlock().getName();
            }

            @Override
            public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player p) {
                return new DiseaseBoardMenu(containerId, inventory);
            }
        };
    }
}
