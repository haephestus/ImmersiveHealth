package com.haephestus.immersiveHealth.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The age curves: what a body of a given age can build, and how fast it heals.
 *
 * <p>The properties that matter are the anchors, not the exact numbers: the default age must
 * change nothing, gating must be a true switch, and the curves must be monotone on each side of the
 * peak. A drift in any of those is what would quietly penalise or reward every player, so they are
 * asserted explicitly rather than left to the curve's arithmetic.
 */
class AgeTest {

    private static final double EPS = 1.0E-9;

    /** The config default; anything asserted at this age is a claim about default behaviour. */
    private static final int DEFAULT_YEARS = 30;

    // ---- the default is a no-op ---------------------------------------------------------------

    @Test
    @DisplayName("at the default age both factors are exactly 1.0")
    void defaultAgeIsUnchanged() {
        assertEquals(1.0, Age.musculatureCeiling(DEFAULT_YEARS, true), EPS);
        assertEquals(1.0, Age.regenFactor(DEFAULT_YEARS, true), EPS);
    }

    @Test
    @DisplayName("the whole peak window is 1.0, so no default-age player is penalised")
    void peakWindowIsFlat() {
        for (int age = Age.ADULT_YEARS; age <= Age.PEAK_END_YEARS; age++) {
            assertEquals(1.0, Age.musculatureCeiling(age, true), EPS, "ceiling at " + age);
            assertEquals(1.0, Age.regenFactor(age, true), EPS, "regen at " + age);
        }
    }

    // ---- gating off is a true switch ----------------------------------------------------------

    @Test
    @DisplayName("with gating off every age reads 1.0")
    void gatingOffIgnoresAge() {
        for (int age : new int[]{0, 5, 18, 30, 40, 60, 80, 120}) {
            assertEquals(1.0, Age.musculatureCeiling(age, false), EPS, "ceiling at " + age);
            assertEquals(1.0, Age.regenFactor(age, false), EPS, "regen at " + age);
        }
    }

    // ---- the ceiling -----------------------------------------------------------------------

    @Test
    @DisplayName("a child's ceiling ramps from the child floor to a full adult's")
    void childCeilingRamps() {
        assertEquals(Age.CHILD_CEILING, Age.musculatureCeiling(0, true), EPS);
        assertEquals(Age.CHILD_CEILING, Age.musculatureCeiling(Age.MIN_YEARS, true), EPS);
        assertTrue(Age.musculatureCeiling(0, true)
                        < Age.musculatureCeiling(9, true),
                "a nine-year-old must out-develop a newborn");
        assertTrue(Age.musculatureCeiling(9, true)
                        < Age.musculatureCeiling(Age.ADULT_YEARS - 1, true),
                "a child must not out-develop an adolescent");
        assertEquals(1.0, Age.musculatureCeiling(Age.ADULT_YEARS, true), EPS);
    }

    @Test
    @DisplayName("the ceiling declines 1% a year past the peak and never falls below the floor")
    void ceilingDeclinesAndFloors() {
        assertEquals(1.0, Age.musculatureCeiling(Age.PEAK_END_YEARS, true), EPS);
        assertEquals(0.9, Age.musculatureCeiling(50, true), EPS);
        assertEquals(0.8, Age.musculatureCeiling(60, true), EPS);
        assertEquals(0.6, Age.musculatureCeiling(80, true), EPS);
        // The floor is reached exactly at the top of the range, so it is a real bound, not decoration.
        assertEquals(Age.CEILING_FLOOR, Age.musculatureCeiling(Age.MAX_YEARS, true), EPS);
        // And it holds against a config that asks for an older body than the range allows.
        assertEquals(Age.CEILING_FLOOR, Age.musculatureCeiling(1_000, true), EPS);
    }

    @Test
    @DisplayName("the ceiling is monotone non-increasing past the peak")
    void ceilingIsMonotonePastPeak() {
        double previous = Age.musculatureCeiling(Age.PEAK_END_YEARS, true);
        for (int age = Age.PEAK_END_YEARS + 1; age <= Age.MAX_YEARS; age++) {
            double current = Age.musculatureCeiling(age, true);
            assertTrue(current <= previous + EPS, "ceiling rose at " + age);
            previous = current;
        }
    }

    // ---- the regen factor ---------------------------------------------------------------------

    @Test
    @DisplayName("regen slows at half the ceiling's rate and floors higher")
    void regenDeclinesGentlyAndFloors() {
        assertEquals(1.0, Age.regenFactor(Age.PEAK_END_YEARS, true), EPS);
        assertEquals(0.95, Age.regenFactor(50, true), EPS);
        assertEquals(0.9, Age.regenFactor(60, true), EPS);
        assertEquals(0.8, Age.regenFactor(80, true), EPS);
        // Reached exactly at the top of the range, and it floors ABOVE the ceiling's floor.
        assertEquals(Age.REGEN_FLOOR, Age.regenFactor(Age.MAX_YEARS, true), EPS);
        assertEquals(Age.REGEN_FLOOR, Age.regenFactor(1_000, true), EPS);
        assertTrue(Age.REGEN_FLOOR > Age.CEILING_FLOOR, "healing must slow less than strength");
    }

    @Test
    @DisplayName("a child heals at the full rate even though it can build less muscle")
    void childRegenIsNotPenalised() {
        // The two curves answer different questions: a growing body builds less, but its tissue is
        // not slow to mend. Asserting the split keeps a future edit from tying them together.
        assertEquals(1.0, Age.regenFactor(8, true), EPS);
        assertTrue(Age.musculatureCeiling(8, true) < 1.0);
    }
}
