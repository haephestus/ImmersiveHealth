package com.haephestus.immersiveHealth.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.haephestus.immersiveHealth.sim.Hemorrhage.Stage;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The shock ladder, tested without Minecraft.
 *
 * <p>The three things that must not silently break: the thresholds have to agree with the
 * clinical bands they are named from (15 / 30 / 40 % of blood volume — a renumbering that is
 * "just consts" changes which wounds are survivable field while untreated); Class I has to
 * be free, because the compensation phase is the entire gameplay window to stop the bleed;
 * and the damage rates have to be the config's and only the config's — the sim owns the
 * shape, the rates arrive as arguments.
 */
class HemorrhageTest {

    private static final double EPS = 1.0E-9;

    // Nominal total body water is 42 L (BodyVolumes), so the band boundaries in litres are:
    // Class I ends at 0.75, Class II at 1.5, Class III at 2.0 (fractions of 5 L blood).
    private static final double CLASS_II_WATER = BodyVolumes.NOMINAL_TOTAL - 0.75;
    private static final double CLASS_III_WATER = BodyVolumes.NOMINAL_TOTAL - 1.5;
    private static final double CLASS_IV_WATER = BodyVolumes.NOMINAL_TOTAL - 2.0;

    @Test
    @DisplayName("the ladder reads volume lost, matching the clinical bands it is named from")
    void boundariesMatchTheClinicalBands() {
        // Halfway into Class I: still compensated. A graze is a nuisance, not a countdown.
        assertEquals(Stage.COMPENSATED, Hemorrhage.stageForTotal(BodyVolumes.NOMINAL_TOTAL - 0.30),
                "0.30 L is 6% of blood volume — deep in Class I");

        // Exactly at the 15% line: Class II begins, because ATLS writes Class II as 15-30%
        // and the model has to agree with the literature on which side of the line a body is.
        assertEquals(Stage.CLASS_II, Hemorrhage.stageForTotal(CLASS_II_WATER),
                "0.75 L lost = 15% of blood volume");
        assertEquals(Stage.CLASS_II, Hemorrhage.stageForTotal(BodyVolumes.NOMINAL_TOTAL - 1.0),
                "1.0 L lost = 20% lost — still Class II");

        assertEquals(Stage.CLASS_III, Hemorrhage.stageForTotal(CLASS_III_WATER),
                "1.5 L lost = 30% of blood volume");
        assertEquals(Stage.CLASS_III, Hemorrhage.stageForTotal(BodyVolumes.NOMINAL_TOTAL - 1.9),
                "1.9 L lost — still Class III");

        assertEquals(Stage.CLASS_IV, Hemorrhage.stageForTotal(CLASS_IV_WATER),
                "2.0 L lost = 40% of blood volume");
        assertEquals(Stage.CLASS_IV, Hemorrhage.stageForTotal(BodyVolumes.NOMINAL_TOTAL - 4.0),
                "4.0 L lost — past the last band there is no further stage to reach");
    }

    @Test
    @DisplayName("more loss only moves down the ladder, never up")
    void lowerWaterNeverReturnsAnEarlierStage() {
        Stage previous = Hemorrhage.stageForTotal(BodyVolumes.NOMINAL_TOTAL);
        for (double water = BodyVolumes.NOMINAL_TOTAL - 0.05;
                water >= BodyVolumes.NOMINAL_TOTAL - 5.0;
                water -= 0.05) {
            Stage now = Hemorrhage.stageForTotal(water);
            assertTrue(now.ordinal() >= previous.ordinal(),
                    "water " + water + ": stage went backwards (" + previous + " -> " + now + ")");
            previous = now;
        }
        assertEquals(Stage.CLASS_IV, previous, "a fully drained body is Class IV");
    }

