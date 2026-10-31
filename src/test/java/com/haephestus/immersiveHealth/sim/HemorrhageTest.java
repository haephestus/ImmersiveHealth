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
 * "just consts" changes which wounds are survivable field while untreated); the ladder reads
 * the <em>vascular</em> compartment and nothing else, because keying it on total body water
 * priced ordinary thirst as Class IV hemorrhage (the D-08x death loop); and the damage rates
 * have to be the config's and only the config's — the sim owns the shape, the rates arrive
 * as arguments.
 */
class HemorrhageTest {

    private static final double EPS = 1.0E-9;

    // Blood volume is the vascular tank (VASCULAR_SETPOINT = 5.0 of the 42 L state), so the
    // band boundaries in litres of blood are: Class I ends at 0.75, Class II at 1.5, Class
    // III at 2.0 — the clinical card numbers (750 / 1500 / 2000 cc).
    private static final double BLOOD = BodyVolumes.VASCULAR_SETPOINT;
    private static final double CLASS_II_BLOOD = BLOOD - 0.75;
    private static final double CLASS_III_BLOOD = BLOOD - 1.5;
    private static final double CLASS_IV_BLOOD = BLOOD - 2.0;

    @Test
    @DisplayName("the ladder reads blood loss, matching the clinical bands it is named from")
    void boundariesMatchTheClinicalBands() {
        // Halfway into Class I: still compensated. A graze is a nuisance, not a countdown.
        assertEquals(Stage.COMPENSATED, Hemorrhage.stageForVascular(BLOOD - 0.30),
                "0.30 L is 6% of blood volume — deep in Class I");

        // Exactly at the 15% line: Class II begins, because ATLS writes Class II as 15-30%
        // and the model has to agree with the literature on which side of the line a body is.
        assertEquals(Stage.CLASS_II, Hemorrhage.stageForVascular(CLASS_II_BLOOD),
                "0.75 L lost = 15% of blood volume (CLASS_I_FRACTION marks the exit of Class I)");
        assertEquals(Stage.CLASS_II, Hemorrhage.stageForVascular(BLOOD - 1.0),
                "1.0 L lost = 20% lost — still Class II");

        assertEquals(Stage.CLASS_III, Hemorrhage.stageForVascular(CLASS_III_BLOOD),
                "1.5 L lost = 30% of blood volume (CLASS_II_FRACTION marks the exit of Class II)");
        assertEquals(Stage.CLASS_III, Hemorrhage.stageForVascular(BLOOD - 1.9),
                "1.9 L lost — still Class III");

        assertEquals(Stage.CLASS_IV, Hemorrhage.stageForVascular(CLASS_IV_BLOOD),
                "2.0 L lost = 40% of blood volume (CLASS_III_FRACTION marks the exit of Class "
                        + "III — Class IV is the critical class)");
        assertEquals(Stage.CLASS_IV, Hemorrhage.stageForVascular(BLOOD - 4.0),
                "4.0 L lost — past the last band there is no further stage to reach");
    }

    @Test
    @DisplayName("a body low on total water is NOT in hemorrhage while its plasma is intact")
    void thirstIsNotBleeding() {
        // The D-08x death loop, pinned. The 42 L tank is the thirst system's denominator:
        // a body can be several litres down on TOTAL water — dehydrated, sweating, kidney-
        // correcting — and still be nowhere on the shock ladder, because the pool the ladder
        // reads is the vascular space and it sits at its setpoint. Only a drain that
        // outpaces the tissue refill (a bleeding wound) earns the spend.
        double totalWater = BodyVolumes.NOMINAL_TOTAL - 3.0; // 3 L gone as whole-body water loss
        assertTrue(BodyVolumes.NOMINAL_TOTAL - totalWater > BLOOD * 0.40,
                "the loss must have priced Class IV under the old TOTAL-keyed read");

        assertEquals(Stage.COMPENSATED, Hemorrhage.stageForVascular(BLOOD),
                "whole-body water loss alone must never ladder shock");
        // The figure the old implementation mispriced: missingLitres keyed on TOTAL with a
        // 5 L denominator read this same 3 L deficit as 60% blood loss — Class IV.
        assertEquals(0.0, Hemorrhage.missingLitres(BLOOD), EPS,
                "a full plasma volume is not blood loss");
    }

