package com.haephestus.immersiveHealth.capabilities;

import com.haephestus.immersiveHealth.capabilities.Micronutrients.Micronutrient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * D-063, the "silent hunger" gate: a deficient body takes up less of a meal than it ate.
 *
 * <p>The gate is one pure function, so it is tested as one. What these tests are actually
 * pinning is the three claims the decision makes — it is driven by the worst store, it leaves
 * a well-fed body untouched at any setting, and it is a separate knob from symptom strength
 * (i.e. it takes its balance number as an argument rather than reading config, so muting the
 * symptoms cannot reach it).
 */
public class MicronutrientsAbsorptionTest {

    private static final double EPS = 1e-9;

    /** Empties a store outright, the way days of a diet with no source would. */
    private static void deplete(Micronutrients micro, Micronutrient n) {
        micro.spend(n, micro.get(n));
    }

    /** Leaves a store at the given fraction of its capacity. */
    private static void setFraction(Micronutrients micro, Micronutrient n, double fraction) {
        micro.spend(n, micro.get(n) - fraction * micro.getMax(n));
    }

    @Test
    @DisplayName("a well-fed body takes up the whole meal, whatever the drag is set to")
    void healthyBodyAbsorbsEverything() {
        Micronutrients whole = new Micronutrients();
        assertEquals(0.0, whole.worstDeficiency(), EPS);
        for (double drag : new double[]{0.0, 0.3, 1.0}) {
            assertEquals(1.0, whole.macroAbsorptionFactor(drag), EPS);
        }
    }

    @Test
    @DisplayName("drag 0 disables the gate even for a completely depleted body")
    void zeroDragDisablesTheGate() {
        Micronutrients empty = new Micronutrients();
        deplete(empty, Micronutrient.THIAMIN);
        assertEquals(1.0, empty.worstDeficiency(), EPS);
        assertEquals(1.0, empty.macroAbsorptionFactor(0.0), EPS);
    }

    @Test
    @DisplayName("the worst store costs the whole drag, and a partly-drained store costs its share")
    void factorFollowsWorstDeficiency() {
        Micronutrients micro = new Micronutrients();
        double drag = 0.3;

        // Halfway down the deficiency ramp: severity 0.5, so half the drag is lost.
        setFraction(micro, Micronutrient.THIAMIN, 0.1);
        assertEquals(0.5, micro.worstDeficiency(), EPS);
        assertEquals(1.0 - drag * 0.5, micro.macroAbsorptionFactor(drag), EPS);

        // Empty: the full drag.
        deplete(micro, Micronutrient.THIAMIN);
        assertEquals(1.0 - drag, micro.macroAbsorptionFactor(drag), EPS);
    }

    @Test
    @DisplayName("it is the worst store, not a curated cofactor list — any hole leaks")
    void anyStoreCanDriveTheGate() {
        Micronutrients micro = new Micronutrients();
        // Sodium is not an energy-metabolism cofactor, but a diet with no salt is still a
        // malnourished diet; the gate reads the body's worst hole rather than a named set.
        deplete(micro, Micronutrient.SODIUM);
        assertEquals(1.0 - 0.3, micro.macroAbsorptionFactor(0.3), EPS);
    }

    @Test
    @DisplayName("more drag never feeds the body better")
    void factorIsMonotonicInDrag() {
        Micronutrients micro = new Micronutrients();
        deplete(micro, Micronutrient.IRON);
        double light = micro.macroAbsorptionFactor(0.2);
        double heavy = micro.macroAbsorptionFactor(0.8);
        assertTrue(heavy < light, "a bigger drag must absorb less, not more");
        assertTrue(heavy >= 0.0, "the factor is bounded below by construction");
    }

    @Test
    @DisplayName("a meal eaten through the gate lands short — the pools refill by the factor")
    void mealLandsShortInThePools() {
        Micronutrients micro = new Micronutrients();
        deplete(micro, Micronutrient.THIAMIN);
        double uptake = micro.macroAbsorptionFactor(0.3);
        assertEquals(0.7, uptake, EPS);

        Nutrition nutrition = new Nutrition();
        nutrition.setProtein(0.0);
        nutrition.setCarbohydrate(0.0);
        nutrition.setFat(0.0);
        nutrition.addNutrition(50 * uptake, 100 * uptake, 20 * uptake, 0);

        // 70% of a 50 g / 100 g / 20 g meal.
        assertEquals(35.0, nutrition.getProtein(), EPS);
        assertEquals(70.0, nutrition.getCarbohydrate(), EPS);
        assertEquals(14.0, nutrition.getFat(), EPS);
    }

    @Test
    @DisplayName("an attached body with no deficiency is the identity, so nothing regresses")
    void fullBodyIsIdentity() {
        // The pre-D-063 call site passed the grams straight through; that is only still true
        // because a full body's factor is exactly 1.0.
        Micronutrients micro = new Micronutrients();
        double drag = 0.3;
        assertEquals(1.0, micro.macroAbsorptionFactor(drag), EPS);
    }
}
