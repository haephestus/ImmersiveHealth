package com.haephestus.immersiveHealth.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The atmosphere arithmetic, pinned.
 *
 * <p>Every config knob in the atmosphere block feeds exactly one of these functions, so these
 * tests are where the promised behaviour ("3 days healthy / 7 unhealthy", "a tank means you never
 * adapt", "shallow water is harmless") either holds or is found not to. The framework half — turning
 * the results into effects — is the event class's job and is not tested here.
 */
class RespirationModelTest {

    private static final double EPS = 1.0E-9;

    // ---- oxygen / hypoxia -------------------------------------------------------------------

    @Test
    @DisplayName("a tank tops the column up but cannot push oxygen past breathable")
    void effectiveOxygenCapsAtOne() {
        assertEquals(0.5, RespirationModel.effectiveOxygen(0.5, 0.0), EPS);
        assertEquals(1.0, RespirationModel.effectiveOxygen(0.5, 0.5), EPS);
        assertEquals(1.0, RespirationModel.effectiveOxygen(0.9, 5.0), EPS, "over-supply clamps to full");
    }

    @Test
    @DisplayName("no deficit in full air, and none once fully acclimatized")
    void deficitIsZeroWhenBreathableOrAdapted() {
        assertEquals(0.0, RespirationModel.hypoxiaDeficit(1.0, 0.0), EPS);
        assertEquals(0.0, RespirationModel.hypoxiaDeficit(0.2, 1.0), EPS, "fully adapted feels nothing");
    }

    @Test
    @DisplayName("acclimatization eases the deficit proportionally")
    void acclimatizationEasesDeficit() {
        // Half the oxygen missing, half adapted -> half the penalty remains.
        assertEquals(0.5 * 0.5, RespirationModel.hypoxiaDeficit(0.5, 0.5), EPS);
        assertEquals(0.5, RespirationModel.hypoxiaDeficit(0.5, 0.0), EPS);
    }

    // ---- inhaled toxicity -------------------------------------------------------------------

    @Test
    @DisplayName("a full seal lets no toxicity through")
    void fullFiltrationBlocksEverything() {
        assertEquals(0.0, RespirationModel.inhaledToxicity(1.0, 1.0, 1.0, 1.0), EPS);
    }

    @Test
    @DisplayName("pollution adds to the column, scaled, and the sum clamps to 1")
    void pollutionAddsToColumn() {
        assertEquals(0.5, RespirationModel.inhaledToxicity(0.5, 0.0, 1.0, 0.0), EPS);
        assertEquals(0.75, RespirationModel.inhaledToxicity(0.5, 0.25, 1.0, 0.0), EPS);
        assertEquals(1.0, RespirationModel.inhaledToxicity(0.5, 0.25, 2.0, 0.0), EPS, "0.5+0.5 clamps");
        assertEquals(1.0, RespirationModel.inhaledToxicity(1.0, 1.0, 1.0, 0.0), EPS);
    }

    @Test
    @DisplayName("the mask's cut applies to pollution as well as the column")
    void filtrationCutsTheCombinedBreath() {
        assertEquals(0.375, RespirationModel.inhaledToxicity(0.5, 0.25, 1.0, 0.5), EPS);
    }

    // ---- acclimatization --------------------------------------------------------------------

    @Test
    @DisplayName("healthy acclimatization completes in the configured days")
    void healthyAcclimatizationRateIsThreeDays() {
        double perTick = RespirationModel.acclimatizationDelta(true, false, 3.0, 7.0, 0.0);
        assertEquals(1.0 / (3.0 * RespirationModel.TICKS_PER_DAY), perTick, EPS);
        // Three days of ticks must actually reach 1.0.
        assertEquals(3.0 * RespirationModel.TICKS_PER_DAY * perTick, 1.0, EPS);
    }

    @Test
    @DisplayName("damaged lungs acclimatize at the slower rate")
    void unhealthyAcclimatizationRateIsSevenDays() {
        double perTick = RespirationModel.acclimatizationDelta(true, true, 3.0, 7.0, 0.0);
        assertEquals(1.0 / (7.0 * RespirationModel.TICKS_PER_DAY), perTick, EPS);
    }

    @Test
    @DisplayName("back in breathable air acclimatization decays by the configured rate")
    void decaysWhenNotBreathingThinAir() {
        assertEquals(-0.001, RespirationModel.acclimatizationDelta(false, false, 3.0, 7.0, 0.001), EPS);
        assertEquals(0.0, RespirationModel.acclimatizationDelta(false, false, 3.0, 7.0, 0.0), EPS,
                "a decay of 0 keeps what was earned");
    }

    // ---- nitrogen / the bends ---------------------------------------------------------------

    @Test
    @DisplayName("at or above sea level only off-gassing happens")
    void aboveSeaLevelOnlyOffGasses() {
        assertEquals(-0.0002, RespirationModel.nitrogenDelta(80, 63, 0.00002, 0.0002), EPS);
        assertEquals(-0.0002, RespirationModel.nitrogenDelta(63, 63, 0.00002, 0.0002), EPS);
    }

    @Test
    @DisplayName("shallow depth nets a loss, deep depth nets a gain — that is the harm threshold")
    void depthMustBeatTheDecay() {
        // 5 blocks down: 5*0.00002 = 0.0001 < 0.0002 decay -> still a loss.
        assertTrue(RespirationModel.nitrogenDelta(58, 63, 0.00002, 0.0002) < 0.0);
        // 60 blocks down: 60*0.00002 = 0.0012 > 0.0002 -> builds.
        assertTrue(RespirationModel.nitrogenDelta(3, 63, 0.00002, 0.0002) > 0.0);
    }

    @Test
    @DisplayName("the bends need a fast ascent AND a loaded tissue AND no episode running")
    void provokesBendsNeedsAllThree() {
        assertTrue(RespirationModel.provokesBends(0, 0.6, 0.5, 0.6, 0.5));
        assertFalse(RespirationModel.provokesBends(0, 0.4, 0.5, 0.6, 0.5), "too slow");
        assertFalse(RespirationModel.provokesBends(0, 0.6, 0.5, 0.4, 0.5), "not loaded");
        assertFalse(RespirationModel.provokesBends(100, 0.6, 0.5, 0.6, 0.5), "already bent");
    }

    // ---- effect amplifier -------------------------------------------------------------------

    @Test
    @DisplayName("amplifier scales with severity and strength, rounded, floored at 0")
    void amplifierScalesAndRounds() {
        assertEquals(0, RespirationModel.amplifier(0.1, 2, 1.0), "0.2 rounds to 0");
        assertEquals(1, RespirationModel.amplifier(0.25, 2, 1.0), "0.5 rounds up to 1");
        assertEquals(2, RespirationModel.amplifier(1.0, 2, 1.0));
        assertEquals(1, RespirationModel.amplifier(1.0, 2, 0.5), "partial strength halves it");
        assertEquals(0, RespirationModel.amplifier(1.0, 2, 0.0), "zero strength is nothing");
        assertEquals(0, RespirationModel.amplifier(1.0, 0, 1.0), "a max amplifier of 0 means no effect");
    }
}
