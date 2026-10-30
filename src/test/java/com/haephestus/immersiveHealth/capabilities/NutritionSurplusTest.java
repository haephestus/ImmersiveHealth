package com.haephestus.immersiveHealth.capabilities;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The surplus that {@link Nutrition#addNutrition} hands back to the composition field (D-065).
 *
 * <p>The return value is the whole reason a body gains fat at all: a pool caps, the grams past
 * the cap used to vanish, and they are now reported as energy so the caller can convert them to
 * adipose. If this number were wrong the body would either drift upward at maintenance or fail
 * to gain while the panel kept reporting a surplus, so it is asserted against the same 4/4/9
 * factors the Energy row uses.
 */
public class NutritionSurplusTest {

    private static final double EPS = 1e-9;

    private static Nutrition body(double protein, double maxProtein,
                                  double carb, double maxCarb,
                                  double fat, double maxFat) {
        Nutrition n = new Nutrition();
        n.setMaxProtein(maxProtein);
        n.setMaxFat(maxFat);
        n.setMaxCarbohydrate(maxCarb);
        n.setProtein(protein);
        n.setCarbohydrate(carb);
        n.setFat(fat);
        return n;
    }

    @Test
    @DisplayName("an intake that fits the pools is not a surplus and stores in full")
    void fittingIntakeStoresEverything() {
        Nutrition n = body(0, 200, 0, 300, 0, 80);
        assertEquals(0.0, n.addNutrition(50, 100, 20, 10), EPS);
        assertEquals(50.0, n.getProtein(), EPS);
        assertEquals(100.0, n.getCarbohydrate(), EPS);
        assertEquals(20.0, n.getFat(), EPS);
    }

    @Test
    @DisplayName("grams past a pool's cap come back as energy rather than vanishing")
    void overflowReportsEnergy() {
        Nutrition n = body(190, 200, 0, 300, 0, 80);
        // 20 g in, 10 stored, 10 past the cap at 4 kcal/g.
        assertEquals(40.0, n.addNutrition(20, 0, 0, 0), EPS);
        assertEquals(200.0, n.getProtein(), EPS, "the pool stops at its cap");
    }

    @Test
    @DisplayName("a full body converts every excess gram by 4/4/9, the panel's own factors")
    void fullBodyScalesAllThree() {
        Nutrition n = body(200, 200, 300, 300, 80, 80);
        double surplus = n.addNutrition(10, 10, 10, 0);
        assertEquals(10 * 4 + 10 * 4 + 10 * 9, surplus, EPS);
        // Nothing fitted, so nothing moved.
        assertEquals(200.0, n.getProtein(), EPS);
        assertEquals(300.0, n.getCarbohydrate(), EPS);
        assertEquals(80.0, n.getFat(), EPS);
    }

    @Test
    @DisplayName("negative and unmeasured columns contribute nothing in either direction")
    void negativeAndNaNAreNotSurplus() {
        Nutrition n = body(100, 200, 150, 300, 40, 80);
        assertEquals(0.0, n.addNutrition(-50, Double.NaN, Double.NaN, 10), EPS);
        assertEquals(100.0, n.getProtein(), EPS, "a negative intake never removes stored mass");
    }

    @Test
    @DisplayName("the surplus reaches the composition as fat, so a full body really gains mass")
    void surplusBecomesAdipose() {
        Nutrition full = body(200, 200, 300, 300, 80, 80);
        BodyComposition composition = new BodyComposition();
        double massBefore = composition.getTotalMassKg();

        double surplus = full.addNutrition(10, 10, 10, 0);
        composition.gainAdiposeFromKcal(surplus);

        assertEquals(massBefore + surplus / BodyComposition.KCAL_PER_KG_BODY_FAT,
                composition.getTotalMassKg(), 1e-6);
    }
}
