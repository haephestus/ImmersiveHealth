package com.haephestus.immersiveHealth.content;

import com.haephestus.immersiveHealth.content.medication.Medication;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * What the medkit will accept: functional medicine, not anything whose name sounds medical.
 *
 * <p><b>Why a predicate and not a tag.</b> A tag would be a second source of truth that can
 * drift from the registrations, and a typo in one would silently empty every slot. Testing the
 * item type cannot drift: {@link Medication} marks every per-substance medication (both the
 * static and the geo renderer), and the wound-care items are named explicitly below.
 *
 * <p><b>Staged items are deliberately excluded.</b> The reagents, empties and instruments in the
 * {@code STAGED} tab are inert — nothing consumes them and they carry no behaviour. When one is
 * promoted to a real class it is picked up automatically by the {@link Medication} check, or
 * added to the wound-care set below.
 */
public final class MedicalItems {

    private MedicalItems() {
    }

    /** True for a stack the medkit will accept: a medication, or one of the wound-care items. */
    public static boolean isMedical(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        if (stack.getItem() instanceof Medication) {
            return true;
        }
        Item item = stack.getItem();
        return item == ModItems.BANDAGE.get()
                || item == ModItems.BONEFIXATIONBANDS.get()
                || item == ModItems.TOURNIQUET.get()
                || item == ModItems.CLOTTING_AGENT.get()
                || item == ModItems.DISINFECTIONTAPES.get();
    }
}
