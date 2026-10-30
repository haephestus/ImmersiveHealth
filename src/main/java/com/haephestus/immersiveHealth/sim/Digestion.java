package com.haephestus.immersiveHealth.sim;

import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.Nutrition;
import org.jetbrains.annotations.Nullable;

/**
 * What the gut actually takes up from a meal — the one place D-063's absorption gate is applied.
 *
 * <p><b>Why this is a function rather than a line at each call site.</b> A body takes on
 * macronutrients two ways: chewing food ({@code NutritionEvents}) and drinking a configured drink
 * ({@code DrinkEffects}). A deficient body has to leak the same fraction through both, and two
 * copies of the factor computation is a bypass waiting to happen — the day one of them is missed, a
 * protein shake feeds a starving body better than bread, and the imbalance is invisible because
 * each site looks correct on its own.
 *
 * <p><b>Macronutrients only.</b> Micronutrient credit is deliberately <em>not</em> routed through
 * here. A body short of thiamin has to be able to fix that by eating thiamin; scaling the credit by
 * the deficiency would make the shortfall self-sealing, and would empty the very store the food was
 * meant to refill.
 *
 * <p>Pure, like the rest of {@code sim}: no world, no player, no Minecraft type — it takes the two
 * capabilities and the config number as arguments, so a test can run a meal through it directly.
 */
public final class Digestion {

    private Digestion() {
    }

    /**
     * Puts a meal's macronutrients into the pools through the absorption gate.
     *
     * <p>Fibre is passed through unscaled: it is not absorbed (there is no fraction of it to lose),
     * and {@link Nutrition#addNutrition} already treats it as a rolling intake rather than a pool.
     *
     * @param micros the eater's stores, or {@code null} for a body not yet attached — which takes
     *               up the whole meal, the behaviour every caller had before D-063
     * @param drag   the config balance value ({@code macroAbsorptionDrag}); 0 disables the gate
     * @return the energy in kcal that overflowed the pools, for the caller to convert to adipose
     *         (D-065). Zero when the meal fitted.
     */
    public static double absorb(Nutrition nutrition, @Nullable Micronutrients micros,
                                double protein, double carbohydrate, double fat, double fibre,
                                double drag) {
        double uptake = micros == null ? 1.0 : micros.macroAbsorptionFactor(drag);
        return nutrition.addNutrition(protein * uptake, carbohydrate * uptake, fat * uptake, fibre);
    }
}
