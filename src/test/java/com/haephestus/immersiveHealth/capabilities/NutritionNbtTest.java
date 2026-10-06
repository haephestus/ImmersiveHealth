package com.haephestus.immersiveHealth.capabilities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.CompoundTag;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Nutrition persistence and transfer, tested without Minecraft.
 *
 * <p>{@link Injury} got these tests because its NBT was caught breaking saves (D-013).
 * {@code Nutrition} is the same shape of state — a player-owned capability with numbers
 * that must survive a reload — and had no coverage at all, so the same class of bug would
 * have shipped silently.
 */
class NutritionNbtTest {

    private static final double EPS = 1.0E-9;

    private static void assertSamePools(Nutrition expected, Nutrition actual) {
        assertEquals(expected.getProtein(), actual.getProtein(), EPS, "protein");
        assertEquals(expected.getCarbohydrate(), actual.getCarbohydrate(), EPS, "carbohydrate");
        assertEquals(expected.getFat(), actual.getFat(), EPS, "fat");
        assertEquals(expected.getMaxProtein(), actual.getMaxProtein(), EPS, "maxProtein");
        assertEquals(expected.getMaxCarbohydrate(), actual.getMaxCarbohydrate(), EPS, "maxCarbohydrate");
        assertEquals(expected.getMaxFat(), actual.getMaxFat(), EPS, "maxFat");
    }

    @Test
    @DisplayName("a well-fed player round-trips")
    void roundTripsAFullNutrientStore() {
        Nutrition n = new Nutrition();
        assertSamePools(n, roundTrip(n));
    }

    @Test
    @DisplayName("a starved player round-trips, which is the case that matters")
    void roundTripsADepletedNutrientStore() {
        // The interesting case is not the defaults, it is a body that has been played down.
        // A save path that only works when values are at their maximum hides clamps.
        Nutrition n = new Nutrition();
        n.setProtein(0.37);
        n.setCarbohydrate(0.0);
        n.setFat(19.5);

        assertSamePools(n, roundTrip(n));
    }

    @Test
    @DisplayName("custom pool depths round-trip, not just the defaults")
    void roundTripsConfiguredPoolDepths() {
        Nutrition n = new Nutrition();
        n.setMaxProtein(500.0);
        n.setMaxCarbohydrate(0.0);
        n.setMaxFat(12.5);
        n.setProtein(499.5);
        n.setCarbohydrate(0.0);
        n.setFat(12.5);

        assertSamePools(n, roundTrip(n));
    }

    @Test
    @DisplayName("an empty tag loads as a full store, not an empty one")
    void emptyTagFallsBackToFull() {
        // Fresh world, or a tag from an older version. Loading as zero would read as a
        // body on the verge of starvation that can never heal itself — a D-008 dead end
        // created purely by a missing tag.
        Nutrition loaded = new Nutrition();
        loaded.setProtein(3.0);
        loaded.loadNBTData(new CompoundTag());

        assertEquals(Nutrition.DEFAULT_MAX_PROTEIN, loaded.getProtein(), EPS);
        assertEquals(Nutrition.DEFAULT_MAX_CARBOHYDRATE, loaded.getCarbohydrate(), EPS);
        assertEquals(Nutrition.DEFAULT_MAX_FAT, loaded.getFat(), EPS);
    }

    @Test
    @DisplayName("a partial tag fills the missing pools rather than zeroing them")
    void partialTagFillsMissingPools() {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("protein", 42.0);

        Nutrition loaded = new Nutrition();
        loaded.loadNBTData(tag);

        assertEquals(42.0, loaded.getProtein(), EPS, "the stored value survives");
        assertEquals(Nutrition.DEFAULT_MAX_CARBOHYDRATE, loaded.getCarbohydrate(), EPS);
        assertEquals(Nutrition.DEFAULT_MAX_FAT, loaded.getFat(), EPS);
    }

    @Test
    @DisplayName("loading clamps to the pool depth declared in the same tag")
    void loadingClampsToTheStoredMaximum() {
        // A hand-edited or corrupted save can carry a value above its own maximum. More
        // importantly, the balance pass lowers pool depths, and any save written before it
        // lands above the new max — so load MUST go through the clamping setters. It used
        // to assign the fields directly, which silently accepted the overage.
        CompoundTag tag = new CompoundTag();
        tag.putDouble("maxProtein", 50.0);
        tag.putDouble("protein", 500.0);

        Nutrition loaded = new Nutrition();
        loaded.loadNBTData(tag);

        assertEquals(50.0, loaded.getMaxProtein(), EPS);
        assertEquals(50.0, loaded.getProtein(), EPS, "protein cannot exceed its own pool");
    }

