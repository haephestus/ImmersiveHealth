package com.haephestus.immersiveHealth.nutrition;

import org.junit.jupiter.api.Test;

import com.haephestus.immersiveHealth.nutrition.MealDeriver.Contribution;
import com.haephestus.immersiveHealth.nutrition.NutritionValues.Values;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The derivation policy (D-066/D-075), pinned: sums divide by servings, one unknown voids its
 * column, a dataless ingredient voids the meal, cooking applies the heat-retention matrix
 * (C/thiamin/folate down, vitamin A up, everything else untouched), and derived rows are marked.
 */
class MealDeriverTest {

    private static final double EPS = 1e-9;

    /** Macro-only row (everything else NOT_MODELLED), like the exotic-meat rows in the table. */
    private static Values macros(double protein, double carb, double fat) {
        return new Values(protein, carb, fat);
    }

    /** Full row for an ingredient whose whole composition is measured. */
    private static Values full(double protein, double carb, double fat, double iron,
                               double vitaminC, double sodiumMg, double fiber) {
        return new Values(protein, carb, fat, iron, Values.NOT_MODELLED, Values.NOT_MODELLED,
                Values.NOT_MODELLED, vitaminC, Values.NOT_MODELLED, Values.NOT_MODELLED,
                Values.NOT_MODELLED, Values.NOT_MODELLED, Values.NOT_MODELLED,
                Values.NOT_MODELLED, Values.NOT_MODELLED, Values.NOT_MODELLED,
                Values.NOT_MODELLED, sodiumMg, fiber, false, false);
    }

    /**
     * Row carrying the heat-labile columns by value and everything else minimal-but-modelled:
     * for pinning the per-column retention matrix, an ingredient must model all tracked
     * columns so heat scaling can be asserted on exact literals rather than on row helpers
     * chosen for a different test.
     */
    private static Values heatColumns(double folate, double thiamin, double vitaminA,
                                      double vitaminC) {
        return new Values(10, 0, 0, 1.0, folate, 0.0004, thiamin, vitaminC, vitaminA,
                Values.NOT_MODELLED, Values.NOT_MODELLED, Values.NOT_MODELLED,
                Values.NOT_MODELLED, Values.NOT_MODELLED, Values.NOT_MODELLED,
                Values.NOT_MODELLED, Values.NOT_MODELLED, 30, 0, false, false);
    }

    @Test
    void twoIngredientsSumPerServing() {
        Values meal = MealDeriver.derive(List.of(
                new Contribution(full(10, 20, 5, 1.0, 10, 100, 2), 1),
                new Contribution(full(6, 0, 12, 0.5, 0, 60, 0), 1)), 1, false);
        assertNotNull(meal);
        assertEquals(16, meal.protein(), EPS);
        assertEquals(20, meal.carbohydrate(), EPS);
        assertEquals(17, meal.fat(), EPS);
        assertEquals(1.5, meal.iron(), EPS);
        assertEquals(160, meal.sodiumMilligrams(), EPS);
        assertEquals(2, meal.fiberGrams(), EPS);
        // Deriving is not measuring: the row never claims a measurement's authority.
        assertTrue(meal.derived());
    }

    @Test
    void countsMultiplyAndServingCountDivides() {
        // A recipe that uses two eggs and yields two dumplings: each dumpling is half each.
        Values meal = MealDeriver.derive(List.of(
                new Contribution(full(10, 0, 0, 0, 0, 0, 0), 2)), 2, false);
        assertNotNull(meal);
        assertEquals(10, meal.protein(), EPS); // (10*2)/2
    }

    @Test
    void cookedOutputCostsVitaminC() {
        Values raw = MealDeriver.derive(List.of(
                new Contribution(full(0, 0, 0, 0, 10, 0, 0), 1)), 1, false);
        Values cooked = MealDeriver.derive(List.of(
                new Contribution(full(0, 0, 0, 0, 10, 0, 0), 1)), 1, true);
        assertNotNull(raw); assertNotNull(cooked);
        assertEquals(10, raw.vitaminC(), EPS);
        assertEquals(10 * MealDeriver.COOKED_VITAMIN_C_RETENTION, cooked.vitaminC(), EPS);
    }

