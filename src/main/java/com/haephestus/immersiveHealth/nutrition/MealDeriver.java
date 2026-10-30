package com.haephestus.immersiveHealth.nutrition;

import java.util.List;

import com.haephestus.immersiveHealth.nutrition.NutritionValues.Values;

/**
 * Derives a nutrition row for a cooked or assembled food from the rows of its raw recipe
 * ingredients (D-075).
 *
 * <p><b>This class is pure.</b> It takes ingredient rows and numbers and returns a row; it never
 * touches the registry, tags, recipe manager or config, so the whole policy below is covered by
 * plain JUnit tests — the same discipline as the rest of {@code sim}. The runtime half — finding
 * the recipe for an item, turning {@code Ingredient}s into rows — lives in
 * {@link DerivedNutrition}, which is deliberately thin and deliberately untested.
 *
 * <h2>Policy</h2>
 * <ul>
 *   <li><b>Macros sum and divide.</b> A meal is the sum of what went into it, scaled by each
 *       ingredient's count and divided by the number of servings the recipe produces. Cooking is
 *       not given a macro retention factor: heating changes water weight, not the grams of
 *       protein, carbohydrate or fat actually present per serving.</li>
 *   <li><b>A column is derived only when every contributing ingredient models it.</b> If any
 *       contributor carries {@link NutritionValues.Values#NOT_MODELLED} for a column, that
 *       column stays NOT_MODELLED in the meal. This is the D-026 discipline applied to
 *       derivation: the sum of a lot of knowns and one unknown is not a measurement, and serving
 *       it as one would teach the player the unknown ingredient contributed nothing.</li>
 *   <li><b>An ingredient with no row at all voids the whole meal.</b> A bowl or bottle is a
 *       container and is excluded by the caller before this class runs. Anything else with no
 *       data is a real food we cannot measure — the honest result is no row for the meal, not a
 *       row built from the subset we happen to know.</li>
 *   <li><b>Cooking has a per-column heat effect.</b> When the output is heat-processed, the
 *       derived row applies the retention matrix motivated by published cooking-science
 *       literature: water-soluble, heat-labile vitamins fall — vitamin C by
 *       {@link #COOKED_VITAMIN_C_RETENTION}, thiamin by {@link #COOKED_THIAMIN_RETENTION}, folate
 *       by {@link #COOKED_FOLATE_RETENTION} — and vitamin A rises by
 *       {@link #COOKED_VITAMIN_A_AVAILABILITY}, because heat softens plant cell walls and makes
 *       carotenoids measurably easier to absorb. Heat-labile columns are the ones scaled; the
 *       matrix is deliberately NOT a re-derivation of the whole row.</li>
 *   <li><b>Minerals and macros carry no cooking factor.</b> Mineral losses come from leaching
 *       into discarded liquid, but these recipe types serve the liquid: a stew carries its
 *       broth. Macro grams are conserved under heat — water leaves, grams stay — which is
 *       exactly why measured composition tables read a cooked meat higher than its raw state on
 *       a per-serving basis; a downward "cooking factor" on macros would get real table
 *       behaviour backwards.</li>
 *   <li><b>Derived rows are marked.</b> The returned row carries {@code derived == true}, never
 *       claiming the authority of a measured or datapack row.</li>
 * </ul>
 */
public final class MealDeriver {

    /** One ingredient: what it contains per its own serving, and how many of it went in. */
    public record Contribution(NutritionValues.Values row, int count) {}

    /**
     * Vitamin C surviving heat processing, as a fraction. The measured decline in C across
     * common cooking methods is wide (boiling destroys more than baking), so the midpoint of
     * the published range stands in for a per-method model this table does not have.
     */
    public static final double COOKED_VITAMIN_C_RETENTION = 0.7;

    /**
     * Thiamin surviving heat processing. B-complex vitamins are water-soluble and heat-labile:
     * published true-retention figures for cooked food run roughly 0.6–0.9, and cooking methods
     * without an immersed liquid phase sit at the high end. The midpoint, biased high because
     * this model's cooked outputs skew bake/grill/pot rather than long boil, is kept.
     */
    public static final double COOKED_THIAMIN_RETENTION = 0.8;

    /**
     * Folate surviving heat processing. Folate is both heat-labile AND strongly water-soluble
     * (a large share of a boiled vegetable's folate ends up in the water); published loss is
     * the steepest of the tracked B vitamins, so its factor sits below thiamin's.
     */
    public static final double COOKED_FOLATE_RETENTION = 0.7;

