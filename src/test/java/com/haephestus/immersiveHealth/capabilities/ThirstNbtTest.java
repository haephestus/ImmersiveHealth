package com.haephestus.immersiveHealth.capabilities;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.haephestus.immersiveHealth.sim.BodyVolumes;

import net.minecraft.nbt.CompoundTag;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Thirst persistence, including the move from the old two-pool layout to the compartment model
 * (D-051). The migration is the risky part: a save written before D-051 carries {@code hydration}
 * and {@code thirst}, not {@code vascular}/{@code tissue}/{@code solute}, and must be read as an
 * isotonic body rather than crashing or loading empty.
 */
class ThirstNbtTest {

    private static final double EPS = 1.0E-9;

    private static void assertSameCompartments(Thirst expected, Thirst actual) {
        assertEquals(expected.getVascular(), actual.getVascular(), EPS, "vascular");
        assertEquals(expected.getTissue(), actual.getTissue(), EPS, "tissue");
        assertEquals(expected.getSolute(), actual.getSolute(), EPS, "solute");
    }

    private static Thirst roundTrip(Thirst t) {
        Thirst restored = new Thirst();
        restored.deserializeNBT(t.serializeNBT());
        return restored;
    }

    @Test
    @DisplayName("a nominal body round-trips")
    void roundTripsNominal() {
        assertSameCompartments(new Thirst(), roundTrip(new Thirst()));
    }

    @Test
    @DisplayName("a played-down body round-trips, which is the case that matters")
    void roundTripsAPlayedDownBody() {
        Thirst t = new Thirst();
        t.setState(new BodyVolumes.State(3.1, 18.4, 24.0));
        assertSameCompartments(t, roundTrip(t));
    }

    @Test
    @DisplayName("an empty tag loads as a nominal body, not an empty one")
    void emptyTagFallsBackToNominal() {
        // Fresh world, or a tag from a version that wrote nothing. Loading as zero would read as a
        // desiccated body that can never recover.
        Thirst loaded = new Thirst();
        loaded.setState(new BodyVolumes.State(0.0, 0.0, 0.0));
        loaded.loadNBTData(new CompoundTag());
        assertSameCompartments(new Thirst(), loaded);
    }

    @Test
    @DisplayName("the current format stores three compartment keys")
    void currentFormatStoresCompartments() {
        CompoundTag tag = new Thirst().serializeNBT();
        assertEquals(BodyVolumes.VASCULAR_SETPOINT, tag.getDouble("vascular"), EPS);
        assertEquals(BodyVolumes.TISSUE_SETPOINT, tag.getDouble("tissue"), EPS);
        assertEquals(BodyVolumes.NOMINAL_SOLUTE, tag.getDouble("solute"), EPS);
    }

    @Test
    @DisplayName("a legacy hydration=100 save loads as a full nominal body")
    void legacyFullSaveLoadsAsNominal() {
        // The old scheme: hydration 0..100, plus a separate fast pool we now drop.
        CompoundTag legacy = new CompoundTag();
        legacy.putDouble("hydration", 100.0);
        legacy.putDouble("thirst", 12.0);

        Thirst loaded = new Thirst();
        loaded.loadNBTData(legacy);

        assertSameCompartments(new Thirst(), loaded);
    }

    @Test
    @DisplayName("a legacy half-full save loads isotonically, fast pool ignored")
    void legacyHalfFullSaveLoadsIsotonically() {
        CompoundTag legacy = new CompoundTag();
        legacy.putDouble("hydration", 50.0); // half of nominal 42 L = 21 L
        legacy.putDouble("thirst", 20.0);    // the dropped fast pool must not affect the result

        Thirst loaded = new Thirst();
        loaded.loadNBTData(legacy);

        assertEquals(5.0, loaded.getVascular(), EPS, "vascular loads at its setpoint");
        assertEquals(16.0, loaded.getTissue(), EPS, "the rest goes to tissue");
        assertEquals(21.0, loaded.getSolute(), EPS, "loaded isotonic, so solute = total water");
        assertEquals(BodyVolumes.NOMINAL_OSMOLALITY, loaded.signals().osmolality(), EPS);
    }

    @Test
    @DisplayName("a legacy save drier than the vascular setpoint puts nothing into tissue")
    void legacySaveBelowSetpointDoesNotGoNegative() {
        CompoundTag legacy = new CompoundTag();
        legacy.putDouble("hydration", 4.0); // 1.68 L, less than the 5 L vascular setpoint

        Thirst loaded = new Thirst();
        loaded.loadNBTData(legacy);

        assertEquals(1.68, loaded.getVascular(), EPS);
        assertEquals(0.0, loaded.getTissue(), EPS);
    }

    @Test
    @DisplayName("a corrupt negative compartment is clamped to zero on load")
    void corruptValuesClampToZero() {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("vascular", -3.0);
        tag.putDouble("tissue", -1.0);
        tag.putDouble("solute", -5.0);

        Thirst loaded = new Thirst();
        loaded.loadNBTData(tag);

        assertEquals(0.0, loaded.getVascular(), EPS);
        assertEquals(0.0, loaded.getTissue(), EPS);
        assertEquals(0.0, loaded.getSolute(), EPS);
    }
}
