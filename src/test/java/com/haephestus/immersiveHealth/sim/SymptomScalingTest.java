package com.haephestus.immersiveHealth.sim;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Pins the strength-threshold rule.
 *
 * <p>The point of these tests is to make the <em>limitation</em> executable rather than a comment
 * nobody reads. It is tempting to "fix" {@link SymptomScaling#applies} into something that looks
 * smoother, and then silently break the promise that 0.0 disables symptoms without disabling
 * hydration.
 */
class SymptomScalingTest {

    /** 0 is the documented way to turn symptoms off, so it must gate everything. */
    @Test
    void zeroDisablesEveryAmplitude() {
        assertFalse(SymptomScaling.applies(0.0, 0));
        assertFalse(SymptomScaling.applies(0.0, 1));
        assertFalse(SymptomScaling.applies(0.0, 2));
    }

    /** Full strength is the originally balanced ladder — nothing may be dropped. */
    @Test
    void oneKeepsTheWholeLadder() {
        assertTrue(SymptomScaling.applies(1.0, 0));
        assertTrue(SymptomScaling.applies(1.0, 1));
    }

    /**
     * Any positive strength keeps the mild tier. This is the case that makes the slider useful
     * rather than an on/off switch: a player who wants to tone down severity still gets a
     * warning at DRY_THROAT.
     */
    @Test
    void anyPositiveStrengthKeepsAmplitudeZero() {
        for (double s : new double[]{0.01, 0.25, 0.5, 0.999}) {
            assertTrue(SymptomScaling.applies(s, 0), "amplitude 0 dropped at strength " + s);
        }
    }

    /** Below full strength the escalated amplitude is lost — this is the documented trade-off. */
    @Test
    void partialStrengthDropsEscalatedAmplitude() {
        assertFalse(SymptomScaling.applies(0.99, 1));
        assertFalse(SymptomScaling.applies(0.5, 1));
        assertFalse(SymptomScaling.applies(0.5, 2));
    }

    /**
     * Negative strength is not reachable from config (the spec range is 0..1) but clamping it to
     * "off" is the only safe reading if a config file is hand-edited into something invalid.
     */
    @Test
    void negativeStrengthFailsClosed() {
        assertFalse(SymptomScaling.applies(-0.5, 0));
        assertFalse(SymptomScaling.applies(-0.5, 1));
    }

    /** The two sliders multiply, so either one at zero removes the queasiness. */
    @Test
    void nauseaIsTheProductOfBothSliders() {
        assertTrue(SymptomScaling.nausea(1.0, 1.0) == 1.0);
        assertTrue(SymptomScaling.nausea(0.5, 1.0) == 0.5);
        assertTrue(SymptomScaling.nausea(1.0, 0.0) == 0.0);
        assertTrue(SymptomScaling.nausea(0.5, 0.5) == 0.25);
    }

    /**
     * Nausea can be silenced without silencing the ladder — this is the specific case the second
     * slider exists for, and it is the one most likely to be broken by someone "simplifying" the
     * two multipliers into one.
     */
    @Test
    void zeroNauseaKeepsTheRestOfTheLadder() {
        double nausea = SymptomScaling.nausea(1.0, 0.0);
        double ladder = 1.0;
        assertFalse(SymptomScaling.applies(nausea, 0));   // no queasiness
        assertTrue(SymptomScaling.applies(ladder, 1));    // weakness escalation still there
        assertTrue(SymptomScaling.applies(ladder, 0));    // hunger still there
    }
}