    /**
     * Vitamin A bioavailability gained by cooking. Heat softens plant cell walls, making
     * carotenoids measurably easier to absorb (carrot, sweet potato, tomato). Applied as a
     * uniform uplift because the table's vitamin A column is RAE — it cannot distinguish
     * preformed retinol (liver, egg: cooking does not help) from provitamin carotene (cooking
     * helps a lot); a ~15% systematic over-credit for retinol sources is the accepted price of
     * carrying carotenoid liberation at all.
     */
    public static final double COOKED_VITAMIN_A_AVAILABILITY = 1.15;

    private static final double NM = NutritionValues.Values.NOT_MODELLED;

    private MealDeriver() {}

    /**
     * Derives the row for a meal, or {@code null} when derivation is voided.
     *
     * @param foods    every food ingredient the recipe consumes; containers must already be
     *                 excluded
     * @param servings how many units the recipe produces; each summed column is divided by this
     * @param cooked   true when the output is heat-processed (pot, furnace, smoker, campfire)
     */
    public static NutritionValues.Values derive(List<Contribution> foods, int servings, boolean cooked) {
        if (foods.isEmpty() || servings <= 0) return null;
        for (Contribution c : foods) {
            // A real food with no data anywhere inside a meal makes every derived number a
            // guess about its own content. Void the meal; the omission stays visible.
            if (!c.row().knowsAnything()) return null;
            if (c.count() <= 0) return null;
        }
        double protein = column(foods, servings, Values::protein);
        double carbohydrate = column(foods, servings, Values::carbohydrate);
        double fat = column(foods, servings, Values::fat);

        // Heat processing moves the water-soluble vitamins down and carotenoid-derived vitamin A
        // up; see the constant doc for the per-column story and what is deliberately NOT scaled.
        double iron = column(foods, servings, Values::iron);
        double folate = column(foods, servings, Values::folate);
        if (cooked) folate = scaleIfModelled(folate, COOKED_FOLATE_RETENTION);
        double b12 = column(foods, servings, Values::b12);
        double thiamin = column(foods, servings, Values::thiamin);
        if (cooked) thiamin = scaleIfModelled(thiamin, COOKED_THIAMIN_RETENTION);
        double vitaminC = column(foods, servings, Values::vitaminC);
        if (cooked) vitaminC = scaleIfModelled(vitaminC, COOKED_VITAMIN_C_RETENTION);
        double vitaminA = column(foods, servings, Values::vitaminA);
        if (cooked) vitaminA = scaleIfModelled(vitaminA, COOKED_VITAMIN_A_AVAILABILITY);

        return new NutritionValues.Values(
                protein, carbohydrate, fat,
                iron,
                folate,
                b12,
                thiamin,
                vitaminC,
                vitaminA,
                column(foods, servings, Values::vitaminD),
                column(foods, servings, Values::vitaminE),
                column(foods, servings, Values::magnesium),
                column(foods, servings, Values::potassium),
                column(foods, servings, Values::calcium),
                column(foods, servings, Values::phosphorus),
                column(foods, servings, Values::zinc),
                column(foods, servings, Values::iodine),
                column(foods, servings, Values::sodiumMilligrams),
                column(foods, servings, Values::fiberGrams),
                anyFiberEstimated(foods),
                true);
    }

    private static double scaleIfModelled(double value, double factor) {
        return Double.isNaN(value) ? value : value * factor;
    }

    /**
     * One column for the meal: the serving-weighted sum across contributions, or
     * {@link NutritionValues.Values#NOT_MODELLED} when any contributor does not model the
     * column — one unknown voids its column (see the class doc). Macros go through this too:
     * an estimate-only contributor (NaN macros) voids macros exactly the way it voids
     * vitamins, rather than half-deriving a row.
     */
    private static double column(List<Contribution> foods, int servings,
                                 java.util.function.ToDoubleFunction<NutritionValues.Values> col) {
        double total = 0;
        for (Contribution c : foods) {
            double value = col.applyAsDouble(c.row());
            // One unknown voids the column: see the class doc.
            if (Double.isNaN(value)) return NM;
            total += value * c.count();
        }
        return servings <= 0 ? NM : total / servings;
    }

    private static boolean anyFiberEstimated(List<Contribution> foods) {
        for (Contribution c : foods) {
            if (c.row().fiberEstimated()) return true;
        }
        return false;
    }
}
