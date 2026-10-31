package com.haephestus.immersiveHealth.sim;

import com.haephestus.immersiveHealth.capabilities.Thirst;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The electrolyte half of a drink (the hydration spec's deferred slice): the load that decides
 * whether a drink's water is held or excreted.
 *
 * <p>The load-bearing property is that a drink's <em>composition</em> now reaches the water model at
 * all — until this slice every drink passed {@code solute = 0.0}, so plain water and an oral
 * rehydration solution behaved identically. These tests pin the conversion, the sugar coupling, and
 * the one behavioural difference the model exposes: osmolality is preserved by an electrolyte drink
 * and lowered by plain water.
 */
class ElectrolytesTest {

    private static final BodyVolumes.Tuning TUNING = BodyVolumes.Tuning.defaults();

    /** Grams of sugar that fully saturates the SGLT1 coupling for the sodium given. */
    private static double enoughSugar(double sodiumGrams) {
        return sodiumGrams * Electrolytes.GLUCOSE_PER_SODIUM_FOR_FULL_ABSORPTION;
    }

    // ---- the sugar coupling -----------------------------------------------------------------

    @Test
    void noSodiumAbsorbsNothingWhateverTheSugar() {
        assertEquals(0.0, Electrolytes.sodiumAbsorption(0.0, 100.0), 1e-12,
                "there is no sodium to carry, so a zero must not become a division");
        assertEquals(0.0, Electrolytes.soluteUnits(0.0, 0.0, 100.0), 1e-12);
    }

    @Test
    void absorptionStartsAtTheFloorAndSaturatesAtOne() {
        assertEquals(Electrolytes.SODIUM_BASELINE_ABSORPTION,
                Electrolytes.sodiumAbsorption(1.0, 0.0), 1e-12,
                "a sugar-free salty drink still passively absorbs a little sodium");
        assertEquals(1.0, Electrolytes.sodiumAbsorption(1.0, enoughSugar(1.0)), 1e-12,
                "enough sugar carries the whole load");
        assertEquals(1.0, Electrolytes.sodiumAbsorption(1.0, enoughSugar(1.0) * 10), 1e-12,
                "the coupling saturates; more sugar cannot absorb more than all of it");
    }

    @Test
    void sugarRaisesTheSodiumTermMonotonically() {
        double dry = Electrolytes.soluteUnits(5.0, 0.0, 0.0);
        double half = Electrolytes.soluteUnits(5.0, 0.0, enoughSugar(5.0) / 2);
        double full = Electrolytes.soluteUnits(5.0, 0.0, enoughSugar(5.0));
        assertTrue(dry < half, "some sugar must absorb more than none");
        assertTrue(half < full, "more sugar must absorb more, up to saturation");
    }

    @Test
    void potassiumContributesWithoutSugar() {
        // Potassium is not rate-limited by the sodium/glucose cotransporter, so it counts at full
        // value even in a sugar-free drink.
        assertEquals(2.0 * Electrolytes.POTASSIUM_OSMOLE_RATIO * Electrolytes.UNITS_PER_GRAM_SODIUM,
                Electrolytes.soluteUnits(0.0, 2.0, 0.0), 1e-12);
    }

    @Test
    void theConversionIsThePhysicalOneAndPinsTheScale() {
        // 10 g of sodium with enough sugar carries ~3 body-water units (the derivation in the class
        // javadoc: one unit is one litre held). This is the fact that makes the shipped drink
        // magnitudes a balance caveat rather than a bug: a 12.6 L drink would need ~42 g of sodium
        // to be isotonic, which is past the 36 g toxicity ceiling.
        assertEquals(3.0, Electrolytes.soluteUnits(10.0, 0.0, enoughSugar(10.0)), 1e-9);
    }

    @Test
    void nonFiniteAndNegativeAmountsAreTreatedAsZero() {
        assertEquals(0.0, Electrolytes.soluteUnits(-5.0, -5.0, -5.0), 1e-12,
                "a negative amount is a config typo, not a withdrawal");
        assertEquals(0.0, Electrolytes.soluteUnits(Double.NaN, 0.0, 0.0), 1e-12,
                "NaN must not poison the result");
    }

    // ---- the behavioural difference the model exposes ---------------------------------------

    /**
     * Feeds the entire gut into the body in one tick. These tests are about the <em>chemistry</em>
     * of what arrives (dilution, retention, excretion), not the pacing of the delivery — pacing is
     * pinned in {@link HydrationTest}. Driving it one-shot keeps the subject clean: same
     * {@code BodyVolumes.drink} entry point the per-tick absorption uses, without waiting ticks.
     */
    private static void absorbAll(Thirst t) {
        Hydration.tick(t, Hydration.Activity.RESTING, 0.0, TUNING, t.getGutWater());
    }

    @Test
    void plainWaterDilutesTheBody() {
        Thirst t = new Thirst();
        Hydration.drink(t, 30.0, 0.0); // 12.6 L of pure water, banked in the gut
        absorbAll(t);
        assertTrue(BodyVolumes.osmolality(t.state()) < BodyVolumes.NOMINAL_OSMOLALITY,
                "pure water has no solute, so it lowers osmolality");
    }

    @Test
    void anElectrolyteDrinkHoldsOsmolalityWherePlainWaterWouldNot() {
        Thirst plain = new Thirst();
        Thirst ors = new Thirst();
        // Water is matched by enough solute to keep osmolality at nominal: 12.6 units for the 12.6 L
        // the drink brings, which is ~42 g of sodium carried by ~336 g of sugar. Unrealistically
        // large, and that is exactly the scale caveat recorded on Electrolytes.
        Hydration.drink(plain, 30.0, 0.0);
        Hydration.drink(ors, 30.0, Hydration.unitsToLitres(30.0));
        absorbAll(plain);
        absorbAll(ors);
        assertTrue(BodyVolumes.osmolality(ors.state()) > BodyVolumes.osmolality(plain.state()),
                "the electrolyte drink must concentrate relative to plain water");
        assertEquals(BodyVolumes.NOMINAL_OSMOLALITY, BodyVolumes.osmolality(ors.state()), 1e-9,
                "a drink carrying its own solute is isotonic and does not dilute");
    }

    @Test
    void theKidneyExcretesAPlainWaterLoadAndKeepsTheIsotonicOne() {
        // A realistic single drink (~0.84 L) rather than the 12.6 L a 30-unit config entry restores.
        // At this size the compartments are not over capacity, so the only thing acting is the
        // dilution correction and the electrolyte effect is clean: plain water is dumped all the way
        // back, the isotonic drink is kept.
        double units = 2.0;
        Thirst plain = new Thirst();
        Thirst ors = new Thirst();
        Hydration.drink(plain, units, 0.0);
        Hydration.drink(ors, units, Hydration.unitsToLitres(units));
        absorbAll(plain);
        absorbAll(ors);

        for (int i = 0; i < 6_000; i++) {
            plain.setState(BodyVolumes.tick(plain.state(), 0.0, TUNING));
            ors.setState(BodyVolumes.tick(ors.state(), 0.0, TUNING));
        }
        assertEquals(BodyVolumes.NOMINAL_TOTAL, plain.getTotalWater(), 1e-6,
                "a pure water load is excreted back to nominal");
        assertTrue(ors.getTotalWater() > BodyVolumes.NOMINAL_TOTAL + 0.8,
                "the drink that carried its own solute keeps essentially all of its water");
    }

    // ---- the drink definition ---------------------------------------------------------------

    @Test
    void aPlainDrinkContributesNoSolute() {
        DrinkDefinition water = DrinkDefinition.builder("minecraft:potion")
                .hydration(30).capacity(1).purity(0).build();
        assertEquals(0.0, water.soluteUnits(), 1e-12,
                "a drink with no electrolytes is plain water and behaves as it did before");
    }

    @Test
    void aDrinksSoluteComesFromItsSodiumPotassiumAndSugar() {
        DrinkDefinition sports = DrinkDefinition.builder("modid:sports_drink")
                .hydration(10)
                .macros(0, 3.0, 0, 0)          // carbohydrate -> the sugar carrier
                .micronutrient("SODIUM", 0.5)   // grams
                .micronutrient("POTASSIUM", 0.2)
                .build();
        double expected = Electrolytes.soluteUnits(0.5, 0.2, 3.0);
        assertEquals(expected, sports.soluteUnits(), 1e-12);
        assertTrue(sports.soluteUnits() > 0.0, "electrolytes must reach the water model");
    }
}
