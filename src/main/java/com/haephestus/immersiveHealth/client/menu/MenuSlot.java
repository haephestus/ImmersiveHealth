package com.haephestus.immersiveHealth.client.menu;

import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/**
 * One slot of a machine menu: its index in the bound container, its position in the GUI, and an
 * optional filter on what the player may place there.
 *
 * <p><b>Why the filter is data here and not a subclass per slot.</b> Upstream builds each machine
 * menu out of anonymous {@code SlotItemHandler} subclasses that override {@code mayPlace}, so a
 * seven-slot menu repeats the same anonymous-class boilerplate seven times. The filter is a property
 * of the slot, so it is a field: {@code null} means "anything" and a predicate means "only these".
 *
 * <p>Coordinates are decoded from the upstream menu bytecode, not measured from the textures — see
 * {@link MachineLayouts} and the layout test that locks them.
 */
public record MenuSlot(int index, int x, int y, @Nullable Predicate<ItemStack> mayPlace) {

    /** A slot that accepts any item, used for every player-inventory slot. */
    public static MenuSlot open(int index, int x, int y) {
        return new MenuSlot(index, x, y, null);
    }

    public boolean accepts(ItemStack stack) {
        return mayPlace == null || mayPlace.test(stack);
    }
}
