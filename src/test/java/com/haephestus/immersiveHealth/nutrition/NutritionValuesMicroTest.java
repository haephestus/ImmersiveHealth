package com.haephestus.immersiveHealth.nutrition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.Micronutrients.Micronutrient;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The food composition table's micronutrient half, and specifically the {@code NaN}
 * "not modelled" contract that keeps an incomplete table from becoming a gameplay fact.
 */
class NutritionValuesMicroTest {

    private static final double EPS = 1.0E-9;

    @Test
    @DisplayName("macronutrient-only rows report micronutrients as NOT modelled, not zero")
    void unmodelledFoodsAreNaN() {
        // The whole reason Values uses NaN. Cookie is measured for sodium, fibre, vitamin C and
        // vitamin A but not for iron — and the iron must stay "unknown" rather than become the
        // claim "cookies have no iron", which is both false and something a player could act on.
        NutritionValues.Values cookie = NutritionValues.byKey("minecraft:cookie");

        assertFalse(cookie.modelsIron(), "cookie iron must be unmodelled, not zero");
        assertTrue(Double.isNaN(cookie.iron()));
        assertEquals(34.0, cookie.carbohydrate(), EPS, "and its macros are still real");
    }

    @Test
    @DisplayName("modelled foods carry real micronutrient figures")
    void modelledFoodsCarryData() {
        NutritionValues.Values beef = NutritionValues.byKey("minecraft:beef");

        assertTrue(beef.modelsIron());
        assertTrue(beef.modelsB12());
        assertTrue(beef.modelsVitaminC(), "beef's zero vitamin C is a measurement, see below");
        assertTrue(beef.modelsVitaminA(), "and its zero vitamin A is a measurement too");
        assertEquals(2.6, beef.iron(), EPS);
        assertEquals(0.0026, beef.b12(), EPS, "2.6mcg of B12 expressed in mg");
        assertEquals(0.0, beef.vitaminC(), EPS, "muscle meat genuinely contains no vitamin C");
        assertEquals(0.0, beef.vitaminA(), EPS, "and no vitamin A");
        assertEquals(26.0, beef.protein(), EPS, "macros unchanged by the micronutrient columns");
    }

    @Test
    @DisplayName("SPIDER_EYE is modelled as genuinely empty, which is a different claim")
    void spiderEyeIsKnownEmpty() {
        // The one row where zero is a true statement rather than an omission. Worth a test
        // because it is the only place the two senses of zero are distinguishable.
        NutritionValues.Values eye = NutritionValues.byKey("minecraft:spider_eye");

        assertTrue(eye.modelsIron(), "spider eye's emptiness is known, not unknown");
        assertEquals(0.0, eye.iron(), EPS);
        assertEquals(0.0, eye.protein(), EPS);
    }

    @Test
    @DisplayName("credited micronutrients actually raise the store, and are capped")
    void intakeRaisesTheStore() {
        Micronutrients micro = new Micronutrients();
        NutritionValues.Values beef = NutritionValues.byKey("minecraft:beef");

        micro.add(Micronutrient.IRON, beef.iron());
        micro.add(Micronutrient.B12, beef.b12());

        assertEquals(Micronutrients.DEFAULT_MAX_IRON, micro.get(Micronutrient.IRON), EPS,
                "one serving of beef should saturate an 18mg store, which is the intent");
        assertTrue(micro.get(Micronutrient.B12) > 0, "and B12 must rise even though it is tiny");
    }

    @Test
    @DisplayName("a store can be refilled from deficiency by eating")
    void eatingRefillsADeficientStore() {
        // Without this the stores are a one-way ratchet to anaemia, which was the whole
        // defect the micronutrient columns existed to fix.
        Micronutrients micro = new Micronutrients();
        micro.set(Micronutrient.IRON, 0);
        assertTrue(micro.isDeficient(Micronutrient.IRON));

        for (int meal = 0; meal < 3; meal++) {
            NutritionValues.Values beef = NutritionValues.byKey("minecraft:beef");
            micro.add(Micronutrient.IRON, beef.iron());
        }

        assertFalse(micro.isDeficient(Micronutrient.IRON), "three meals must clear iron deficiency");
    }

    @Test
    @DisplayName("folate-rich and B12-rich foods are distinguishable")
    void foodsDifferInWhichMicronutrientTheyCarry() {
        // If every food carried the same four values there would be no reason to model them
        // separately. Beetroot is folate-heavy; salmon is B12-heavy.
        NutritionValues.Values beet = NutritionValues.byKey("minecraft:beetroot");
        NutritionValues.Values salmon = NutritionValues.byKey("minecraft:salmon");

        assertTrue(beet.folate() > salmon.folate(), "beetroot should be the folate source");
        assertTrue(salmon.b12() > beet.b12(), "salmon should be the B12 source");
    }