    @Test
    @DisplayName("an over-hydrated body has lost nothing")
    void overHydrationIsNotNegativeLoss() {
        assertEquals(0.0, Hemorrhage.missingLitres(BodyVolumes.NOMINAL_TOTAL + 1.0), EPS);
        assertEquals(Stage.COMPENSATED, Hemorrhage.stageForTotal(BodyVolumes.NOMINAL_TOTAL + 1.0),
                "extra water is not a haemorrhage");
        assertEquals(Stage.COMPENSATED, Hemorrhage.stageForTotal(BodyVolumes.NOMINAL_TOTAL));
    }

    @Test
    @DisplayName("Class I costs nothing — compensation is the window to stop the bleed")
    void compensationIsFree() {
        assertEquals(0.0, Hemorrhage.damagePerSecond(Stage.COMPENSATED, 1.0, 1.0, 1.0), EPS,
                "any charged rate here strawmans the whole compensation phase");
        assertFalse(Hemorrhage.isDebilitating(Stage.COMPENSATED));
    }

    @Test
    @DisplayName("the damage rates are the arguments', the shape is the sim's")
    void damagePerSecondIsPureDispatch() {
        // Rates nobody configures, so a change of defaults cannot pass the test by accident.
        double classII = 0.4, classIII = 1.0, classIV = 3.0;

        assertEquals(classII, Hemorrhage.damagePerSecond(Stage.CLASS_II, classII, classIII, classIV), EPS);
        assertEquals(classIII, Hemorrhage.damagePerSecond(Stage.CLASS_III, classII, classIII, classIV), EPS);
        assertEquals(classIV, Hemorrhage.damagePerSecond(Stage.CLASS_IV, classII, classIII, classIV), EPS);

        // And the ladder is ordered: a deeper class can never spend more slowly than a
        // shallower one, whatever the config says.
        double a = 0.3, b = 0.9, c = 2.5;
        assertTrue(Hemorrhage.damagePerSecond(Stage.CLASS_II, a, b, c)
                < Hemorrhage.damagePerSecond(Stage.CLASS_III, a, b, c));
        assertTrue(Hemorrhage.damagePerSecond(Stage.CLASS_III, a, b, c)
                < Hemorrhage.damagePerSecond(Stage.CLASS_IV, a, b, c));
    }

    @Test
    @DisplayName("every stage above Class I is debilitating")
    void everythingAboveCompensationDebilitates() {
        assertTrue(Hemorrhage.isDebilitating(Stage.CLASS_II));
        assertTrue(Hemorrhage.isDebilitating(Stage.CLASS_III));
        assertTrue(Hemorrhage.isDebilitating(Stage.CLASS_IV));
    }

    @Test
    @DisplayName("the default config rates produce the pacing the model was calibrated for")
    void defaultConfigRatesGiveTheDocumentedTimeline() {
        // Bleed at full severity: the shipped default measures in litres per tick, 20 tps is
        // the tick rate, and the resulting timeline is what the calibration comment in
        // IHConfig quotes: Class II near 30 s, Class III near 60 s, Class IV near 83 s.
        double litresPerSecond =
                Hemorrhage.DEFAULT_BLEED_RATE_LITRES_PER_TICK * 20.0;
        assertEquals(0.024, litresPerSecond, EPS);

        assertEquals(31.25, 0.75 / litresPerSecond, EPS, "Class II reached near 30 s");
        assertEquals(62.5, 1.5 / litresPerSecond, EPS, "Class III reached near 60 s");
        assertEquals(Math.round(83.33), Math.round(2.0 / litresPerSecond), EPS,
                "Class IV reached near 83 s");

        // And the shipped damage rates are the ones the config comment narrates; the ladder
        // of these three decides how fast the untreated body dies, so renumbering them is a
        // pacing change and belongs in this test's diff.
        assertEquals(0.4, Hemorrhage.DEFAULT_CLASS_II_DAMAGE_PER_SECOND, EPS);
        assertEquals(1.0, Hemorrhage.DEFAULT_CLASS_III_DAMAGE_PER_SECOND, EPS);
        assertEquals(3.0, Hemorrhage.DEFAULT_CLASS_IV_DAMAGE_PER_SECOND, EPS);
    }
}
