package com.haephestus.immersiveHealth.sim;

import com.haephestus.immersiveHealth.capabilities.Thirst;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The two-pool water model (D-050). These assertions are mostly about the
 * <em>separation</em> between the pools, because that separation is the part that is easy
 * to get wrong: two numbers that each refill on a timer would pass every individual test
 * here and still be a rest-curable "thirst" wearing two hats. The load-bearing properties:
 * rest moves neither pool, only drinking fills the fast pool, only percolation moves water
 * into the reservoir, and symptoms are deficit tempered by pool relief.
 */
class HydrationTest {

    private static final double BASE_DRAIN = 0.0025;
    private static final Hydration.PercolationTuning PERC = Hydration.PercolationTuning.defaults();

    private static Thirst full() {
        return new Thirst(); // starts with a full reservoir and an empty fast pool
    }

    private static Thirst at(double hydration, double pool) {
        Thirst t = new Thirst();
        t.setHydration(hydration);
        t.setThirst(pool);
        return t;
    }

    /** Runs {@code ticks} ticks of {@code activity} and returns the resulting state. */
    private static Thirst run(Thirst t, Hydration.Activity activity, int ticks) {
        return run(t, activity, ticks, BASE_DRAIN);
    }

    /**
     * Runs {@code ticks} ticks with an explicit reservoir drain, so a test can hold the
     * reservoir still and observe the pool alone. Pass 0 to freeze it.
     */
    private static Thirst run(Thirst t, Hydration.Activity activity, int ticks,
                              double hydrationDrain) {
        for (int i = 0; i < ticks; i++) {
            Hydration.tick(t, activity, hydrationDrain, PERC);
        }
        return t;
    }

    // ---- rest moves neither pool ------------------------------------------------------------

    @Test
    void restNeverRefillsTheFastPool() {
        // The D-050 headline. The old model's drive relaxed downward at rest, so standing
        // still cured thirst without drinking. The fast pool is a physical store, not a
        // signal: only drinking fills it.
        Thirst t = at(100, 0);
        run(t, Hydration.Activity.RESTING, 20 * 60 * 20, 0);
        assertEquals(0.0, t.getThirst(), 1e-9,
                "rest must not create water in transit; only drinking does");
    }

    @Test
    void restNeverRefillsTheReservoir() {
        Thirst t = at(50, 0);
        run(t, Hydration.Activity.RESTING, 20 * 60 * 20, 0);
        assertEquals(50.0, t.getHydration(), 1e-9,
                "rest must not refill total body water; only percolation from a drink does");
    }

    // ---- two pools --------------------------------------------------------------------------

    @Test
    void drinkFillsTheFastPoolWithoutTouchingTheReservoir() {
        Thirst t = at(50, 0);
        Hydration.drink(t, 8);
        assertEquals(50.0, t.getHydration(), 1e-9,
                "immediately after a drink the water is in transit, not in the body yet");
        assertEquals(8.0, t.getThirst(), 1e-9);
    }

    @Test
    void drinkIsClampedToTheSmallPoolAndNeverSpillsIntoTheReservoir() {
        Thirst t = full();
        Hydration.drink(t, 1000);
        assertEquals(t.getMaxThirst(), t.getThirst(), 1e-9,
                "overflow is wasted, never pushed straight into hydration");
        assertEquals(t.getMaxHydration(), t.getHydration(), 1e-9);
    }

    @Test
    void percolationMovesThePoolIntoTheReservoirOverTime() {
        Thirst t = at(50, 20);
        run(t, Hydration.Activity.RESTING, 400, 0); // drain frozen: only percolation can move water
        assertTrue(t.getHydration() > 50.0, "pool water must reach the reservoir");
        assertTrue(t.getThirst() < 20.0, "the pool must be emptier than it was");
        assertEquals(50.0 + (20.0 - t.getThirst()), t.getHydration(), 1e-9,
                "percolation is a transfer: with room in the reservoir nothing is created or lost");
    }

    @Test
    void percolationStopsWhenTheReservoirIsFullButThePoolDrainsAnyway() {
        // A full tank cannot absorb more, but the pool must still fall — otherwise a
        // full-hydration player who drinks pins the pool at maximum forever: relief stuck
        // on, drinking endlessly wasted. The excess is excreted.
        Thirst t = full();
        t.setThirst(20);
        run(t, Hydration.Activity.RESTING, 200, 0);
        assertEquals(t.getMaxHydration(), t.getHydration(), 1e-9,
                "a full tank cannot absorb more water");
        assertTrue(t.getThirst() < 20.0,
                "the pool must still drain when there is no room");
    }

    // ---- homeostatic reservoir --------------------------------------------------------------

    @Test
    void theReservoirDefendsItselfAsItEmpties() {
        double drainFull = Hydration.hydrationDrain(1.0, Hydration.Activity.SPRINTING, BASE_DRAIN);
        double drainHalf = Hydration.hydrationDrain(0.5, Hydration.Activity.SPRINTING, BASE_DRAIN);
        double drainEmpty = Hydration.hydrationDrain(0.0, Hydration.Activity.SPRINTING, BASE_DRAIN);
        assertTrue(drainHalf < drainFull,
                "a drier body sweats less (ADH), so drain must fall with the fraction");
        assertTrue(drainEmpty < drainHalf, "the bleed must keep slowing as the body empties");
        assertEquals(0.0, drainEmpty, 1e-9);
    }

    @Test
    void activityCostsTheReservoirMoreThanResting() {
        assertTrue(Hydration.hydrationDrain(1.0, Hydration.Activity.PARKOUR, BASE_DRAIN)
                        > Hydration.hydrationDrain(1.0, Hydration.Activity.SPRINTING, BASE_DRAIN),
                "parkour should out-cost a plain sprint");
        assertTrue(Hydration.hydrationDrain(1.0, Hydration.Activity.SPRINTING, BASE_DRAIN)
                        > Hydration.hydrationDrain(1.0, Hydration.Activity.RESTING, BASE_DRAIN),
                "moving should cost more than standing still");
    }