    @Test
    @DisplayName("vitamin C sources carry real figures and the intake actually raises the store")
    void vitaminCSourcesCarryData() {
        NutritionValues.Values melon = NutritionValues.byKey("minecraft:melon_slice");
        NutritionValues.Values apple = NutritionValues.byKey("minecraft:apple");
        NutritionValues.Values cactus = NutritionValues.byKey("minecraft:cactus");
        NutritionValues.Values baked = NutritionValues.byKey("minecraft:baked_potato");

        assertTrue(melon.modelsVitaminC());
        assertTrue(apple.modelsVitaminC());
        assertTrue(cactus.modelsVitaminC());
        assertTrue(baked.modelsVitaminC());
        assertEquals(18.0, melon.vitaminC(), EPS);
        assertEquals(4.6, apple.vitaminC(), EPS);
        assertEquals(30.0, cactus.vitaminC(), EPS, "prickly pear is the high figure in the set");
        assertEquals(10.0, baked.vitaminC(), EPS, "baking destroys about half of potato vitamin C");

        Micronutrients micro = new Micronutrients();
        micro.set(Micronutrient.VITAMIN_C, 0);
        micro.add(Micronutrient.VITAMIN_C, melon.vitaminC());
        assertEquals(18.0, micro.get(Micronutrient.VITAMIN_C), EPS,
                "one melon slice must credit its vitamin C to the store");
        assertFalse(micro.isDeficient(Micronutrient.VITAMIN_C));

        // And the pleasant consequence of graduating a water-soluble vitamin: the row that
        // previously could not be refilled from food is now refillable. Same assertion shape
        // as eatingRefillsADeficientStore, for the same reason.
        micro.set(Micronutrient.VITAMIN_C, 0);
        assertTrue(micro.isDeficient(Micronutrient.VITAMIN_C));
        for (int meal = 0; meal < 3; meal++) {
            micro.add(Micronutrient.VITAMIN_C, cactus.vitaminC());
        }
        assertFalse(micro.isDeficient(Micronutrient.VITAMIN_C),
                "three prickly pears must clear vitamin C deficiency");
    }

    @Test
    @DisplayName("a measured zero vitamin C is a different claim from an unmodelled one")
    void measuredZeroIsDifferentFromUnmodelled() {
        // This is the D-026 trap as it applies to the new column. Beef and pumpkin pie both
        // carry no vitamin C figure a player should rely on, but only beef earned its zero:
        // the composition tables record it. Pie's pumpkin is a real source and baking destroys
        // an unknown fraction, so the honest pie is NOT MODELLED, not zero.
        NutritionValues.Values beef = NutritionValues.byKey("minecraft:beef");
        NutritionValues.Values pie = NutritionValues.byKey("minecraft:pumpkin_pie");

        assertTrue(beef.modelsVitaminC(), "beef's zero is a measurement");
        assertEquals(0.0, beef.vitaminC(), EPS);
        assertFalse(pie.modelsVitaminC(), "pie's figure is unknown, not none");
        assertTrue(Double.isNaN(pie.vitaminC()));
    }

    @Test
    @DisplayName("vitamin A sources carry real figures, in mg of RAE, and intake raises the store")
    void vitaminASourcesCarryData() {
        NutritionValues.Values carrot = NutritionValues.byKey("minecraft:carrot");
        NutritionValues.Values golden = NutritionValues.byKey("minecraft:golden_carrot");
        NutritionValues.Values melon = NutritionValues.byKey("minecraft:melon_slice");
        NutritionValues.Values pie = NutritionValues.byKey("minecraft:pumpkin_pie");
        NutritionValues.Values apple = NutritionValues.byKey("minecraft:apple");

        // RAE is a conversion the table does before storing; the panel reads mg like the
        // other vitamins. Carrot is the anchor figure; golden carrot inherits it exactly
        // as it inherits sodium and fibre.
        assertTrue(carrot.modelsVitaminA());
        assertTrue(golden.modelsVitaminA());
        assertTrue(melon.modelsVitaminA());
        assertTrue(pie.modelsVitaminA(), "cooking liberates carotene — pie gets its A");
        assertEquals(0.5, carrot.vitaminA(), EPS, "835ug RAE per 100g scaled to the serving, in mg");
        assertEquals(0.5, golden.vitaminA(), EPS, "golden carrot inherits carrot");
        assertEquals(0.2, melon.vitaminA(), EPS);
        assertEquals(0.4, pie.vitaminA(), EPS);
        assertFalse(pie.modelsVitaminC(), "the same pie stays unmodelled for C — baking destroys it");
        assertFalse(apple.modelsVitaminA(), "apple's A is below the table's 0.01mg rounding, so it is NM, not zero");

        Micronutrients micro = new Micronutrients();
        micro.set(Micronutrient.VITAMIN_A, 0);
        micro.add(Micronutrient.VITAMIN_A, carrot.vitaminA());
        assertEquals(0.5, micro.get(Micronutrient.VITAMIN_A), EPS,
                "one carrot credits its vitamin A to the store, which is a fraction of a 0.9mg body");
        assertFalse(micro.isDeficient(Micronutrient.VITAMIN_A));
    }

