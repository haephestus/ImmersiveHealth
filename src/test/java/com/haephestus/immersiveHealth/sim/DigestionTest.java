package com.haephestus.immersiveHealth.sim;

import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.Micronutrients.Micronutrient;
import com.haephestus.immersiveHealth.capabilities.Nutrition;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link Digestion#absorb} — the single gate every macronutrient intake passes through (D-063).
 *
 * <p>This is the seam both intake paths share, so it is where the "a deficit leaks the meal" claim
 * has to hold, independently of which path called it.
 */
public class DigestionTest {

    private static final double EPS = 1e-9;
    private static final double DRAG = 0.3;

    private static Micronutrients depleted() {
        Micronutrients micro = new Micronutrients();
        micro.spend(Micronutrient.THIAMIN, micro.get(Micronutrient.THIAMIN));
        return micro;
    }

    @Test
    @DisplayName("a body with no stores attached takes up the whole meal")
    void absentStoresAreWholeMeal() {
        Nutrition nutrition = new Nutrition();
        nutrition.setProtein(0);
        nutrition.setCarbohydrate(0);
        nutrition.setFat(0);
        Digestion.absorb(nutrition, null, 50, 100, 20, 10, DRAG);
        assertEquals(50.0, nutrition.getProtein(), EPS);
        assertEquals(100.0, nutrition.getCarbohydrate(), EPS);
        assertEquals(20.0, nutrition.getFat(), EPS);
    }

    @Test
    @DisplayName("a depleted body takes up the meal less the drag, fibre excepted")
    void depletedBodyLeaksTheDrag() {
        Nutrition nutrition = new Nutrition();
        nutrition.setProtein(0);
        nutrition.setCarbohydrate(0);
        nutrition.setFat(0);
        Digestion.absorb(nutrition, depleted(), 50, 100, 20, 10, DRAG);
        assertEquals(35.0, nutrition.getProtein(), EPS);
        assertEquals(70.0, nutrition.getCarbohydrate(), EPS);
        assertEquals(14.0, nutrition.getFat(), EPS);
        // Fibre is not absorbed, so there is no fraction of it to lose.
        assertTrue(nutrition.getFibreGramsPerDay() > 0);
    }

    @Test
    @DisplayName("an overflowing meal reports energy on the grams that actually landed")
    void overflowUsesTheUptakenGrams() {
        // A body at the fat cap: 10 g offered, only the uptaken fraction can overflow.
        Nutrition nutrition = new Nutrition();
        nutrition.setFat(nutrition.getMaxFat());

        double healthy = Digestion.absorb(nutrition, new Micronutrients(), 0, 0, 10, 0, DRAG);
        assertEquals(10 * 9, healthy, EPS);

        double leaky = Digestion.absorb(nutrition, depleted(), 0, 0, 10, 0, DRAG);
        assertEquals(10 * (1 - DRAG) * 9, leaky, EPS);
    }
}
