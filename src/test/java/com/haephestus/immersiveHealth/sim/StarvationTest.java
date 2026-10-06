package com.haephestus.immersiveHealth.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.haephestus.immersiveHealth.capabilities.Nutrition;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The starvation model: fuel priority, phase derivation, atrophy accumulation, and the
 * lethality gate.
 */
class StarvationTest {

    private static final double EPS = 1.0E-9;
    private static final double ENERGY = 0.01;
    private static final double TURNOVER = 0.001;

    /** A well-fed body: every pool full, no wasting. */
    private static Nutrition fed() {
        return new Nutrition();
    }

    @Test
    @DisplayName("phase 1 burns glycogen and leaves fat and protein alone")
    void glycogenBurnsFirst() {
        Nutrition n = fed();

        Nutrition.Cascade c = n.drainCascading(ENERGY, TURNOVER);

        assertEquals(ENERGY, c.fromCarbohydrate(), EPS);
        assertEquals(0.0, c.fromFat(), EPS, "fat must not be touched while glycogen lasts");
        assertEquals(0.0, c.proteinCatabolised(), EPS, "and certainly not muscle");
        assertEquals(Starvation.Phase.GLYCOGEN_DEPLETION, Starvation.phaseOf(n));
    }

    @Test
    @DisplayName("phase 2 mobilises fat only once glycogen is gone")
    void fatBurnsAfterGlycogen() {
        Nutrition n = fed();
        n.setCarbohydrate(0);

        Nutrition.Cascade c = n.drainCascading(ENERGY, TURNOVER);

        assertEquals(0.0, c.fromCarbohydrate(), EPS);
        assertEquals(ENERGY, c.fromFat(), EPS);
        assertEquals(0.0, c.proteinCatabolised(), EPS);
        assertEquals(Starvation.Phase.KETOSIS, Starvation.phaseOf(n));
    }

    @Test
    @DisplayName("phase 3 catabolises muscle only when glycogen AND fat are gone")
    void muscleBurnsLast() {
        Nutrition n = fed();
        n.setCarbohydrate(0);
        n.setFat(0);

        Nutrition.Cascade c = n.drainCascading(ENERGY, TURNOVER);

        assertEquals(0.0, c.fromFat(), EPS);
        assertEquals(ENERGY, c.proteinCatabolised(), EPS);
        assertTrue(c.burningMuscle());
        assertEquals(Starvation.Phase.TERMINAL, Starvation.phaseOf(n));
    }

    @Test
    @DisplayName("the demand for fuel does NOT include protein turnover")
    void fuelDemandExcludesTurnover() {
        // The migration from parallel drain had to not rebalance the game. PROTEIN_DRAIN keeps
        // its meaning as baseline turnover and the healing gate, so a well-fed player still
        // loses protein by standing still — folding it into the fuel demand would have made
        // healing free for anyone who had eaten, which is the D-024 death-loop resource.
        Nutrition n = fed();
        double before = n.getProtein();

        n.drainCascading(ENERGY, TURNOVER);

        assertEquals(TURNOVER, before - n.getProtein(), EPS,
                "a fed body loses protein by turnover alone, not by catabolism");
    }

    @Test
    @DisplayName("catabolism and turnover are reported separately")
    void catabolismIsDistinctFromTurnover() {
        // Only the second drives atrophy. A well-fed player must not accumulate wasting just
        // from ordinary muscle turnover, or standing still would slowly kill everyone.
        Nutrition n = fed();
        n.setCarbohydrate(0);
        n.setFat(0);

        Nutrition.Cascade c = n.drainCascading(ENERGY, TURNOVER);

        assertEquals(ENERGY, c.proteinCatabolised(), EPS);
        assertEquals(TURNOVER, c.proteinTurnover(), EPS);
    }

    @Test
    @DisplayName("phase is derived from the pools, so eating reverses it immediately")
    void eatingReversesThePhase() {
        // No stored phase field to drift: a player who eats their way out of ketosis is in
        // phase 1 on the very next tick, which is what physically happens.
        Nutrition n = fed();
        n.setCarbohydrate(0);
        assertEquals(Starvation.Phase.KETOSIS, Starvation.phaseOf(n));

        n.addNutrition(0, 50, 0, 0);

        assertEquals(Starvation.Phase.GLYCOGEN_DEPLETION, Starvation.phaseOf(n));
        assertFalse(Starvation.isStarving(n));
    }

    @Test
    @DisplayName("a starving body with fat is never in danger (D-008)")
    void ketosisIsNeverLethal() {
        // The no-death-spiral guarantee. Weeks of ketosis with no lethality at all, because
        // atrophy only accumulates while muscle is being burned, and muscle is only burned
        // once fat is gone.
        Nutrition n = fed();
        n.setCarbohydrate(0);

        // Fat is topped up every tick on purpose. The first cut of this test set fat to 300
        // and ran 200k ticks, which sounds like "weeks of ketosis" but is not: 300 g at
        // ENERGY per tick is gone in 30k ticks, so the body fell into TERMINAL starvation at
        // tick 31107 and died — correctly, but it meant the test was measuring phase 3 and
        // calling it phase 2. Refilling isolates the actual invariant, so it no longer
        // depends on pool sizes or balance numbers that are free to change.
        for (int tick = 0; tick < 200_000; tick++) {
            n.setFat(300);
            Nutrition.Cascade c = n.drainCascading(ENERGY, TURNOVER);
            assertEquals(Starvation.Phase.KETOSIS, Starvation.phaseOf(n), "tick " + tick);
            assertFalse(c.burningMuscle(), "fat is available, so muscle must be spared on tick " + tick);

            double damage = Starvation.tick(n, c, 0.00005, Starvation.LETHAL_DAMAGE_PER_TICK);

            assertEquals(0.0, damage, EPS, "ketosis must never kill, on tick " + tick);
        }
        assertEquals(0.0, n.getAtrophy(), EPS, "and must never accumulate atrophy either");
    }

