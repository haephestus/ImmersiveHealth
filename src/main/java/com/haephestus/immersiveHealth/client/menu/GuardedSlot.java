package com.haephestus.immersiveHealth.client.menu;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * A container slot whose acceptance is the {@link MenuSlot}'s filter.
 *
 * <p>Vanilla {@code Slot} has no per-slot item filter; upstream gets one by subclassing
 * {@code SlotItemHandler} anonymously per slot. One small class with the filter as a field replaces
 * that boilerplate.
 */
final class GuardedSlot extends Slot {

    private final MenuSlot spec;

    GuardedSlot(Container container, MenuSlot spec) {
        super(container, spec.index(), spec.x(), spec.y());
        this.spec = spec;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return spec.accepts(stack);
    }
}