    @Test
    @DisplayName("a measured zero vitamin A is a different claim from an unmodelled one")
    void measuredZeroVitaminAIsDifferentFromUnmodelled() {
        // Same D-026 trap as the C column, resolved the same way. Beef and white bread record
        // no A in the composition tables and earn 0.0; apple's A is real but below rounding and
        // must not be asserted as none.
        NutritionValues.Values beef = NutritionValues.byKey("minecraft:beef");
        NutritionValues.Values bread = NutritionValues.byKey("minecraft:bread");
        NutritionValues.Values apple = NutritionValues.byKey("minecraft:apple");
        NutritionValues.Values pie = NutritionValues.byKey("minecraft:pumpkin_pie");

        assertTrue(beef.modelsVitaminA(), "beef's zero is a measurement");
        assertEquals(0.0, beef.vitaminA(), EPS);
        assertEquals(0.0, bread.vitaminA(), EPS);
        assertFalse(apple.modelsVitaminA(), "apple's trace is unmodelled, not asserted zero");
        assertTrue(Double.isNaN(apple.vitaminA()));
        // And the A/C pair flips on pie: cooking destroys C but makes carotene available.
        assertTrue(pie.modelsVitaminA());
        assertFalse(pie.modelsVitaminC());
    }

    @Test
    @DisplayName("NONE carries no micronutrient claim at all")
    void noneIsUnmodelled() {
        for (NutritionValues.Values v : new NutritionValues.Values[] { NutritionValues.Values.NONE }) {
            assertFalse(v.modelsIron());
            assertFalse(v.modelsFolate());
            assertFalse(v.modelsB12());
            assertFalse(v.modelsThiamin());
            assertFalse(v.modelsVitaminC());
            assertFalse(v.modelsVitaminA());
        }
    }

    @Test
    @DisplayName("the built-in table is reachable by registry path without a Minecraft registry")
    void tableIsReachableByPath() {
        // This is the property that makes the rest of this file possible at all: the table is
        // keyed by path, so it is assertable from plain JUnit. Before the rekey, touching this
        // class from a test threw ExceptionInInitializerError on Items.
        for (String path : new String[] {
                "minecraft:beef", "minecraft:bread", "minecraft:egg",
                "minecraft:cod", "minecraft:carrot", "minecraft:spider_eye" }) {
            assertTrue(NutritionValues.byKey(path) != NutritionValues.Values.NONE,
                    path + " should be in the table");
        }
    }

    @Test
    @DisplayName("an unknown path yields NONE rather than throwing")
    void unknownPathYieldsNone() {
        assertEquals(NutritionValues.Values.NONE, NutritionValues.byKey("someothermod:mystery_meat"));
    }

    @Test
    @DisplayName("keys are case-insensitive, so a datapack override agrees with the built-in table")
    void keysAreCaseInsensitive() {
        assertEquals(NutritionValues.byKey("minecraft:beef"), NutritionValues.byKey("MINECRAFT:BEEF"));
    }

    @Test
    @DisplayName("a macro-only row still gets a tooltip, even with no micronutrient data")
    void macroOnlyRowKnowsSomething() {
        assertTrue(NutritionValues.byKey("minecraft:cookie").knowsAnything());
        // This is why knowsAnything() is not "!NONE.equals(this)": a food we have measured for
        // macros but not micronutrients is not unknown, and must not be treated as unknown.
        assertFalse(NutritionValues.Values.NONE.knowsAnything());
    }

    @Test
    @DisplayName("an item nobody has measured knows nothing at all")
    void unknownItemKnowsNothing() {
        assertFalse(NutritionValues.byKey("someothermod:mystery_stew").knowsAnything());
    }

    @Test
    @DisplayName("a partially measured food reports only what it has")
    void partialMeasurementIsHonest() {
        NutritionValues.Values half = new NutritionValues.Values(10, 20, 5);

        assertTrue(half.knowsAnything());
        assertTrue(half.modelsIron() == false);
        assertFalse(half.modelsVitaminC(), "a 3-argument row has no vitamin C claim either");
        assertFalse(half.modelsVitaminA(), "nor a vitamin A one");
        assertEquals(NutritionValues.Values.NOT_MODELLED, half.iron());
    }
}
