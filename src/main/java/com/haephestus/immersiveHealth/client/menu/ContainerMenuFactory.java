package com.haephestus.immersiveHealth.client.menu;

import com.haephestus.immersiveHealth.content.IHBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Supplier;

/**
 * Menu provider shared by all five machine blocks.
 *
 * <p><b>Why one factory.</b> The five providers differ only in which {@link MenuType} and
 * {@link MachineLayout} they build; the rest — refuse when the block has no entity, name the screen
 * after the block, carry the position over the network so the client can find the same container — is
 * identical. The block passes its type and layout and gets an {@link IHBlock.MenuFactory} back.
 *
 * <p><b>The type is a {@link Supplier}, not a {@link MenuType}.</b> The blocks are registered before
 * the menu types, so a block cannot hold a resolved {@code MenuType} at registration time.
 * {@code ModBlocks} therefore passes {@code () -> MenuTypes.EXTRACT_MENU.get()}, which is only
 * evaluated when a player actually opens the machine.
 *
 * <p><b>The position travels as extra data.</b> A slot menu must bind to the actual block entity,
 * and the client can only find it by position, so the provider writes it via
 * {@link IHBlock.ExtraDataMenuProvider} exactly as {@code StorageMenuFactory} does.
 */
public final class ContainerMenuFactory {

    private ContainerMenuFactory() {}

    public static IHBlock.MenuFactory factory(Supplier<MenuType<?>> type, MachineLayout layout) {
        return (level, pos, state, player, hand) -> maybeCreate(level, pos, state, type, layout);
    }

    /**
     * Declines ({@code null} — the click falls through) only when the block has no container entity;
     * a machine with one always opens, empty or not, exactly like upstream.
     */
    private static MenuProvider maybeCreate(Level level, BlockPos pos, BlockState state,
                                            Supplier<MenuType<?>> type, MachineLayout layout) {
        if (!(level.getBlockEntity(pos) instanceof Container container)) {
            return null;
        }
        return new IHBlock.ExtraDataMenuProvider() {
            @Override
            public Component getDisplayName() {
                return state.getBlock().getName();
            }

            @Override
            public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player p) {
                return new ContainerMenu(type.get(), layout, containerId, inventory, container);
            }

            @Override
            public void writeClientData(FriendlyByteBuf buf) {
                buf.writeBlockPos(pos);
            }
        };
    }
}
