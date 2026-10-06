package com.haephestus.immersiveHealth.sim;

import com.haephestus.immersiveHealth.capabilities.Nutrition;

/**
 * The cost of drawing blood, as pure rules.
 *
 * <p>Kept free of Minecraft types so it is testable in plain JUnit, and separate from the item
 * that triggers it for the same reason {@code Nutrition.drainBase} is: the item is a one-line
 * adapter and the numbers live somewhere they can be tested.
 *
 * <h2>Why drawing costs anything</h2>
 * A free sample makes the whole examination loop a formality — a player presses a button and
 * receives a full readout of their own body, which is exactly the information the table exists
 * to make them work for. Blood is protein-bearing tissue, and protein is already a tracked pool,
 * so the cost is charged there rather than being invented as a new resource.
 *
 * <p>This is deliberately <b>not</b> a blood-volume model. D-023 records blood volume as
 * unmodelled, and inventing it here would mean a second, contradictory answer to "how much blood
 * does a player have" — one in this class and one wherever volume eventually lives. Charging
 * protein is the honest approximation until volume is a real feature.
 */
public final class BloodDraw {

    /** Grams of protein a single draw costs. */
    public static final double PROTEIN_COST_PER_DRAW = 1.5;

    private BloodDraw() {}

    /**
     * Charges a draw against the body.
     *
     * @return true if the draw happened, false if the player could not afford it
     */
    public static boolean draw(Nutrition nutrition) {
        if (nutrition == null) return false;
        if (nutrition.getProtein() < PROTEIN_COST_PER_DRAW) {
            // Refusing rather than draining to zero or going negative. A draw that can be taken
            // from a body with no protein left would let a malnourished player diagnose
            // themselves for free, which is the exact thing the cost exists to prevent — and it
            // would do so at the moment they can least afford it.
            return false;
        }
        nutrition.spendProteinForHealing(PROTEIN_COST_PER_DRAW);
        return true;
    }

    public static boolean canDraw(Nutrition nutrition) {
        return nutrition != null && nutrition.getProtein() >= PROTEIN_COST_PER_DRAW;
    }
}