    @Test
    void cookedOutputScalesTheWholeHeatLabileMatrix() {
        // C, thiamin and folate each scale by their own retention factor in one cooked pass.
        Values raw = MealDeriver.derive(List.of(
                new Contribution(heatColumns(0.10, 0.50, 0.30, 12), 1)), 1, false);
        Values cooked = MealDeriver.derive(List.of(
                new Contribution(heatColumns(0.10, 0.50, 0.30, 12), 1)), 1, true);
        assertNotNull(raw); assertNotNull(cooked);
        assertEquals(0.10, raw.folate(), EPS);
        assertEquals(0.10 * MealDeriver.COOKED_FOLATE_RETENTION, cooked.folate(), EPS);
        assertEquals(0.50, raw.thiamin(), EPS);
        assertEquals(0.50 * MealDeriver.COOKED_THIAMIN_RETENTION, cooked.thiamin(), EPS);
        assertEquals(12 * MealDeriver.COOKED_VITAMIN_C_RETENTION, cooked.vitaminC(), EPS);
    }

    @Test
    void cookedOutputRaisesVitaminAAvailability() {
        // Carotenoid liberation: heat makes provitamin A easier to absorb.
        Values raw = MealDeriver.derive(List.of(
                new Contribution(heatColumns(0.10, 0.50, 0.30, 0), 1)), 1, false);
        Values cooked = MealDeriver.derive(List.of(
                new Contribution(heatColumns(0.10, 0.50, 0.30, 0), 1)), 1, true);
        assertNotNull(raw); assertNotNull(cooked);
        assertEquals(0.30, raw.vitaminA(), EPS);
        assertEquals(0.30 * MealDeriver.COOKED_VITAMIN_A_AVAILABILITY, cooked.vitaminA(), EPS);
    }

    @Test
    void cookedOutputLeavesMineralsAndMacrosAlone() {
        // Minerals are scaled by NOTHING: the cooked meals in this model serve their liquid
        // (stew carries the broth), and no recipe type in the set is a discarded-leach. Macros
        // are conserved grams, not degraded content. The factor constants are asserted, not
        // literals, so retuning a factor cannot make this test lie.
        Values raw = MealDeriver.derive(List.of(
                new Contribution(heatColumns(0.10, 0.50, 0.30, 12), 1)), 1, false);
        Values cooked = MealDeriver.derive(List.of(
                new Contribution(heatColumns(0.10, 0.50, 0.30, 12), 1)), 1, true);
        assertNotNull(raw); assertNotNull(cooked);
        assertNotEquals(1.0, MealDeriver.COOKED_VITAMIN_A_AVAILABILITY);
        assertNotEquals(1.0, MealDeriver.COOKED_FOLATE_RETENTION);
        assertEquals(raw.protein(), cooked.protein(), EPS);
        assertEquals(raw.fat(), cooked.fat(), EPS);
        assertEquals(raw.iron(), cooked.iron(), EPS);
        assertEquals(raw.sodiumMilligrams(), cooked.sodiumMilligrams(), EPS);
        assertEquals(raw.b12(), cooked.b12(), EPS);
    }

    @Test
    void cookedRowWithUnknownHeatColumnsStaysUnknown() {
        // scaleIfModelled must pass NaN through UNTOUCHED as NaN — a macro-only ingredient in a
        // cooked meal is a voided micro column, not a product of NaN. This pins the contract so
        // a future refactor "simplifying" the guard into plain multiplication fails here.
        Values meal = MealDeriver.derive(List.of(
                new Contribution(macros(3, 30, 1), 1)), 1, true);
        assertNotNull(meal);
        assertTrue(Double.isNaN(meal.folate()));
        assertTrue(Double.isNaN(meal.thiamin()));
        assertTrue(Double.isNaN(meal.vitaminA()));
        assertTrue(Double.isNaN(meal.vitaminC()));
    }

