package com.haephestus.immersiveHealth.content.instinct;

import com.haephestus.immersiveHealth.client.menu.MedkitMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkHooks;

/**
 * A medkit: right-click to open a filtered inventory of medical items.
 *
 * <p><b>One class, two items.</b> The small medkit bag and the survival medkit differ only by
 * slot count (4 and 8), so the count is a constructor argument rather than a subclass. The
 * layout the count drives lives in {@link MedkitMenu}; this class only carries the number and
 * opens the screen.
 *
 * <p><b>Opened through {@link NetworkHooks}, not {@code player.openMenu}.</b>
 * {@code Player.openMenu} sends no extra data, so the client-side menu factory would receive a
 * null buffer and could not learn the slot count. Sending the count in the open-screen packet
 * lets one {@code MenuType} and one menu class serve both kits — the client rebuilds a container
 * of the right size before the server syncs its contents into it.
 *
 * <p><b>{@code stacksTo(1)}.</b> The kit's contents are stored in the stack's NBT (see
 * {@code MedkitInventory}); a stackable kit would share that NBT across the stack, so the kit is
 * deliberately single.
 */
public class MedkitItem extends Item {

    private final int slots;

    public MedkitItem(int slots) {
        super(new Properties().stacksTo(1));
        this.slots = slots;
    }

    /** The number of medical slots this kit holds. */
    public int slots() {
        return slots;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            // The server sends the open-screen packet; a client-side open would be a second,
            // unsynchronised menu. Success here is only the hand-swing acknowledgement.
            return InteractionResultHolder.success(stack);
        }
        if (player instanceof ServerPlayer serverPlayer) {
            NetworkHooks.openScreen(serverPlayer, new Provider(stack, slots),
                    buf -> buf.writeVarInt(slots));
        }
        return InteractionResultHolder.consume(stack);
    }

    /**
     * Menu provider bound to the exact stack that was right-clicked, so the container the menu
     * writes is the one the player is holding.
     */
    private static final class Provider implements MenuProvider {

        private final ItemStack stack;
        private final int slots;

        private Provider(ItemStack stack, int slots) {
            this.stack = stack;
            this.slots = slots;
        }

        @Override
        public Component getDisplayName() {
            return stack.getHoverName();
        }

        @Override
        public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
            return MedkitMenu.forMedkit(containerId, inventory, stack, slots);
        }
    }
}
