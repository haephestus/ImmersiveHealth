package com.haephestus.immersiveHealth.content.medication;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/**
 * The per-container dose count, shared by every container in a medication pipeline.
 *
 * <p>Upstream's containers are discreteNamed items (one vial = one use). The coagulant
 * bottles are not: one bottle holds four syringe draws and the panel flow consumes single
 * doses, so the count rides on the stack's NBT. The read is "absent means zero", written
 * once by the class that creates a full container, and the item classes own the refill /
 * empty-swap rules — this is only the one integer.
 *
 * <p>The tag name is single and public so a save written before a rename still loads, and
 * so the panel packet's decrement and the item classes agree on exactly one key.
 */
public final class ContainerDoses {

    public static final String TAG = "Doses";

    /**
     * The dose capacity of a refillable medication container (a bottle of tablets, a syrup
     * bottle). Matches the coagulant bottle's four draws — one number, one place, no per-type
     * tuning table until something asks for one.
     */
    public static final int MEDICATION_CAPACITY = 4;

    private ContainerDoses() {
    }

    /** The doses currently in the container; an absent tag reads as 0 (an empty container). */
    public static int read(ItemStack stack) {
        return read(stack.getTag());
    }

    /** Tag-level twin of {@link #read(ItemStack)} — the one place the absent-means-zero rule lives. */
    public static int read(CompoundTag tag) {
        return tag == null ? 0 : Math.max(0, tag.getInt(TAG));
    }

    /**
     * The medication-container read: an <b>absent tag reads as full</b>, because a medication
     * bottle is created "on the shelf" (creative menu, give command, recipe output) and no
     * creator writes a full count for it. An explicitly written 0 is the drained state, and
     * {@link #write} always writes explicitly. Contrast {@link #read}, whose absent-tag-zero
     * contract belongs to the coagulant pipeline, where the creator writes the count and an
     * absent tag only ever happens to an unprocessed container — two shipped states, two
     * reads, the same one integer.
     */
    public static int readOrFull(ItemStack stack, int capacity) {
        return readOrFull(stack.getTag(), capacity);
    }

    /** Tag-level twin of {@link #readOrFull(ItemStack, int)} — the absent-means-full rule. */
    public static int readOrFull(CompoundTag tag, int capacity) {
        return tag == null || !tag.contains(TAG) ? capacity : Math.max(0, tag.getInt(TAG));
    }

    /** Writes the dose count. Zero keeps the tag rather than stripping it — harmless either way. */
    public static void write(ItemStack stack, int doses) {
        write(stack.getOrCreateTag(), doses);
    }

    /** Tag-level twin of {@link #write(ItemStack, int)}: writes into an existing tag. */
    public static void write(CompoundTag tag, int doses) {
        tag.putInt(TAG, Math.max(0, doses));
    }

    /** Subtracts one dose, clamped at zero; returns the count left afterwards. */
    public static int decrement(ItemStack stack) {
        int left = Math.max(0, read(stack) - 1);
        write(stack, left);
        return left;
    }

    /** Tag-level twin of {@link #decrement(ItemStack)}: reads through {@link #read(CompoundTag)}. */
    public static int decrement(CompoundTag tag) {
        int left = Math.max(0, read(tag) - 1);
        if (tag != null) {
            write(tag, left);
        }
        return left;
    }

    /**
     * {@link #decrement} for a medication container: decrements the {@link #readOrFull}
     * value, so the first use of a shelf-fresh bottle (absent tag) lands on capacity - 1.
     */
    public static int decrementOrFull(ItemStack stack, int capacity) {
        int left = Math.max(0, readOrFull(stack, capacity) - 1);
        write(stack, left);
        return left;
    }

    /** Tag-level twin of {@link #decrementOrFull(ItemStack, int)} — the shelf-fresh drain rule. */
    public static int decrementOrFull(CompoundTag tag, int capacity) {
        int left = Math.max(0, readOrFull(tag, capacity) - 1);
        if (tag != null) {
            write(tag, left);
        }
        return left;
    }
}
