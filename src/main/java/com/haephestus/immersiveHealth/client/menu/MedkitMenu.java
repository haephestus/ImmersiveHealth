package com.haephestus.immersiveHealth.client.menu;

import com.haephestus.immersiveHealth.content.MedicalItems;
import com.haephestus.immersiveHealth.content.MenuTypes;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The menu behind both medkits.
 *
 * <p><b>One class for both kits.</b> They differ only by slot count, and the count arrives in
 * the open-screen packet (see {@code MedkitItem}), so a single menu type and a single class
 * serve the 4-slot bag and the 8-slot survival kit. The slot count also drives the grid: 4 slots
 * lay out 2x2, 8 slots 4x2, each centred in the 176-wide GUI.
 *
 * <p><b>Filtered slots.</b> Each medkit slot is a {@link GuardedSlot} whose spec is a
 * {@link MenuSlot} carrying {@link MedicalItems#isMedical}. That is what makes the kit a
 * <em>medical</em> kit: the slot refuses anything else, on both the client (so the item never
 * leaves the cursor) and the server (so the authoritative container never holds it).
 *
 * <p><b>Persistence.</b> The bound {@link MedkitInventory} writes every change back to the kit
 * stack's NBT, so moving a slot is enough to save; {@link #removed} saves once more on close to
 * cover a change that did not route through a slot.
 */
public final class MedkitMenu extends AbstractContainerMenu {

    /** Where the 27 player-inventory slots start, and the hotbar row, in GUI-relative pixels. */
    private static final int PLAYER_INV_Y = 68;
    private static final int HOTBAR_Y = 126;
    private static final int SLOT_PITCH = 18;

    private final MedkitInventory medkit;
    private final int medkitSize;

    /** Client path: the slot count comes from the open-screen packet. */
    public MedkitMenu(int containerId, Inventory inventory, FriendlyByteBuf buffer) {
        this(containerId, inventory, new MedkitInventory(buffer.readVarInt()));
    }

    /** The layout: medkit slots on top (filtered to medical items), then the 36 player slots. */
    public MedkitMenu(int containerId, Inventory inventory, MedkitInventory medkit) {
        super(MenuTypes.MEDKIT_MENU.get(), containerId);
        this.medkit = medkit;
        this.medkitSize = medkit.getContainerSize();

        int cols = medkitSize <= 4 ? 2 : 4;
        int startX = (176 - cols * SLOT_PITCH) / 2;
        for (int i = 0; i < medkitSize; i++) {
            int col = i % cols;
            int row = i / cols;
            addSlot(new GuardedSlot(medkit, new MenuSlot(i,
                    startX + col * SLOT_PITCH, 18 + row * SLOT_PITCH, MedicalItems::isMedical)));
        }

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9,
                        8 + col * SLOT_PITCH, PLAYER_INV_Y + row * SLOT_PITCH));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * SLOT_PITCH, HOTBAR_Y));
        }
    }

    /** Server-side factory: binds the menu to the kit stack the player right-clicked. */
    public static MedkitMenu forMedkit(int containerId, Inventory inventory, ItemStack medkit,
                                       int slots) {
        return new MedkitMenu(containerId, inventory, new MedkitInventory(medkit, slots));
    }

    public int medkitSize() {
        return medkitSize;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();
            if (index < this.medkitSize) {
                if (!moveItemStackTo(stack, this.medkitSize, this.medkitSize + 36, true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                if (!moveItemStackTo(stack, 0, this.medkitSize, false)) {
                    return ItemStack.EMPTY;
                }
            }
            if (stack.isEmpty()) {
                slot.set(ItemStack.EMPTY);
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
        return true;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        // The slot-driven saves cover the normal path; this catches a close that followed a
        // change the slots did not see.
        medkit.save();
    }
}
