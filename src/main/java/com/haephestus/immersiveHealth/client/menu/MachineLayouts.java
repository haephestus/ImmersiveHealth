package com.haephestus.immersiveHealth.client.menu;

import com.haephestus.immersiveHealth.content.ModItems;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The five machine menus' slot tables, decoded from the upstream menu bytecode.
 *
 * <p><b>Where these numbers come from.</b> Every coordinate and filter below was read out of
 * {@code ExtractMenu}, {@code ThickenerguiMenu}, {@code PurifyMenu}, {@code TubeMenu} and
 * {@code ChairboxMenu} — their {@code customSlots.put(index, new SlotItemHandler(internal, index, x, y))}
 * calls and the anonymous {@code mayPlace} overrides on each — not measured from the textures.
 * {@code MachineMenuLayoutTest} locks them the way {@code StorageMenuLayoutTest} locks the boxes.
 *
 * <p><b>Output and input slots.</b> Upstream rejects everything from its output slots with a
 * {@code mayPlace} returning {@code false}; that is reproduced by {@link #OUTPUT}. The extractor's
 * slot 0 is upstream's one vanilla-item gate ({@code Items.f_151079_} = glow berries, the organic
 * feedstock) and slot 1 takes an empty tube; the remaining slots are the process's outputs.
 *
 * <p><b>The one deviation: the thickener's slot 0.</b> Upstream gates it on the
 * {@code health_and_disease:protoplasm} item tag. This mod has the protoplasm <em>fluids</em> but no
 * protoplasm item, so that tag has no members here and a faithful predicate would make the slot
 * accept nothing. The guard is therefore omitted (the slot accepts anything) rather than shipping a
 * permanently dead input — recorded in the decision log. Restoring it is a one-line change once a
 * protoplasm item exists and the tag is populated.
 *
 * <p><b>Filters are lazy, and doubly so.</b> {@link #only} takes a {@link Supplier}, and every call
 * wraps even the reference to the item in a lambda. Anything else would evaluate {@code ModItems} or
 * vanilla {@code Items} while these constants initialise — and since they are touched during block
 * registration, that would force those registry-holding classes to load before the registries exist.
 * Reading the layouts in a plain unit test (see {@code MachineMenuLayoutTest}) would then fail with a
 * registry NPE rather than a geometry mismatch. The item is resolved only when a stack is actually
 * tested, in game.
 */
public final class MachineLayouts {

    private MachineLayouts() {}

    /** An output slot: nothing may be placed into it. */
    private static final Predicate<ItemStack> OUTPUT = stack -> false;

    /** A slot that accepts only the item the (lazily resolved) supplier returns. */
    private static Predicate<ItemStack> only(Supplier<Item> item) {
        return stack -> stack.is(item.get());
    }

    public static final MachineLayout EXTRACT = new MachineLayout(7, List.of(
            new MenuSlot(0, 8, 15, only(() -> Items.GLOW_BERRIES)),
            new MenuSlot(1, 8, 53, only(() -> ModItems.EMPTYTUBE.get())),
            new MenuSlot(2, 44, 15, OUTPUT),
            new MenuSlot(3, 67, 15, OUTPUT),
            new MenuSlot(4, 90, 15, OUTPUT),
            new MenuSlot(5, 113, 15, OUTPUT),
            new MenuSlot(6, 136, 15, OUTPUT)), 84, 142);

    public static final MachineLayout THICKENER = new MachineLayout(4, List.of(
            // slot 0's upstream protoplasm-tag guard is omitted; see the class javadoc.
            MenuSlot.open(0, 25, 73),
            new MenuSlot(1, 115, 41, only(() -> ModItems.EMPTYORALLIQUIDBOTTLE.get())),
            new MenuSlot(2, 133, 41, only(() -> ModItems.EMPTYINJECTIONBOTTLE.get())),
            new MenuSlot(3, 133, 73, OUTPUT)), 108, 166);

    public static final MachineLayout PURIFY = new MachineLayout(16, List.of(
            new MenuSlot(0, 24, 12, only(() -> ModItems.CONTAMINATEDSYRINGES.get())),
            new MenuSlot(1, 42, 12, only(() -> ModItems.CONTAMINATEDSYRINGES.get())),
            new MenuSlot(2, 24, 30, only(() -> ModItems.CONTAMINATEDSYRINGES.get())),
            new MenuSlot(3, 42, 30, only(() -> ModItems.CONTAMINATEDSYRINGES.get())),
            new MenuSlot(4, 24, 48, only(() -> ModItems.CONTAMINATEDSYRINGES.get())),
            new MenuSlot(5, 42, 48, only(() -> ModItems.CONTAMINATEDSYRINGES.get())),
            new MenuSlot(6, 24, 66, only(() -> ModItems.CONTAMINATEDSYRINGES.get())),
            new MenuSlot(7, 42, 66, only(() -> ModItems.CONTAMINATEDSYRINGES.get())),
            new MenuSlot(8, 114, 12, only(() -> ModItems.EMPTYHIGHDOSESYRINGE.get())),
            new MenuSlot(9, 132, 12, only(() -> ModItems.EMPTYHIGHDOSESYRINGE.get())),
            new MenuSlot(10, 114, 30, only(() -> ModItems.EMPTYHIGHDOSESYRINGE.get())),
            new MenuSlot(11, 132, 30, only(() -> ModItems.EMPTYHIGHDOSESYRINGE.get())),
            new MenuSlot(12, 114, 48, only(() -> ModItems.EMPTYHIGHDOSESYRINGE.get())),
            new MenuSlot(13, 132, 48, only(() -> ModItems.EMPTYHIGHDOSESYRINGE.get())),
            new MenuSlot(14, 114, 66, only(() -> ModItems.EMPTYHIGHDOSESYRINGE.get())),
            new MenuSlot(15, 132, 66, only(() -> ModItems.EMPTYHIGHDOSESYRINGE.get()))), 108, 166);

    public static final MachineLayout TUBE = new MachineLayout(8, List.of(
            new MenuSlot(0, 52, 14, only(() -> ModItems.BLOODSAMPLES.get())),
            new MenuSlot(1, 52, 32, only(() -> ModItems.BLOODSAMPLES.get())),
            new MenuSlot(2, 70, 14, only(() -> ModItems.BLOODSAMPLES.get())),
            new MenuSlot(3, 70, 32, only(() -> ModItems.BLOODSAMPLES.get())),
            new MenuSlot(4, 88, 14, only(() -> ModItems.BLOODSAMPLES.get())),
            new MenuSlot(5, 88, 32, only(() -> ModItems.BLOODSAMPLES.get())),
            new MenuSlot(6, 106, 14, only(() -> ModItems.BLOODSAMPLES.get())),
            new MenuSlot(7, 106, 32, only(() -> ModItems.BLOODSAMPLES.get()))), 68, 126);

    public static final MachineLayout CHAIRBOX = new MachineLayout(25, List.of(
            new MenuSlot(0, 7, 47, only(() -> ModItems.BREATHMASK_HELMET.get())),
            new MenuSlot(1, 42, 29, only(() -> ModItems.LARGETOOLKIT.get())),
            new MenuSlot(2, 42, 47, only(() -> ModItems.LARGETOOLKIT.get())),
            new MenuSlot(3, 42, 65, only(() -> ModItems.LARGETOOLKIT.get())),
            new MenuSlot(4, 42, 83, only(() -> ModItems.LARGETOOLKIT.get())),
            new MenuSlot(5, 60, 29, only(() -> ModItems.LARGETOOLKIT.get())),
            new MenuSlot(6, 60, 47, only(() -> ModItems.LARGETOOLKIT.get())),
            new MenuSlot(7, 60, 65, only(() -> ModItems.LARGETOOLKIT.get())),
            new MenuSlot(8, 60, 83, only(() -> ModItems.LARGETOOLKIT.get())),
            new MenuSlot(9, 78, 29, only(() -> ModItems.LARGETOOLKIT.get())),
            new MenuSlot(10, 78, 47, only(() -> ModItems.LARGETOOLKIT.get())),
            new MenuSlot(11, 78, 65, only(() -> ModItems.LARGETOOLKIT.get())),
            new MenuSlot(12, 78, 83, only(() -> ModItems.LARGETOOLKIT.get())),
            new MenuSlot(13, 115, 29, only(() -> ModItems.RADIATIONBOTTLE.get())),
            new MenuSlot(14, 115, 47, only(() -> ModItems.RADIATIONBOTTLE.get())),
            new MenuSlot(15, 115, 65, only(() -> ModItems.RADIATIONBOTTLE.get())),
            new MenuSlot(16, 115, 83, only(() -> ModItems.RADIATIONBOTTLE.get())),
            new MenuSlot(17, 133, 29, only(() -> ModItems.RADIATIONBOTTLE.get())),
            new MenuSlot(18, 133, 47, only(() -> ModItems.RADIATIONBOTTLE.get())),
            new MenuSlot(19, 133, 65, only(() -> ModItems.RADIATIONBOTTLE.get())),
            new MenuSlot(20, 133, 83, only(() -> ModItems.RADIATIONBOTTLE.get())),
            new MenuSlot(21, 151, 29, only(() -> ModItems.RADIATIONBOTTLE.get())),
            new MenuSlot(22, 151, 47, only(() -> ModItems.RADIATIONBOTTLE.get())),
            new MenuSlot(23, 151, 65, only(() -> ModItems.RADIATIONBOTTLE.get())),
            new MenuSlot(24, 151, 83, only(() -> ModItems.RADIATIONBOTTLE.get()))), 122, 180);
}