    @Test
    @DisplayName("more loss only moves down the ladder, never up")
    void lowerBloodNeverReturnsAnEarlierStage() {
        Stage previous = Hemorrhage.stageForVascular(BLOOD);
        for (double blood = BLOOD - 0.05; blood >= BLOOD - BLOOD_VOLUME_SPAN; blood -= 0.05) {
            Stage now = Hemorrhage.stageForVascular(blood);
            assertTrue(now.ordinal() >= previous.ordinal(),
                    "blood " + blood + ": stage went backwards (" + previous + " -> " + now + ")");
            previous = now;
        }
        assertEquals(Stage.CLASS_IV, previous, "a fully drained body is Class IV");
    }

    /** The vascular pool, in litres — the sweep range the ladder can express. */
    private static final double BLOOD_VOLUME_SPAN = BodyVolumes.VASCULAR_SETPOINT;

    @Test
    @DisplayName("a distended or over-filled vascular space has lost nothing")
    void overFillIsNotNegativeLoss() {
        assertEquals(0.0, Hemorrhage.missingLitres(BLOOD + 1.0), EPS);
        assertEquals(Stage.COMPENSATED, Hemorrhage.stageForVascular(BLOOD + 1.0),
                "extra volume is not a haemorrhage");
        assertEquals(Stage.COMPENSATED, Hemorrhage.stageForVascular(BLOOD));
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
    @DisplayName("the default rate's unopposed timeline stays the calibration card the config quotes")
    void defaultConfigRatesGiveTheDocumentedTimeline() {
        // Bleed at full severity: the shipped default measures in litres per tick, 20 tps is
        // the tick rate, and the resulting timeline is what the calibration comment in
        // IHConfig quotes: Class II near 30 s, Class III near 60 s, Class IV near 83 s.
        //
        // "Unopposed" is the load-bearing word: this is the arithmetic card for a drain the
        // refill cannot contest. The shipped rate is 8x UNDER the redistribution shield, so
        // a lone default-rate wound never actually climbs — it is priced to cost the body
        // water, not blood pressure. The card governs the regime that does outrun the
        // refill (severe/multi-region wounds, anticoagulation, a dry reservoir).
        double litresPerSecond =
                Hemorrhage.DEFAULT_BLEED_RATE_LITRES_PER_TICK * 20.0;
        assertEquals(0.024, litresPerSecond, EPS);

        assertEquals(31.25, BLOOD_VOLUME_SPAN * 0.15 / litresPerSecond, EPS, "Class II reached near 30 s");
        assertEquals(62.5, BLOOD_VOLUME_SPAN * 0.30 / litresPerSecond, EPS, "Class III reached near 60 s");
        assertEquals(Math.round(83.33), Math.round(BLOOD_VOLUME_SPAN * 0.40 / litresPerSecond), EPS,
                "Class IV reached near 83 s");

        // And the shipped damage rates are the ones the config comment narrates; the ladder
        // of these three decides how fast the untreated body dies, so renumbering them is a
        // pacing change and belongs in this test's diff.
        assertEquals(0.4, Hemorrhage.DEFAULT_CLASS_II_DAMAGE_PER_SECOND, EPS);
        assertEquals(1.0, Hemorrhage.DEFAULT_CLASS_III_DAMAGE_PER_SECOND, EPS);
        assertEquals(3.0, Hemorrhage.DEFAULT_CLASS_IV_DAMAGE_PER_SECOND, EPS);
    }
}