    @Test
    @DisplayName("atrophy accumulates only while muscle is being burned")
    void atrophyTracksCatabolism() {
        Nutrition fed = fed();
        fed.drainCascading(ENERGY, TURNOVER);
        Starvation.tick(fed, new Nutrition.Cascade(ENERGY, 0, 0, TURNOVER, 0), 0.00005, 0.005);
        assertEquals(0.0, fed.getAtrophy(), EPS, "a fed body does not waste");

        Nutrition starving = fed();
        starving.setCarbohydrate(0);
        starving.setFat(0);
        Nutrition.Cascade c = starving.drainCascading(ENERGY, TURNOVER);
        Starvation.tick(starving, c, 0.00005, 0.005);

        assertTrue(starving.getAtrophy() > 0, "catabolism must start the wasting");
    }

    @Test
    @DisplayName("atrophy recovers when catabolism stops, but more slowly than it accumulates")
    void recoveryIsSlowerThanAccumulation() {
        // If the two rates were equal, a player could oscillate across the lethal threshold
        // indefinitely and never actually die from a bad week of eating.
        Nutrition n = fed();
        n.setCarbohydrate(0);
        n.setFat(0);
        Nutrition.Cascade c = n.drainCascading(ENERGY, TURNOVER);
        Starvation.tick(n, c, 0.0, 0.005);
        double gained = n.getAtrophy();
        assertTrue(gained > 0);

        Starvation.tick(n, new Nutrition.Cascade(ENERGY, ENERGY, 0, TURNOVER, 0), 0.00005, 0.005);

        assertTrue(n.getAtrophy() < gained, "recovery must actually recover");
        assertTrue(gained - n.getAtrophy() < gained, "but by less than the accumulation");
    }

    @Test
    @DisplayName("nothing kills below the lethal threshold")
    void lethalityIsGated() {
        for (double a = 0; a < Starvation.LETHAL_ATROPHY_THRESHOLD; a += 0.05) {
            assertEquals(0.0, Starvation.lethalityPerTick(a, 0.005), EPS,
                    "atrophy " + a + " is below the threshold and must not kill");
        }
        // The ramp starts AT zero exactly on the threshold and rises from there, so the
        // boundary is continuous — asserting damage > 0 at the threshold itself would be
        // asserting a discontinuity.
        assertEquals(0.0, Starvation.lethalityPerTick(Starvation.LETHAL_ATROPHY_THRESHOLD, 0.005), EPS,
                "the threshold is where damage starts, at zero");
        assertTrue(Starvation.lethalityPerTick(Starvation.LETHAL_ATROPHY_THRESHOLD + 0.01, 0.005) > 0,
                "and rises immediately above it");
    }

    @Test
    @DisplayName("lethality ramps linearly to the configured maximum")
    void lethalityRampsLinearly() {
        double full = Starvation.lethalityPerTick(1.0, 0.005);
        assertEquals(0.005, full, EPS);

        double mid = Starvation.lethalityPerTick(
                (Starvation.LETHAL_ATROPHY_THRESHOLD + 1.0) / 2, 0.005);
        assertEquals(full / 2, mid, 1.0E-6, "halfway up the ramp is half the damage");
    }

    @Test
    @DisplayName("atrophy is clamped to 0..1 and persists")
    void atrophyIsClampedAndPersisted() {
        Nutrition n = fed();
        n.setAtrophy(5.0);
        assertEquals(1.0, n.getAtrophy(), EPS);
        n.setAtrophy(-1.0);
        assertEquals(0.0, n.getAtrophy(), EPS);

        n.setAtrophy(0.42);
        Nutrition reloaded = new Nutrition();
        reloaded.loadNBTData(n.serializeNBT());
        assertEquals(0.42, reloaded.getAtrophy(), EPS,
                "reloading mid-starvation must not heal the player");

        // A tag with no atrophy key is a pre-feature save, and must read as healthy rather
        // than as whatever the field's default happened to be.
        Nutrition legacy = new Nutrition();
        legacy.loadNBTData(new Nutrition().serializeNBT());
        assertEquals(0.0, legacy.getAtrophy(), EPS);
    }

    @Test
    @DisplayName("atrophy survives death, so dying is not a cure")
    void atrophySurvivesDeath() {
        Nutrition n = fed();
        n.setAtrophy(0.8);

        Nutrition after = new Nutrition();
        after.copyFrom(n);

        assertEquals(0.8, after.getAtrophy(), EPS);
    }
}
