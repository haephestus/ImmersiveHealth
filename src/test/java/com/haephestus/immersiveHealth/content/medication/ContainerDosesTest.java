package com.haephestus.immersiveHealth.content.medication;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.nbt.CompoundTag;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The drain contract every container consumer shares, pinned at the tag level.
 *
 * <p>{@link ContainerDoses} is the one integer the whole medication/coagulant pipeline rides
 * on, and it carries two deliberately different reads — {@code read} (absent means <b>0</b>,
 * the coagulant pipeline whose creator writes the count) and {@code readOrFull} (absent means
 * <b>full</b>, the medication bottle created on the shelf). If either rule changes silently
 * the bottle becomes an unauthorised cure-all or the coagulant pipeline mints syringes from
 * nothing, so this test has to be able to fail.
 */
class ContainerDosesTest {

    private static final int CAP = ContainerDoses.MEDICATION_CAPACITY;

    @Test
    @DisplayName("an absent tag is full for medications but zero for the coagulant pipeline")
    void theTwoReadsAgreeToDisagree() {
        CompoundTag fresh = new CompoundTag();
        assertEquals(0, ContainerDoses.read(fresh));
        assertEquals(CAP, ContainerDoses.readOrFull(fresh, CAP));

        // And a null tag (no NBT at all yet) reads the same way rather than crashing.
        assertNull_read(null);
    }

    private void assertNull_read(CompoundTag tag) {
        assertEquals(0, ContainerDoses.read(tag));
        assertEquals(CAP, ContainerDoses.readOrFull(tag, CAP));
    }

    @Test
    @DisplayName("the first use of a shelf-fresh medication bottle lands on capacity - 1")
    void shelfFreshBottlesDrainFromFull() {
        CompoundTag bottle = new CompoundTag();
        assertEquals(CAP - 1, ContainerDoses.decrementOrFull(bottle, CAP));
        assertEquals(CAP - 1, ContainerDoses.readOrFull(bottle, CAP));
    }

    @Test
    @DisplayName("an explicitly-drained bottle acts on nothing instead of refilling itself")
    void drainedMeansDrained() {
        CompoundTag bottle = new CompoundTag();
        bottle.putInt(ContainerDoses.TAG, 0);
        assertEquals(0, ContainerDoses.readOrFull(bottle, CAP));
        assertEquals(0, ContainerDoses.decrementOrFull(bottle, CAP));
    }

    @Test
    @DisplayName("the last dose is spent exactly once: 1 stays 0, not -1, not 1")
    void theLastDoseLeaksNothing() {
        CompoundTag bottle = new CompoundTag();
        ContainerDoses.write(bottle, 1);
        assertEquals(0, ContainerDoses.decrement(bottle));
        assertEquals(0, ContainerDoses.decrement(bottle));
        assertEquals(0, ContainerDoses.read(bottle));
    }

    @Test
    @DisplayName("decrement of an unopened coagulant container spends nothing past zero")
    void unprocessedContainersClampAtZero() {
        CompoundTag stack = new CompoundTag();
        assertEquals(0, ContainerDoses.decrement(stack));
        assertEquals(0, ContainerDoses.read(stack));
    }

    @Test
    @DisplayName("write-then-read round trips, including an explicit zero")
    void writesAreExplicit() {
        CompoundTag tag = new CompoundTag();
        ContainerDoses.write(tag, 3);
        assertEquals(3, ContainerDoses.read(tag));
        assertEquals(3, ContainerDoses.readOrFull(tag, CAP));
        ContainerDoses.write(tag, 0);
        assertEquals(0, ContainerDoses.read(tag));
        // Explicitly written zero is honoured — never silently upgraded back to full.
        assertEquals(0, ContainerDoses.readOrFull(tag, CAP));
    }

    @Test
    @DisplayName("negative counts cannot be smuggled in through write")
    void negativesClamp() {
        CompoundTag tag = new CompoundTag();
        ContainerDoses.write(tag, -2);
        assertEquals(0, ContainerDoses.read(tag));
    }
}
