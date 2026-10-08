package com.haephestus.immersiveHealth.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.Micronutrients.Micronutrient;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The syndrome entity's aggregation math and thresholds.
 *
 * <p>Before {@link NutritionSyndromes} existed, "malnutrition effects" was a D-038 carve-out:
 * the panel could read a deficiency, but nothing in the sim acted on it. These tests pin the
 * acting layer — maybe more importantly they pin the <em>boundaries</em>: severity is a
 * fuzzy-OR, not a sum or a max, the amplifier threshold sits at exactly 0.5 with the same
 * threshold semantics as {@link SymptomScaling}, and a nutrient that belongs to no wired
 * syndrome must not leak into one.
 */
class NutritionSyndromesTest {

    private static final double EPS = 1.0E-9;

    /** Pushes a store to an exact fraction of its pool (the constructor starts every store full). */
    private static void setFraction(Micronutrients micro, Micronutrient n, double fraction) {
        micro.set(n, fraction * micro.getMax(n));
    }

    @Test
    @DisplayName("a full body has no syndrome at all")
    void freshBodyHasNoSyndromes() {
        Micronutrients micro = new Micronutrients();
        for (NutritionSyndromes.Syndrome s : NutritionSyndromes.Syndrome.values()) {
            assertEquals(0.0, s.severity(micro), EPS, s + " must be silent on a full body");
        }
        assertEquals(0.0, NutritionSyndromes.worstSeverity(micro), EPS);
    }

    @Test
    @DisplayName("a depleted single-cause store drives its one syndrome to severity 1")
    void depletedThiaminDrivesMetabolicDepressionAlone() {
        Micronutrients micro = new Micronutrients();
        micro.set(Micronutrient.THIAMIN, 0);

        assertEquals(1.0, NutritionSyndromes.Syndrome.METABOLIC_DEPRESSION.severity(micro), EPS);
        assertEquals(1, NutritionSyndromes.Syndrome.METABOLIC_DEPRESSION.amplifier(1.0));
        // The anaemia cluster is untouched: iron, folate and B12 are all still full.
        assertEquals(0.0, NutritionSyndromes.Syndrome.ANEMIA.severity(micro), EPS);
        assertEquals(0.0, NutritionSyndromes.Syndrome.WEAKNESS.severity(micro), EPS);
    }

    @Test
    @DisplayName("anaemia is a fuzzy-OR over iron, folate and B12, not a sum and not a max")
    void anaemiaAggregatesItsThreeCauses() {
        Micronutrients micro = new Micronutrients();
        // fraction 0.1 of the pool is halfway down the deficiency ramp: severity 0.5.
        setFraction(micro, Micronutrient.IRON, 0.1);
        assertEquals(0.5, NutritionSyndromes.Syndrome.ANEMIA.severity(micro), EPS);

        // A second cause at the same severity must not sum past 1 (absurd) nor be ignored
        // (the max would keep 0.5) — the fuzzy-OR lands at 1 - (1-0.5)(1-0.5) = 0.75.
        setFraction(micro, Micronutrient.FOLATE, 0.1);
        assertEquals(0.75, NutritionSyndromes.Syndrome.ANEMIA.severity(micro), EPS);

        // All three empty is severity 1 regardless of the others.
        micro.set(Micronutrient.B12, 0);
        assertEquals(1.0, NutritionSyndromes.Syndrome.ANEMIA.severity(micro), EPS);
    }

    @Test
    @DisplayName("a store at or above the deficiency onset contributes nothing")
    void storesAboveOnsetProduceNoSeverity() {
        Micronutrients micro = new Micronutrients();
        // Exactly the onset is the inclusive boundary — deficiencySeverity is flat zero at 0.2.
        setFraction(micro, Micronutrient.IRON, 0.2);
        assertEquals(0.0, NutritionSyndromes.Syndrome.ANEMIA.severity(micro), EPS);
        setFraction(micro, Micronutrient.IRON, 0.3);
        assertEquals(0.0, NutritionSyndromes.Syndrome.ANEMIA.severity(micro), EPS);
    }

    @Test
    @DisplayName("the amplifier-1 tier needs severity 0.5, whatever produced it")
    void amplifierThresholdSitsAtHalf() {
        Micronutrients micro = new Micronutrients();
        // One cause at fraction 0.12 -> severity 0.4: a mild weakness, amplifier 0.
        setFraction(micro, Micronutrient.MAGNESIUM, 0.12);
        double mild = NutritionSyndromes.Syndrome.WEAKNESS.severity(micro);
        assertEquals(0.4, mild, EPS);
        assertEquals(0, NutritionSyndromes.Syndrome.WEAKNESS.amplifier(mild));

        // Three moderate causes (each severity 0.2) aggregate to 1 - 0.8^3 = 0.488: still
        // amplifier 0 — a body with three tired stores is not yet a body that collapses.
        setFraction(micro, Micronutrient.POTASSIUM, 0.16);
        setFraction(micro, Micronutrient.PHOSPHORUS, 0.16);
        setFraction(micro, Micronutrient.MAGNESIUM, 0.16);
        double threeModerate = NutritionSyndromes.Syndrome.WEAKNESS.severity(micro);
        assertEquals(0.488, threeModerate, EPS);
        assertEquals(0, NutritionSyndromes.Syndrome.WEAKNESS.amplifier(threeModerate));

        // Push one store down to fraction 0.1 (severity 0.5): 1 - 0.8*0.8*0.5 = 0.68 -> amplifier 1.
        setFraction(micro, Micronutrient.POTASSIUM, 0.1);
        double oneSevere = NutritionSyndromes.Syndrome.WEAKNESS.severity(micro);
        assertEquals(0.68, oneSevere, EPS);
        assertEquals(1, NutritionSyndromes.Syndrome.WEAKNESS.amplifier(oneSevere));
    }

    @Test
    @DisplayName("a depleted store that belongs to no wired syndrome raises nothing")
    void unwiredStoresDoNotLeakIntoSyndromes() {
        Micronutrients micro = new Micronutrients();
        // Calcium, zinc and iodine are display-data by design (see the class javadoc):
        // rickets, goitre and poor healing have no honest vanilla effect to borrow.
        micro.set(Micronutrient.CALCIUM, 0);
        micro.set(Micronutrient.ZINC, 0);
        micro.set(Micronutrient.IODINE, 0);

        for (NutritionSyndromes.Syndrome s : NutritionSyndromes.Syndrome.values()) {
            assertEquals(0.0, s.severity(micro), EPS, s + " must not hear calcium/zinc/iodine");
        }
        assertEquals(0.0, NutritionSyndromes.worstSeverity(micro), EPS);
    }

    @Test
    @DisplayName("worstSeverity is the loudest syndrome, not a total")
    void worstSeverityReportsTheLoudestSyndrome() {
        Micronutrients micro = new Micronutrients();
        setFraction(micro, Micronutrient.FOLATE, 0.1); // single cause -> 0.5
        setFraction(micro, Micronutrient.MAGNESIUM, 0.16); // 0.2 alone
        assertEquals(0.5, NutritionSyndromes.worstSeverity(micro), EPS);
        // The aggregation still works on the worst one when a second cause joins it.
        setFraction(micro, Micronutrient.IRON, 0.1);
        assertEquals(0.75, NutritionSyndromes.worstSeverity(micro), EPS);
        assertTrue(NutritionSyndromes.worstSeverity(micro) > 0.5);
    }
}