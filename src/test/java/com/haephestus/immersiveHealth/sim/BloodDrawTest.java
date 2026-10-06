package com.haephestus.immersiveHealth.sim;

import com.haephestus.immersiveHealth.capabilities.Nutrition;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The draw cost, which is the only thing stopping the examination loop being a formality.
 */
class BloodDrawTest {

    private Nutrition nutrition;

    @BeforeEach
    void setUp() {
        nutrition = new Nutrition();
        nutrition.setProtein(50.0);
    }

    @Test
    @DisplayName("a draw charges exactly one draw's worth of protein")
    void chargesExactlyTheCost() {
        assertTrue(BloodDraw.draw(nutrition));
        assertEquals(50.0 - BloodDraw.PROTEIN_COST_PER_DRAW, nutrition.getProtein(), 1e-9);
    }

    @Test
    @DisplayName("a draw at exactly the cost succeeds, not off-by-one below it")
    void exactCostSucceeds() {
        nutrition.setProtein(BloodDraw.PROTEIN_COST_PER_DRAW);
        assertTrue(BloodDraw.draw(nutrition));
        assertEquals(0.0, nutrition.getProtein(), 1e-9);
    }

    @Test
    @DisplayName("one gram short of the cost is refused")
    void belowCostRefused() {
        nutrition.setProtein(BloodDraw.PROTEIN_COST_PER_DRAW - 0.001);
        assertFalse(BloodDraw.draw(nutrition));
    }

    @Test
    @DisplayName("a refused draw leaves protein untouched")
    void refusedDrawDoesNotPartiallySpend() {
        // Nutrition.spendProteinForHealing clamps and spends whatever is there, so it would
        // happily take 1.4g from a pool that cannot cover 1.5g. The affordability guard in
        // sim.BloodDraw is the only thing preventing a half-price scan.
        nutrition.setProtein(0.4);
        assertFalse(BloodDraw.draw(nutrition));
        assertEquals(0.4, nutrition.getProtein(), 1e-9);
    }

    @Test
    @DisplayName("a draw cannot be taken from an empty pool")
    void emptyPoolRefused() {
        nutrition.setProtein(0.0);
        assertFalse(BloodDraw.draw(nutrition));
    }

    @Test
    @DisplayName("canDraw agrees with draw")
    void canDrawAgreesWithDraw() {
        nutrition.setProtein(BloodDraw.PROTEIN_COST_PER_DRAW);
        assertTrue(BloodDraw.canDraw(nutrition));
        assertEquals(BloodDraw.canDraw(nutrition), BloodDraw.draw(nutrition));
    }

    @Test
    @DisplayName("a missing capability is refused, not charged or crashed on")
    void nullRefused() {
        assertFalse(BloodDraw.canDraw(null));
        assertFalse(BloodDraw.draw(null));
    }

    @Test
    @DisplayName("a draw does not touch carbohydrate or fat")
    void drawIsProteinOnly() {
        nutrition.setCarbohydrate(50.0);
        nutrition.setFat(50.0);
        BloodDraw.draw(nutrition);
        assertEquals(50.0, nutrition.getCarbohydrate(), 1e-9);
        assertEquals(50.0, nutrition.getFat(), 1e-9);
    }
}