    @Test
    void oneUnknownVoidsItsColumnOnly() {
        // The pasta row is macro-only, so NO micro column can be claimed — an ingredient that
        // knows its macros and not its vitamins voids every vitamin and mineral column. Macros
        // both ingredients share stay derived.
        Values meal = MealDeriver.derive(List.of(
                new Contribution(full(10, 0, 0, 2.0, 5, 40, 1), 1),
                new Contribution(macros(5, 30, 1), 1)), 1, false);
        assertNotNull(meal);
        assertTrue(Double.isNaN(meal.iron()));
        assertTrue(Double.isNaN(meal.vitaminC()));
        assertTrue(Double.isNaN(meal.sodiumMilligrams()));
        assertEquals(15, meal.protein(), EPS);
        assertEquals(30, meal.carbohydrate(), EPS);
        assertEquals(1, meal.fat(), EPS);
    }

    @Test
    void datalessIngredientVoidsTheMeal() {
        assertNull(MealDeriver.derive(List.of(
                new Contribution(full(10, 10, 10, 1, 1, 1, 1), 1),
                new Contribution(Values.NONE, 1)), 1, false));
    }

    @Test
    void emptyAndDegenerateInputsVoid() {
        assertNull(MealDeriver.derive(List.of(), 1, false));
        assertNull(MealDeriver.derive(List.of(
                new Contribution(macros(1, 1, 1), 1)), 0, false));
        assertNull(MealDeriver.derive(List.of(
                new Contribution(macros(1, 1, 1), 0)), 1, false));
    }

    @Test
    void mealWithNoMicronutrientDataStaysEmptyThere() {
        // Two macro-only ingredients: the meal derives macros, and every micro column stays
        // NOT_MODELLED rather than 0 — a meal is not a spider eye.
        Values meal = MealDeriver.derive(List.of(
                new Contribution(macros(5, 30, 1), 1),
                new Contribution(macros(5, 10, 1), 1)), 1, false);
        assertNotNull(meal);
        assertEquals(10, meal.protein(), EPS);
        assertTrue(Double.isNaN(meal.iron()));
        assertTrue(Double.isNaN(meal.vitaminC()));
        assertTrue(Double.isNaN(meal.sodiumMilligrams()));
        assertTrue(Double.isNaN(meal.fiberGrams()));
        assertFalse(meal.modelsFiber());
    }

    @Test
    void fibreEstimationPropagates() {
        Values estimated = new Values(0, 10, 0, Values.NOT_MODELLED, Values.NOT_MODELLED,
                Values.NOT_MODELLED, Values.NOT_MODELLED, Values.NOT_MODELLED,
                Values.NOT_MODELLED, Values.NOT_MODELLED, Values.NOT_MODELLED,
                Values.NOT_MODELLED, Values.NOT_MODELLED, Values.NOT_MODELLED,
                Values.NOT_MODELLED, Values.NOT_MODELLED, Values.NOT_MODELLED,
                Values.NOT_MODELLED, 2.0, true, false);
        Values meal = MealDeriver.derive(List.of(
                new Contribution(estimated, 1),
                new Contribution(full(1, 0, 0, 0, 0, 0, 0.5), 1)), 1, false);
        assertNotNull(meal);
        assertEquals(2.5, meal.fiberGrams(), EPS);
        assertTrue(meal.fiberEstimated(), "a sum resting on an estimated term stays an estimate");
    }

    @Test
    void measuredFibreStaysMeasured() {
        Values meal = MealDeriver.derive(List.of(
                new Contribution(full(1, 40, 3, 2.5, 0, 480, 2.7), 1),
                new Contribution(full(7, 1, 6, 1.8, 0, 70, 0.0), 1)), 1, false);
        assertNotNull(meal);
        assertEquals(2.7, meal.fiberGrams(), EPS);
        assertFalse(meal.fiberEstimated());
    }
}
