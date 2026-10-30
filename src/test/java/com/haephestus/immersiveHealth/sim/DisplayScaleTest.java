package com.haephestus.immersiveHealth.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The panel's 0–100 readout scale (D-030).
 *
 * <p>D-030 is a decision about <em>colour</em>: a full store must not render as the red excess bar.
 * Before this scale, {@code fraction} went straight to the readout, so every full body read 100 and
 * every full body drew red. These tests pin the three anchors the decision names and, most
 * importantly, the regression — that a row whose ceiling is 1.0 (everything except sodium) cannot
 * reach the red band no matter how full it is.
 */
class DisplayScaleTest {

    private static final double EPS = 1.0E-9;

    /** Health & Disease bands: red at or below 10, red at or above 90. */
    private static final double RED_LOW = 10.0;
    private static final double RED_HIGH = 90.0;

    // ---- the three D-030 anchors --------------------------------------------------------------

    @Test
    @DisplayName("at the safe floor the readout is 10 (top of the red low band)")
    void floorMapsToTen() {
        assertEquals(RED_LOW, DisplayScale.toReadout(0.2, 0.2, 1.0), EPS);
        assertEquals(RED_LOW, DisplayScale.toReadout(0.1, 0.1, 1.0), EPS);
    }

    @Test
    @DisplayName("at the safe ceiling the readout is 70 (full, healthy, white)")
    void ceilingMapsToSeventy() {
        assertEquals(70.0, DisplayScale.toReadout(1.0, 0.1, 1.0), EPS);
        assertEquals(70.0, DisplayScale.toReadout(0.6, 0.1, 0.6), EPS);
    }

    @Test
    @DisplayName("the default band reads 10 at the floor and 50 at the midpoint")
    void defaultBandMidpoint() {
        assertEquals(RED_LOW, DisplayScale.toReadout(0.1), EPS);
        assertEquals(50.0, DisplayScale.toReadout(0.55), EPS);
    }

    // ---- the D-030 regression -----------------------------------------------------------------

    @Test
    @DisplayName("a full store with ceiling 1.0 is NOT red (the bug D-030 fixes)")
    void fullStoreIsNotRed() {
        double readout = DisplayScale.toReadout(1.0, 0.1, 1.0);
        assertTrue(readout < RED_HIGH, "a full non-toxic store must not draw the red excess bar");
        assertEquals(70.0, readout, EPS);
    }

    @Test
    @DisplayName("only a row with a ceiling below 1.0 can reach the red high band")
    void toxicRowCanReachRed() {
        // Sodium: ceiling 0.6. A body at the ceiling still reads 70; a body saturated past it
        // ramps to 100 and does go red.
        assertEquals(70.0, DisplayScale.toReadout(0.6, 0.1, 0.6), EPS);
        assertTrue(DisplayScale.toReadout(1.0, 0.1, 0.6) >= RED_HIGH);
    }

    // ---- the empty/low end --------------------------------------------------------------------

    @Test
    @DisplayName("zero, negative, NaN and infinity all read 0")
    void emptyAndUnmeasuredReadZero() {
        assertEquals(0.0, DisplayScale.toReadout(0.0), EPS);
        assertEquals(0.0, DisplayScale.toReadout(-0.5), EPS);
        assertEquals(0.0, DisplayScale.toReadout(Double.NaN), EPS);
        assertEquals(0.0, DisplayScale.toReadout(Double.POSITIVE_INFINITY), EPS);
    }

    @Test
    @DisplayName("half the floor reads 5 — the low band is linear")
    void halfFloorReadsFive() {
        assertEquals(5.0, DisplayScale.toReadout(0.05, 0.1, 1.0), EPS);
    }

    // ---- robustness ---------------------------------------------------------------------------

    @Test
    @DisplayName("a degenerate band falls back to the defaults instead of dividing by zero")
    void degenerateBandFallsBack() {
        // ceiling <= floor would divide by zero; the row must still render a real number.
        assertEquals(10.0, DisplayScale.toReadout(0.1, 0.5, 0.5), EPS);
        assertEquals(70.0, DisplayScale.toReadout(1.0, 0.5, 0.5), EPS);
    }

    @Test
    @DisplayName("the curve is monotone increasing across the whole range")
    void monotone() {
        double previous = -1;
        for (double f = 0.0; f <= 1.0 + EPS; f += 0.01) {
            double readout = DisplayScale.toReadout(f, 0.2, 1.0);
            assertTrue(readout >= previous - EPS, "readout fell at f=" + f);
            previous = readout;
        }
    }
}