    @Test
    void theDesignsNamedActivitiesAreAllMoreExpensiveThanWalking() {
        for (Hydration.Activity a : new Hydration.Activity[]{
                Hydration.Activity.JUMPING, Hydration.Activity.SPRINTING,
                Hydration.Activity.FIGHTING, Hydration.Activity.PARKOUR}) {
            assertTrue(a.multiplier > Hydration.Activity.WALKING.multiplier,
                    a + " should cost more than a walk");
        }
    }

    @Test
    void activityClassificationPrefersTheMostSpecificReading() {
        assertEquals(Hydration.Activity.FIGHTING,
                Hydration.Activity.of(true, true, true, true));
        assertEquals(Hydration.Activity.PARKOUR,
                Hydration.Activity.of(false, true, true, true));
        assertEquals(Hydration.Activity.SPRINTING,
                Hydration.Activity.of(false, false, true, true));
        assertEquals(Hydration.Activity.WALKING,
                Hydration.Activity.of(false, false, false, true));
        assertEquals(Hydration.Activity.RESTING,
                Hydration.Activity.of(false, false, false, false));
    }

    // ---- the drive and symptoms -------------------------------------------------------------

    @Test
    void theDriveRisesWithTheDeficit() {
        assertTrue(Hydration.driveFraction(0.0, 0.0) < Hydration.driveFraction(0.5, 0.0));
        assertTrue(Hydration.driveFraction(0.5, 0.0) < Hydration.driveFraction(1.0, 0.0));
    }

    @Test
    void theFastPoolTempersTheDrive() {
        double parched = Hydration.driveFraction(0.9, 0.0);
        double relieved = Hydration.driveFraction(0.9, 1.0);
        assertTrue(relieved < parched,
                "a full pool must ease the symptom even though the deficit persists");
        assertEquals(0.45, relieved, 1e-9,
                "RELIEF_TEMPER 0.5: a full pool halves the drive, it does not zero it");
    }

    @Test
    void aFullPoolCannotFullyCureTheDrive() {
        assertTrue(Hydration.driveFraction(1.0, 1.0) > 0.0,
                "relief is not a cure: a full pool at an empty reservoir must still read unwell");
        assertEquals(0.5, Hydration.driveFraction(1.0, 1.0), 1e-9);
    }

    @Test
    void symptomsAreTemperedByThePool() {
        assertEquals(Hydration.Symptom.EXHAUSTED, Hydration.symptomOf(1.0, 0.0));
        assertNotEquals(Hydration.Symptom.EXHAUSTED, Hydration.symptomOf(1.0, 1.0));
    }

    @Test
    void symptomsNeverComeFromThePoolAlone() {
        // An empty pool is not a symptom; a full pool is not a symptom. The pool only ever
        // tempers. If the pool alone could cause symptoms the tiers would be two bars with
        // nothing between them.
        for (double pool = 0.0; pool <= 1.0; pool += 0.05) {
            assertEquals(Hydration.Symptom.NONE, Hydration.symptomOf(0.0, pool),
                    "a full reservoir must not produce a symptom at any pool level");
        }
    }

    @Test
    void theLadderIsMonotonicInDeficitAtEveryPoolLevel() {
        for (double pool = 0.0; pool <= 1.0; pool += 0.25) {
            Hydration.Symptom previous = Hydration.Symptom.NONE;
            for (double d = 0.0; d <= 1.0; d += 0.01) {
                Hydration.Symptom current = Hydration.symptomOf(d, pool);
                assertTrue(current.ordinal() >= previous.ordinal(),
                        "symptoms must never improve as the reservoir empties (deficit " + d
                                + ", pool " + pool + ")");
                previous = current;
            }
        }
    }

    @Test
    void aFullWellHydratedPlayerHasNoSymptoms() {
        assertEquals(Hydration.Symptom.NONE, Hydration.symptomOf(0.0, 0.0));
    }

    // ---- drinking + percolation together ----------------------------------------------------

    @Test
    void drinkThenPercolateRehydratesOverTime() {
        Thirst t = at(50, 0);
        Hydration.drink(t, 20); // a big drink: pool to max
        double afterDrink = t.getHydration();
        run(t, Hydration.Activity.RESTING, 400, 0);
        assertTrue(t.getHydration() > afterDrink,
                "the drink must reach the reservoir after a few seconds");
        assertTrue(t.getThirst() < 20.0, "the pool drains as it delivers");
    }

    // ---- the tick ---------------------------------------------------------------------------

    @Test
    void aDrainedPlayerReportsTheWorstSymptom() {
        Thirst t = at(0, 0);
        assertEquals(Hydration.Symptom.EXHAUSTED,
                Hydration.tick(t, Hydration.Activity.RESTING, 0, PERC));
    }

    @Test
    void eachPoolRespectsItsOwnBoundsAcrossALongRun() {
        Thirst t = at(0.01, 0.01);
        run(t, Hydration.Activity.PARKOUR, 60_000);
        assertTrue(t.getHydration() >= 0.0 && t.getHydration() <= t.getMaxHydration());
        assertTrue(t.getThirst() >= 0.0 && t.getThirst() <= t.getMaxThirst());
    }

    @Test
    void percolationTuningRejectsNonsenseRates() {
        assertThrows(IllegalArgumentException.class, () -> new Hydration.PercolationTuning(0.0));
        assertThrows(IllegalArgumentException.class, () -> new Hydration.PercolationTuning(1.5));
    }
}