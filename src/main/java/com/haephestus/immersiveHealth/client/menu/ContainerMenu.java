package com.haephestus.immersiveHealth.client.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * The one menu behind all five machine screens: the extractor, thickener, purifier, tube and implant
 * chair.
 *
 * <p><b>One class, not five.</b> The five upstream menus differ only by slot count, slot positions
 * and per-slot item filters — all of which are data ({@link MachineLayouts}). Everything with real
 * behaviour is identical: bind to the block entity the position names, add the container slots then
 * the 36 player slots, move stacks between them, drop the binding when the screen closes. Five
 * copy-pasted classes would be five places for that logic to drift.
 *
 * <p><b>The menu type is passed in, not derived.</b> {@code AbstractContainerMenu} stores its type
 * to tell the client which menu to build; a single generic class cannot know which of the five types
 * constructed it, so each {@code MenuType} hands its own through. The type's factory lambda resolves
 * {@code MenuTypes.EXTRACT_MENU.get()} lazily at menu-open time, long after registration, so the
 * self-reference is safe.
 *
 * <p><b>Network path.</b> Same as the storage boxes: the client menu is built from the
 * {@link FriendlyByteBuf} carrying the block position, so the screen can find the same entity.
 * {@link #removed} releases the entity binding on close (the storage boxes use that hook to drop a
 * lid; the vanilla-model machines have nothing to drop and the inherited {@code stopOpen} is a
 * no-op).
 */
public final class ContainerMenu extends AbstractContainerMenu {

    private final Container container;
    private final int containerSize;

    /** Client path: the position comes from the open-screen packet. */
    public ContainerMenu(MenuType<?> type, MachineLayout layout, int containerId, Inventory inventory,
                         FriendlyByteBuf buffer) {
        this(type, layout, containerId, inventory, buffer.readBlockPos());
    }

    /** The block position resolves to the container; a missing entity falls back to a blank one. */
    public ContainerMenu(MenuType<?> type, MachineLayout layout, int containerId, Inventory inventory,
                         BlockPos pos) {
        this(type, layout, containerId, inventory, find(inventory, pos));
    }

    /**
     * Server path.
     *
     * @param container the machine's block entity. {@code null} only when the client cannot find the
     *                  entity (a desync this server never produces); the fallback is a blank
     *                  container of the right size so the screen renders instead of null-dereferencing.
     */
    public ContainerMenu(MenuType<?> type, MachineLayout layout, int containerId, Inventory inventory,
                         @Nullable Container container) {
        super(type, containerId);
        this.container = container != null ? container : new SimpleContainer(layout.containerSize());
        this.containerSize = this.container.getContainerSize();

        for (MenuSlot slot : layout.containerSlots()) {
            addSlot(new GuardedSlot(this.container, slot));
        }
        for (MenuSlot slot : layout.playerSlots()) {
            addSlot(new Slot(inventory, slot.index(), slot.x(), slot.y()));
        }

        if (container != null && !inventory.player.level().isClientSide) {
            container.startOpen(inventory.player);
        }
    }

    @Nullable
    private static Container find(Inventory inventory, BlockPos pos) {
        return inventory.player.level().getBlockEntity(pos) instanceof Container container
                ? container
                : null;
    }

    public int containerSize() {
        return containerSize;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();
            if (index < this.containerSize) {
                if (!moveItemStackTo(stack, this.containerSize, this.containerSize + 36, true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                if (!moveItemStackTo(stack, 0, this.containerSize, false)) {
                    return ItemStack.EMPTY;
                }
            }
            if (stack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
            if (stack.getCount() == result.getCount()) {
                return ItemStack.EMPTY;
            }
            slot.onTake(player, stack);
        }
        return result;
    }

    @Override
    public boolean stillValid(Player player) {
        return this.container.stillValid(player);
    }

    @Override
    public void removed(Player player) {
        if (!player.level().isClientSide) {
            this.container.stopOpen(player);
        }
        super.removed(player);
    }
}
