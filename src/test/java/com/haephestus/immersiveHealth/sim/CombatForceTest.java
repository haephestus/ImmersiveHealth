package com.haephestus.immersiveHealth.sim;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link CombatForce} — the outgoing half of the musculature coupling: a trained arm lands a
 * harder hit.
 *
 * <p>The claim under test is the one {@code CombatEvents} used to get wrong by omission: strength
 * was trained on landed hits and never read back, so fighting and standing still hit identically.
 * These cases pin the two properties that matter — <b>zero strength is baseline, not penalised</b>,
 * and <b>exhaustion still halves whatever strength earned</b>.
 */
public class CombatForceTest {

    private static final double EPS = 1e-6;
    private static final float EXHAUSTED = 0.5f;

    @Test
    @DisplayName("an untrained body swings for exactly baseline")
    void zeroStrengthIsBaseline() {
        assertEquals(1.0f, CombatForce.meleeMultiplier(0.0, 0.5), EPS);
        assertEquals(10.0f, CombatForce.meleeDamage(10f, 0.0, 0.5, false, EXHAUSTED), EPS);
    }

    @Test
    @DisplayName("full strength lands the configured bonus")
    void fullStrengthLandsTheBonus() {
        assertEquals(1.5f, CombatForce.meleeMultiplier(1.0, 0.5), EPS);
        assertEquals(15.0f, CombatForce.meleeDamage(10f, 1.0, 0.5, false, EXHAUSTED), EPS);
    }

    @Test
    @DisplayName("strength scales linearly through the middle")
    void strengthScalesLinearly() {
        assertEquals(1.25f, CombatForce.meleeMultiplier(0.5, 0.5), EPS);
        assertEquals(1.2f, CombatForce.meleeMultiplier(1.0, 0.2), EPS);
    }

    @Test
    @DisplayName("strength outside 0..1 and a negative bonus are clamped, never amplified")
    void inputsAreClamped() {
        assertEquals(1.0f, CombatForce.meleeMultiplier(-3.0, 0.5), EPS);
        assertEquals(1.5f, CombatForce.meleeMultiplier(4.0, 0.5), EPS);
        assertEquals(1.0f, CombatForce.meleeMultiplier(1.0, -0.5), EPS);
    }

    @Test
    @DisplayName("no bonus configured is vanilla damage at every strength")
    void bonusZeroMeansVanilla() {
        assertEquals(1.0f, CombatForce.meleeMultiplier(1.0, 0.0), EPS);
        assertEquals(10.0f, CombatForce.meleeDamage(10f, 1.0, 0.0, false, EXHAUSTED), EPS);
    }

    @Test
    @DisplayName("exhaustion halves a strong swing, it does not cancel strength")
    void exhaustionHaltsButDoesNotCancelStrength() {
        assertEquals(7.5f, CombatForce.meleeDamage(10f, 1.0, 0.5, true, EXHAUSTED), EPS);
        // ... and an untrained exhausted body is unchanged from the shipped rule.
        assertEquals(5.0f, CombatForce.meleeDamage(10f, 0.0, 0.5, true, EXHAUSTED), EPS);
    }

    @Test
    @DisplayName("the two factors compose multiplicatively, in either reading order")
    void factorsCompose() {
        float strengthOnly = CombatForce.meleeDamage(8f, 1.0, 0.5, false, EXHAUSTED);
        float both = CombatForce.meleeDamage(8f, 1.0, 0.5, true, EXHAUSTED);
        assertEquals(strengthOnly * EXHAUSTED, both, EPS);
    }

    @Test
    @DisplayName("no path returns a negative swing")
    void resultIsNeverNegative() {
        assertTrue(CombatForce.meleeDamage(-10f, 1.0, 0.5, true, EXHAUSTED) >= 0f);
        assertTrue(CombatForce.meleeDamage(10f, 1.0, 0.5, true, -1f) >= 0f);
    }
}
