package com.haephestus.immersiveHealth.nutrition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.Micronutrients.Micronutrient;
import com.haephestus.immersiveHealth.capabilities.Nutrition;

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
    @DisplayName("food sodium is credited, in grams — the store's own unit (D-031)")
    void foodSodiumIsCreditedInGrams() {
        // The regression this pins: sodium was the one store with no food source at all, so it
        // only ever fell and a normal diet guaranteed hyponatraemia. The table publishes
        // milligrams, the store holds grams, and sodiumGrams() is the single conversion — so the
        // intake path must credit that figure and must not divide by 1000 a second time.
        NutritionValues.Values cookie = NutritionValues.byKey("minecraft:cookie");
        assertTrue(cookie.modelsSodium(), "cookie sodium is a measurement, so it must be modelled");
        assertEquals(290.0, cookie.sodiumMilligrams(), EPS);
        assertEquals(0.29, cookie.sodiumGrams(), EPS, "mg column divided by 1000, once");

        Micronutrients micro = new Micronutrients();
        micro.set(Micronutrient.SODIUM, 0);

        micro.add(Micronutrient.SODIUM, cookie.sodiumGrams());

        assertEquals(0.29, micro.get(Micronutrient.SODIUM), EPS,
                "one cookie's sodium must land in the store, not be rounded away");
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
    @DisplayName("vitamin D sources are fatty fish and crediting it raises the store")
    void vitaminDSourcesCarryData() {
        NutritionValues.Values salmon = NutritionValues.byKey("minecraft:salmon");
        NutritionValues.Values cooked = NutritionValues.byKey("minecraft:cooked_salmon");
        NutritionValues.Values beef = NutritionValues.byKey("minecraft:beef");

        // Salmon is the one real food D in the vanilla set — 0.01 mg at this serving, the only
        // figure that survives the table's rounding. Everything else stays NM: a real-world
        // food-D dose is a rounding-theory footnote next to daylight (D-041).
        assertTrue(salmon.modelsVitaminD());
        assertEquals(0.01, salmon.vitaminD(), EPS);
        assertEquals(0.01, cooked.vitaminD(), EPS, "cooking does not destroy D");
        assertFalse(beef.modelsVitaminD(), "beef's D is unmodelled, not asserted zero");

        Micronutrients micro = new Micronutrients();
        micro.set(Micronutrient.VITAMIN_D, 0);
        micro.add(Micronutrient.VITAMIN_D, salmon.vitaminD());
        assertEquals(0.01, micro.get(Micronutrient.VITAMIN_D), EPS,
                "one salmon credits its vitamin D to the store — a fraction of the 0.015 mg body");
        assertFalse(micro.isDeficient(Micronutrient.VITAMIN_D));
    }

    @Test
    @DisplayName("vitamin E sources are the flagged berries, and crediting it raises the store")
    void vitaminESourcesCarryData() {
        NutritionValues.Values sweet = NutritionValues.byKey("minecraft:sweet_berries");
        NutritionValues.Values glow = NutritionValues.byKey("minecraft:glow_berries");
        NutritionValues.Values wheat = NutritionValues.byKey("minecraft:wheat");

        // The D-041 flag: sweet berries carry E (0.6 mg — a blueberry-class serving), glow
        // berries inherit them exactly as they inherit C, sodium and fibre, and that is the
        // whole of E in the vanilla table. Wheat and everything else is deliberately NM, so a
        // diet without berries reads deficient in E by design.
        assertTrue(sweet.modelsVitaminE());
        assertEquals(0.6, sweet.vitaminE(), EPS);
        assertEquals(0.6, glow.vitaminE(), EPS, "glow berries are the berry stand-in");
        assertFalse(wheat.modelsVitaminE(), "wheat's E is unmodelled, not asserted zero");

        Micronutrients micro = new Micronutrients();
        micro.set(Micronutrient.VITAMIN_E, 0);
        micro.add(Micronutrient.VITAMIN_E, sweet.vitaminE());
        assertEquals(0.6, micro.get(Micronutrient.VITAMIN_E), EPS,
                "one berry serving credits its vitamin E to the store — fraction of the 15 mg body");
        assertTrue(micro.isDeficient(Micronutrient.VITAMIN_E),
                "0.6 of 15 mg is 4% of the body: one serving cannot fix E, which is the flagged berries-only reality (D-041)");
    }

    @Test
    @DisplayName("D and E cover only the flagged rows, never a fabricated zero")
    void vitaminDAndECoverageIsFlagged() {
        // D lives on the two fatty-fish rows and E on the two berry rows. Every other row must
        // be structurally quiet about both: the D-026 trap would be a table that asserts 0.0
        // vitamin D for wheat or 0.0 vitamin E for apple when nobody measured them.
        for (String path : new String[] {
                "minecraft:beef", "minecraft:egg", "minecraft:bread", "minecraft:wheat",
                "minecraft:potato", "minecraft:carrot", "minecraft:apple", "minecraft:melon_slice",
                "minecraft:cactus", "minecraft:spider_eye", "minecraft:cooked_chicken" }) {
            NutritionValues.Values v = NutritionValues.byKey(path);
            assertFalse(v.modelsVitaminD(), path + " should be vitamin D NM, not zero");
            assertFalse(v.modelsVitaminE(), path + " should be vitamin E NM, not zero");
        }
        NutritionValues.Values salmon = NutritionValues.byKey("minecraft:salmon");
        assertFalse(salmon.modelsVitaminE(), "even the D source is E NM");
        NutritionValues.Values berries = NutritionValues.byKey("minecraft:sweet_berries");
        assertFalse(berries.modelsVitaminD(), "and even the E source is D NM");
    }

    @Test
    @DisplayName("the six graduated minerals carry published figures with iodine flagged")
    void mineralSourcesCarryData() {
        // D-042: magnesium, potassium, calcium, phosphorus and zinc are published figures on
        // the graduated rows; iodine only on sea fish and egg. The D-026 trap applies to iodine
        // hardest: asserting 0.0 for wheat would claim terrestrial iodine was measured.
        NutritionValues.Values wheat = NutritionValues.byKey("minecraft:wheat");
        assertTrue(wheat.modelsMagnesium());
        assertEquals(126, wheat.magnesium(), EPS);
        assertTrue(wheat.modelsPotassium());
        assertEquals(405, wheat.potassium(), EPS);
        assertTrue(wheat.modelsZinc());
        assertEquals(2.6, wheat.zinc(), EPS);
        assertFalse(wheat.modelsIodine(), "wheat's iodine is a soil story, not a measured zero");

        NutritionValues.Values potato = NutritionValues.byKey("minecraft:potato");
        assertEquals(421, potato.potassium(), EPS, "potato's 421 mg potassium is the set's high point");
        assertFalse(potato.modelsIodine());

        NutritionValues.Values egg = NutritionValues.byKey("minecraft:egg");
        assertEquals(56, egg.calcium(), EPS);
        assertEquals(1.3, egg.zinc(), EPS);
        assertTrue(egg.modelsIodine(), "egg is a flagged iodine source");
        assertEquals(0.02, egg.iodine(), EPS);

        NutritionValues.Values beef = NutritionValues.byKey("minecraft:beef");
        assertEquals(21, beef.magnesium(), EPS);
        assertEquals(318, beef.potassium(), EPS);
        assertEquals(194, beef.phosphorus(), EPS);
        assertFalse(beef.modelsIodine(), "beef carries no iodine figure");

        NutritionValues.Values cod = NutritionValues.byKey("minecraft:cod");
        assertTrue(cod.modelsIodine());
        assertEquals(0.1, cod.iodine(), EPS);
        NutritionValues.Values salmon = NutritionValues.byKey("minecraft:salmon");
        assertEquals(0.03, salmon.iodine(), EPS, "salmon is the smaller sea-fish iodine figure");

        NutritionValues.Values cookedBeef = NutritionValues.byKey("minecraft:cooked_beef");
        assertEquals(7.0, cookedBeef.zinc(), EPS, "cooked beef is the zinc source");
    }

    @Test
    @DisplayName("mineral stores respond to food: zinc, magnesium and phosphorus clear; K/Ca flag, and so does a fish-free iodine")
    void mineralsClearAndIodineFlags() {
        // Same discipline as the D/E tests: empty the store, credit one serving of the
        // strongest vanilla source, then read. Cooked beef clears zinc (7/11 mg), wheat clears
        // magnesium (126/400), beef clears phosphorus (194/700). Potassium and calcium are the
        // hard minerals — one potato is 12% of the 3400 mg RDA, one egg 6% of the 1000 mg RDA —
        // so they stay at or below onset, which is the honest reading, not a bug.
        Micronutrients micro = new Micronutrients();
        micro.set(Micronutrient.ZINC, 0);
        micro.set(Micronutrient.MAGNESIUM, 0);
        micro.set(Micronutrient.POTASSIUM, 0);
        micro.set(Micronutrient.CALCIUM, 0);
        micro.set(Micronutrient.PHOSPHORUS, 0);
        micro.set(Micronutrient.IODINE, 0);
        micro.add(Micronutrient.ZINC, NutritionValues.byKey("minecraft:cooked_beef").zinc());
        micro.add(Micronutrient.MAGNESIUM, NutritionValues.byKey("minecraft:wheat").magnesium());
        micro.add(Micronutrient.POTASSIUM, NutritionValues.byKey("minecraft:potato").potassium());
        micro.add(Micronutrient.CALCIUM, NutritionValues.byKey("minecraft:egg").calcium());
        micro.add(Micronutrient.PHOSPHORUS, NutritionValues.byKey("minecraft:beef").phosphorus());
        micro.add(Micronutrient.IODINE, NutritionValues.byKey("minecraft:cod").iodine());
        assertFalse(micro.isDeficient(Micronutrient.ZINC), "cooked beef's 7 mg clears zinc");
        assertFalse(micro.isDeficient(Micronutrient.MAGNESIUM), "wheat's 126 mg clears magnesium");
        assertFalse(micro.isDeficient(Micronutrient.PHOSPHORUS), "beef's 194 mg clears phosphorus");
        assertTrue(micro.deficiencySeverity(Micronutrient.POTASSIUM) > 0.0,
                "one potato is 12% of the 3400 mg RDA — potassium sits below onset, not yet flagged");
        assertTrue(micro.isDeficient(Micronutrient.CALCIUM),
                "one egg is 6% of the 1000 mg RDA — calcium is the hard mineral, datapack dairy awaits");
        assertFalse(micro.isDeficient(Micronutrient.IODINE), "cod's 0.1 mg clears iodine");

        // Potassium flags below 10% of the store, and the ramp starts at 20%: one potato is
        // 12.4% (below onset, not diseased), one apple is 3.1% (diseased).
        Micronutrients potassiumPoor = new Micronutrients();
        potassiumPoor.set(Micronutrient.POTASSIUM, 0);
        potassiumPoor.add(Micronutrient.POTASSIUM, NutritionValues.byKey("minecraft:apple").potassium());
        assertTrue(potassiumPoor.isDeficient(Micronutrient.POTASSIUM),
                "one apple is 3% of the potassium RDA — potassium deficiency flags");

        // Iodine is the flagged column: a fish-free vanilla diet credits nothing — every
        // terrestrial row is iodine NM, so add() is never reached — and the store flags.
        // Egg alone stays below onset without flagging, which is the honest in-between.
        Micronutrients eggOnly = new Micronutrients();
        eggOnly.set(Micronutrient.IODINE, 0);
        eggOnly.add(Micronutrient.IODINE, NutritionValues.byKey("minecraft:egg").iodine());
        assertTrue(eggOnly.deficiencySeverity(Micronutrient.IODINE) > 0.0,
                "egg alone is 13% of the iodine RDA — below onset, not yet flagged");
        Micronutrients fishless = new Micronutrients();
        fishless.set(Micronutrient.IODINE, 0);
        assertTrue(fishless.isDeficient(Micronutrient.IODINE),
                "a fish-free, egg-free vanilla diet has no iodine source to credit, and must flag");
    }

    @Test
    @DisplayName("iodine covers only the sea-fish and egg rows, never a fabricated zero")
    void iodineCoverageIsFlagged() {
        // The D-042 iodine flag mirrors D-041's E flag: the column asserts a figure only where
        // one was measured. Cod and cooked cod 0.1, salmon and cooked salmon 0.03, egg 0.02 —
        // and every other row stays structurally quiet.
        for (String path : new String[] {
                "minecraft:beef", "minecraft:porkchop", "minecraft:mutton",
                "minecraft:bread", "minecraft:wheat", "minecraft:potato",
                "minecraft:carrot", "minecraft:apple", "minecraft:cactus",
                "minecraft:sweet_berries", "minecraft:spider_eye", "minecraft:cooked_chicken" }) {
            NutritionValues.Values v = NutritionValues.byKey(path);
            assertFalse(v.modelsIodine(), path + " should be iodine NM, not zero");
        }
        assertTrue(NutritionValues.byKey("minecraft:cod").modelsIodine());
        assertTrue(NutritionValues.byKey("minecraft:cooked_cod").modelsIodine());
        assertTrue(NutritionValues.byKey("minecraft:salmon").modelsIodine());
        assertTrue(NutritionValues.byKey("minecraft:cooked_salmon").modelsIodine());
        assertTrue(NutritionValues.byKey("minecraft:egg").modelsIodine());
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
            assertFalse(v.modelsVitaminD());
            assertFalse(v.modelsVitaminE());
            assertFalse(v.modelsMagnesium(), "NONE carries no mineral claim");
            assertFalse(v.modelsPotassium());
            assertFalse(v.modelsCalcium());
            assertFalse(v.modelsPhosphorus());
            assertFalse(v.modelsZinc());
            assertFalse(v.modelsIodine());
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
        assertFalse(half.modelsVitaminD(), "nor a vitamin D one");
        assertFalse(half.modelsVitaminE(), "nor a vitamin E one");
        assertFalse(half.modelsMagnesium(), "nor a mineral one");
        assertFalse(half.modelsPotassium());
        assertFalse(half.modelsCalcium());
        assertFalse(half.modelsPhosphorus());
        assertFalse(half.modelsZinc(), "nor an iodine one — the 3-argument row claims macros only");
        assertFalse(half.modelsIodine());
        assertEquals(NutritionValues.Values.NOT_MODELLED, half.iron());
    }

    @Test
    @DisplayName("an unmodelled fibre column adds nothing and does not poison the average (D-026)")
    void unmodelledFibreDoesNotPoisonTheIntakeAverage() {
        // Sugar is the sharp case: 100 g of carbohydrate and no fibre row at all, so its Values
        // carries fiberGrams = NaN. addNutrition used to forward that straight into
        // FibreIntake.intake, where Math.max(0, NaN) is NaN — so one sugar meal left the rolling
        // average NaN permanently, because every later operation on NaN returns NaN and
        // tickFibre decays NaN back to NaN. D-026 says an unmodelled column contributes nothing;
        // that contract now holds per column, since a row can be modelled for macros and
        // unmodelled for fibre. The measured macronutrient must still be credited.
        NutritionValues.Values sugar = NutritionValues.byKey("minecraft:sugar");
        assertFalse(sugar.modelsFiber(), "sugar's fibre is unmodelled, not measured as zero");
        assertTrue(Double.isNaN(sugar.fiberGrams()));

        Nutrition n = new Nutrition();
        n.setCarbohydrate(0.0); // a fresh body is full, so drain it to observe crediting at all
        n.addNutrition(sugar.protein(), sugar.carbohydrate(), sugar.fat(), sugar.fiberGrams());

        assertFalse(Double.isNaN(n.getFibreGramsPerDay()), "the average must stay a real number");
        assertEquals(0.0, n.getFibreGramsPerDay(), EPS, "an unmodelled column adds nothing");
        assertEquals(100.0, n.getCarbohydrate(), EPS, "while the measured macro is still credited");
    }

    @Test
    @DisplayName("a measured fibre column still raises the average")
    void measuredFibreStillRaisesTheAverage() {
        // The guard must skip only NaN, never a genuine measurement — including a genuine 0.0,
        // which is the D-026 distinction the fibre column exists to make.
        NutritionValues.Values wheat = NutritionValues.byKey("minecraft:wheat");
        assertTrue(wheat.modelsFiber(), "wheat's 6 g fibre is a measurement");

        Nutrition n = new Nutrition();
        n.addNutrition(wheat.protein(), wheat.carbohydrate(), wheat.fat(), wheat.fiberGrams());

        assertTrue(n.getFibreGramsPerDay() > 0.0, "6 g of wheat fibre must move the average off zero");
    }

    @Test
    @DisplayName("a table-less food with only an estimated fibre column still credits that one column")
    void estimatedFibreCreditsWithNoMacrosAtAll() {
        // The property the widened intake gate relies on. detectIntake used to require a macro > 0,
        // so a food with no table row at all — macros NaN, fibre an estimate from its tag (D-032) —
        // was skipped before addNutrition was even called, which is why the doctrine's headline
        // case, "foods with no table row", could never fire. With an all-NaN macro triple the guard
        // must credit nothing for those three columns and still land the one modelled column.
        Nutrition n = new Nutrition();
        n.setProtein(0.0);
        n.setCarbohydrate(0.0);
        n.setFat(0.0);

        n.addNutrition(Double.NaN, Double.NaN, Double.NaN, 2.0);

        assertEquals(0.0, n.getProtein(), EPS, "an unmodelled macro column adds nothing");
        assertEquals(0.0, n.getCarbohydrate(), EPS);
        assertEquals(0.0, n.getFat(), EPS);
        assertTrue(n.getFibreGramsPerDay() > 0.0, "the one modelled column must still land");
    }
}