    @Test
    @DisplayName("the intake cursor is transient and never written to disk")
    void theIntakeCursorIsNotPersisted() {
        // It is an event-detection cursor, not physiology. Persisting it would suppress
        // the first meal after a reload whenever the saved food level happened to match
        // the current one, which is a silent "my food did nothing" bug.
        Nutrition n = new Nutrition();
        n.setProtein(10.0);
        n.setLastFoodLevel(17);

        CompoundTag tag = new CompoundTag();
        n.saveNBTData(tag);

        assertFalse(tag.contains("lastFoodLevel"),
                "a transient cursor must not reach disk: " + tag);
        assertEquals(17, n.getLastFoodLevel(), "but it survives in memory");

        Nutrition loaded = new Nutrition();
        loaded.loadNBTData(tag);
        assertEquals(-1, loaded.getLastFoodLevel(),
                "and a freshly loaded body re-observes instead of crediting a phantom meal");
    }

    @Test
    @DisplayName("copyFrom carries the pools but not the cursor")
    void copyFromCarriesPoolsNotTheCursor() {
        Nutrition old = new Nutrition();
        old.setMaxProtein(80.0);
        old.setProtein(12.0);
        old.setCarbohydrate(0.0);
        old.setFat(200.0);
        old.setLastFoodLevel(17);

        Nutrition fresh = new Nutrition();
        fresh.copyFrom(old);

        assertEquals(80.0, fresh.getMaxProtein(), EPS);
        assertEquals(12.0, fresh.getProtein(), EPS);
        assertEquals(0.0, fresh.getCarbohydrate(), EPS);
        assertEquals(200.0, fresh.getFat(), EPS);
        assertEquals(-1, fresh.getLastFoodLevel(),
                "an event cursor means nothing on a different player object, and carrying "
                        + "it over would swallow the first meal after respawn");
    }

    @Test
    @DisplayName("the three pools and their capacities never go negative")
    void poolsAndCapacitiesAreFlooredAtZero() {
        Nutrition n = new Nutrition();
        n.setProtein(-5.0);
        n.setCarbohydrate(-5.0);
        n.setFat(-5.0);
        n.setMaxProtein(-1.0);
        n.setMaxCarbohydrate(-1.0);
        n.setMaxFat(-1.0);

        assertTrue(n.getProtein() >= 0 && n.getCarbohydrate() >= 0 && n.getFat() >= 0, "values");
        assertTrue(n.getMaxProtein() >= 0 && n.getMaxCarbohydrate() >= 0 && n.getMaxFat() >= 0,
                "capacities");
    }

    @Test
    @DisplayName("shrinking a pool clamps what is already in it")
    void shrinkingAPoolClampsTheContents() {
        // The config path: NutritionProvider applies maxProtein at attach time with
        // setMaxProtein. If that did not clamp, an online player joining after a balance
        // change would hold more protein than the pool allows.
        Nutrition n = new Nutrition();
        n.setMaxProtein(120.0);
        n.setProtein(100.0);
        n.setMaxProtein(30.0);

        assertEquals(30.0, n.getMaxProtein(), EPS);
        assertEquals(30.0, n.getProtein(), EPS);
    }

    @Test
    @DisplayName("drains floor at zero and reject a negative rate")
    void drainsFloorAtZero() {
        Nutrition n = new Nutrition();
        n.setProtein(0.001);
        n.setCarbohydrate(0.001);
        n.setFat(0.001);

        // Drain far more than is in the pool: a tick's worth is 1.5e-4, which would leave
        // the 0.001 mostly intact and test nothing about the floor.
        n.drainBase(1.0, 1.0, 1.0);

        assertEquals(0.0, n.getProtein(), EPS, "a pool never goes negative");
        assertEquals(0.0, n.getCarbohydrate(), EPS);
        assertEquals(0.0, n.getFat(), EPS);

        n.drainBase(-1.0, -1.0, -1.0);
        assertEquals(0.0, n.getProtein(), EPS, "and a negative config rate does not refill it");
    }

    private static Nutrition roundTrip(Nutrition original) {
        CompoundTag tag = new CompoundTag();
        original.saveNBTData(tag);
        Nutrition loaded = new Nutrition();
        loaded.loadNBTData(tag);
        return loaded;
    }
}