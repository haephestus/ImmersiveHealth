package com.haephestus.immersiveHealth.client.menu;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * The contents of a medkit, persisted in the kit stack's NBT.
 *
 * <p><b>Why this exists rather than a plain {@code SimpleContainer}.</b> A medkit is an item,
 * not a block, so it has no block entity to hold its inventory. The contents live in the item
 * stack itself under an {@code Items} list (the same shape vanilla uses for container items),
 * and this class is the bridge: it loads that list when the menu opens and writes it back every
 * time a slot changes, so the kit's contents travel with the stack through drops, chests and
 * world saves.
 *
 * <p><b>The server side owns the stack; the client side is anonymous.</b> The server constructs
 * one bound to the player's real stack, so {@link #setChanged} mutates that stack in place. The
 * client constructs one with no stack: its slots are filled by the server's container sync, and
 * {@code setChanged} there is a no-op rather than writing to a fake item.
 *
 * <p><b>The load guard.</b> {@link net.minecraft.world.SimpleContainer} calls {@code setChanged}
 * on every {@code setItem}, so loading would immediately re-save each entry as it is read. A
 * one-shot flag suppresses the save until the load is finished.
 */
public class MedkitInventory extends SimpleContainer {

    private static final String ITEMS = "Items";
    private static final String SLOT = "Slot";

    /** {@code null} on the client: nothing to persist, so {@link #setChanged} does nothing. */
    @Nullable
    private final ItemStack medkit;

    private boolean loading;

    /** Client-side: a blank container of the right size, filled by the server's slot sync. */
    public MedkitInventory(int size) {
        super(size);
        this.medkit = null;
    }

    /** Server-side: bound to the real kit stack, reading its contents and writing them back. */
    public MedkitInventory(ItemStack medkit, int size) {
        super(size);
        this.medkit = medkit;
        load();
    }

    private void load() {
        if (medkit == null || !medkit.hasTag()) {
            return;
        }
        ListTag list = medkit.getTag().getList(ITEMS, Tag.TAG_COMPOUND);
        this.loading = true;
        try {
            for (int i = 0; i < list.size(); i++) {
                CompoundTag entry = list.getCompound(i);
                int slot = entry.getByte(SLOT) & 0xFF;
                if (slot < getContainerSize()) {
                    setItem(slot, ItemStack.of(entry));
                }
            }
        } finally {
            this.loading = false;
        }
    }

    @Override
    public void setChanged() {
        if (medkit != null && !loading) {
            save();
        }
    }

    /** Writes the current contents into the kit stack's NBT. No-op on the client. */
    public void save() {
        if (medkit == null) {
            return;
        }
        ListTag list = new ListTag();
        for (int i = 0; i < getContainerSize(); i++) {
            ItemStack stack = getItem(i);
            if (!stack.isEmpty()) {
                CompoundTag entry = stack.save(new CompoundTag());
                entry.putByte(SLOT, (byte) i);
                list.add(entry);
            }
        }
        medkit.getOrCreateTag().put(ITEMS, list);
    }
}
