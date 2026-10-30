package com.haephestus.immersiveHealth.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Pins the drink config DSL.
 *
 * <p>The failure cases here matter more than the happy ones: this string format is hand-edited by
 * pack authors in a file with no schema checking, so the difference between "rejects this and
 * tells you why" and "silently does nothing" is the difference between a five-second fix and a
 * bug report.
 */
class DrinkParserTest {

    @Test
    void parsesAMinimalEntry() {
        DrinkDefinition d = DrinkParser.parseOne("minecraft:water_bottle;hydration=30");
        assertEquals("minecraft:water_bottle", d.itemId);
        assertEquals(30.0, d.hydration);
        // Defaults that matter: one drink, and not clean. A drink that omitted purity must NOT
        // be silently treated as purified, or adding a line to a config quietly removes illness.
        assertEquals(1, d.capacity);
        assertEquals(0.0, d.purity);
        assertFalse(d.isClean());
    }

    @Test
    void parsesEveryMacroAndMicro() {
        DrinkDefinition d = DrinkParser.parseOne(
                "modid:brew;hydration=12;thirst=0.4;purity=1.0;"
                        + "protein=1.2;carbs=3.4;fat=0.5;fibre=0.9;"
                        + "iron=2.0;folate=0.1;b12=0.002;thiamin=0.3;vitamin_c=5.0;vitamin_a=0.7;vitamin_d=0.015;vitamin_e=2.0"
                        + ";magnesium=21.0;potassium=318.0;calcium=12.0;phosphorus=194.0;zinc=4.5;iodine=0.1;sodium=0.2");
        assertEquals(1.2, d.protein);
        assertEquals(3.4, d.carbohydrate);
        assertEquals(0.5, d.fat);
        assertEquals(0.9, d.fibre);
        assertEquals(2.0, d.micronutrients.get("IRON"));
        assertEquals(0.002, d.micronutrients.get("B12"));
        assertEquals(0.2, d.micronutrients.get("SODIUM"));
        assertEquals(5.0, d.micronutrients.get("VITAMIN_C"),
                "a drink can carry vitamin C (the milk bucket's future sibling)");
        assertEquals(0.7, d.micronutrients.get("VITAMIN_A"),
                "and vitamin A, which a carrot-juice pack can now express in mg RAE");
        assertEquals(0.015, d.micronutrients.get("VITAMIN_D"),
                "vitamin D rides the same milligram model as the other vitamins");
        assertEquals(2.0, d.micronutrients.get("VITAMIN_E"),
                "vitamin E graduated in D-041");
        assertEquals(0.1, d.micronutrients.get("IODINE"),
                "the six minerals graduated in D-042");
        assertEquals(21.0, d.micronutrients.get("MAGNESIUM"));
        assertEquals(318.0, d.micronutrients.get("POTASSIUM"));
        assertEquals(12.0, d.micronutrients.get("CALCIUM"));
        assertEquals(194.0, d.micronutrients.get("PHOSPHORUS"));
        assertEquals(4.5, d.micronutrients.get("ZINC"));
        assertTrue(d.isClean());
    }

    /** capacity>1 is what marks a stack as a container rather than a one-shot consumable. */
    @Test
    void containerIsOptIn() {
        assertFalse(DrinkParser.parseOne("a:b;hydration=1").isContainer());
        assertFalse(DrinkParser.parseOne("a:b;hydration=1;capacity=1").isContainer());
        assertTrue(DrinkParser.parseOne("a:b;hydration=1;capacity=2").isContainer());
        assertTrue(DrinkParser.parseOne("a:b;hydration=1;capacity=12").isContainer());
    }

    /**
     * A misspelled key must be loud. Accepting {@code hydrtion=30} and ignoring it produces a
     * config that looks applied and a game where it is not.
     */
    @Test
    void unknownKeyIsRejected() {
        var ex = org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> DrinkParser.parseOne("a:b;hydrtion=30"));
        assertTrue(ex.getMessage().contains("hydrtion"), ex.getMessage());
    }

    /** A bare item name would resolve to the minecraft namespace and possibly not be intended. */
    @Test
    void bareItemNameIsRejected() {
        var ex = org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class, () -> DrinkParser.parseOne("water_bottle;hydration=30"));
        assertTrue(ex.getMessage().contains("namespace"), ex.getMessage());
    }

    @Test
    void malformedNumberIsRejectedWithTheKeyNamed() {
        var ex = org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class, () -> DrinkParser.parseOne("a:b;hydration=lots"));
        assertTrue(ex.getMessage().contains("hydration"), ex.getMessage());
    }

    /**
     * Non-finite input has to be rejected at parse time. If it reached the model, NaN would make
     * every downstream comparison false, which would make the drink quietly inert.
     */
    @Test
    void nonFiniteNumberIsRejected() {
        for (String bad : List.of("NaN", "Infinity", "-Infinity")) {
            org.junit.jupiter.api.Assertions.assertThrows(
                    IllegalArgumentException.class, () -> DrinkParser.parseOne("a:b;hydration=" + bad));
        }
    }

    @Test
    void nonKeyValueSegmentIsRejected() {
        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class, () -> DrinkParser.parseOne("a:b;hydration"));
    }

    /** Negative amounts are clamped, not honoured — a typo must not drain a player. */
    @Test
    void negativesAreClampedToZero() {
        // `thirst` is a deprecated key: still accepted so old pack configs parse, but parsed and
        // ignored (D-051 folded the fast pool into the vascular space). Its value is not read here.
        DrinkDefinition d = DrinkParser.parseOne("a:b;hydration=-50;purity=-2;thirst=-1;protein=-3");
        assertEquals(0.0, d.hydration);
        assertEquals(0.0, d.purity);
        assertEquals(0.0, d.protein);
    }

    /** Out-of-range 0..1 fields clamp rather than wrap. */
    @Test
    void unitFieldsClamp() {
        assertEquals(1.0, DrinkParser.parseOne("a:b;purity=5").purity);
    }

    /**
     * The deprecated {@code thirst} key is accepted and ignored, so existing pack configs keep
     * parsing. A future reader who deletes it from the parser will fail this test and find out why
     * it was there.
     */
    @Test
    void deprecatedThirstKeyIsAcceptedAndIgnored() {
        DrinkDefinition withThirst = DrinkParser.parseOne("a:b;hydration=10;thirst=0.4");
        DrinkDefinition withoutThirst = DrinkParser.parseOne("a:b;hydration=10");
        assertEquals(10.0, withThirst.hydration);
        assertEquals(withoutThirst.hydration, withThirst.hydration);
    }

    /**
     * One bad entry must not take out the whole list. If it did, a single typo would silently
     * remove every drink in the pack.
     */
    @Test
    void oneBadEntryDoesNotSinkTheRest() {
        var r = DrinkParser.parseReport(Arrays.asList(
                "modid:good1;hydration=10",
                "modid:typo;hydrtion=10",
                "modid:good2;hydration=20"));
        assertEquals(2, r.drinks().size());
        assertEquals(1, r.errors().size());
        assertEquals("modid:good1", r.drinks().get(0).itemId);
        assertEquals("modid:good2", r.drinks().get(1).itemId);
        assertTrue(r.errors().get(0).contains("typo"), r.errors().get(0));
    }

    /** Blank lines and Forge's [n] list prefixes must not become phantom entries. */
    @Test
    void blanksAndForgePrefixesAreTolerated() {
        var r = DrinkParser.parseReport(Arrays.asList(
                "", "   ", "[0] modid:water;hydration=5", "[1] modid:tea;hydration=6"));
        assertEquals(2, r.drinks().size());
        assertEquals("modid:water", r.drinks().get(0).itemId);
        assertEquals("modid:tea", r.drinks().get(1).itemId);
    }

    @Test
    void nullListIsEmpty() {
        assertTrue(DrinkParser.parseReport(null).drinks().isEmpty());
        assertTrue(DrinkParser.parseReport(null).errors().isEmpty());
    }

    /**
     * Sickness risk is linear in impurity so the two config knobs stay independently readable.
     */
    @Test
    void sicknessChanceScalesWithImpurity() {
        assertEquals(0.0, DrinkParser.parseOne("a:b;purity=1.0").sicknessChance(0.3));
        assertEquals(0.3, DrinkParser.parseOne("a:b;purity=0.0").sicknessChance(0.3));
        assertEquals(0.15, DrinkParser.parseOne("a:b;purity=0.5").sicknessChance(0.3), 1e-9);
    }

    @Test
    void emptiesIntoIsCarried() {
        assertEquals("minecraft:glass_bottle",
                DrinkParser.parseOne("a:b;capacity=3;emptiesInto=minecraft:glass_bottle").emptiesInto);
        assertNull(DrinkParser.parseOne("a:b;capacity=3").emptiesInto);
    }

    /** Micronutrient keys are normalised to the model's own enum names. */
    @Test
    void micronutrientKeysAreNormalised() {
        DrinkDefinition d = DrinkParser.parseOne("a:b;thiamin=1.0;b12=2.0;vitamin_c=3.0;vitamin_a=4.0;vitamin_d=5.0;vitamin_e=6.0;magnesium=7.0;potassium=8.0;calcium=9.0;phosphorus=10.0;zinc=11.0;iodine=12.0");
        assertNotNull(d.micronutrients.get("THIAMIN"));
        assertNotNull(d.micronutrients.get("B12"));
        assertNotNull(d.micronutrients.get("VITAMIN_C"));
        assertNotNull(d.micronutrients.get("VITAMIN_A"));
        assertNotNull(d.micronutrients.get("VITAMIN_D"));
        assertNotNull(d.micronutrients.get("VITAMIN_E"));
        assertNotNull(d.micronutrients.get("MAGNESIUM"));
        assertNotNull(d.micronutrients.get("POTASSIUM"));
        assertNotNull(d.micronutrients.get("CALCIUM"));
        assertNotNull(d.micronutrients.get("PHOSPHORUS"));
        assertNotNull(d.micronutrients.get("ZINC"));
        assertNotNull(d.micronutrients.get("IODINE"));
        assertFalse(d.micronutrients.containsKey("thiamin"));
        assertFalse(d.micronutrients.containsKey("vitamin_c"));
        assertFalse(d.micronutrients.containsKey("vitamin_a"));
        assertFalse(d.micronutrients.containsKey("vitamin_d"));
        assertFalse(d.micronutrients.containsKey("vitamin_e"));
        assertFalse(d.micronutrients.containsKey("magnesium"));
        assertFalse(d.micronutrients.containsKey("potassium"));
        assertFalse(d.micronutrients.containsKey("calcium"));
        assertFalse(d.micronutrients.containsKey("phosphorus"));
        assertFalse(d.micronutrients.containsKey("zinc"));
        assertFalse(d.micronutrients.containsKey("iodine"));
    }

    /**
     * Every drinkable potion is the one item id {@code minecraft:potion}, so an entry without
     * {@code potion=} would match water, healing and night vision alike and hand out water for
     * all of them. Refusing it is the only safe reading.
     */
    @Test
    void potionEntryMustNameItsPotion() {
        for (String id : List.of("minecraft:potion", "minecraft:splash_potion", "minecraft:lingering_potion")) {
            var ex = org.junit.jupiter.api.Assertions.assertThrows(
                    IllegalArgumentException.class, () -> DrinkParser.parseOne(id + ";hydration=30"));
            assertTrue(ex.getMessage().contains("potion="), ex.getMessage());
        }
    }

    @Test
    void potionEntryAcceptsAnExplicitPotion() {
        assertEquals("water", DrinkParser.parseOne("minecraft:potion;hydration=30;potion=water").potion);
        assertEquals("healing", DrinkParser.parseOne("minecraft:potion;hydration=1;potion=healing").potion);
    }

    /**
     * A {@code potion=} on a non-potion item is inert rather than an error — it lets a pack author
     * copy a potion line and change the item id without having to remember to delete the key.
     */
    @Test
    void potionKeyOnNonPotionIsHarmless() {
        assertNull(DrinkParser.parseOne("minecraft:milk_bucket;hydration=15").potion);
        assertEquals("water", DrinkParser.parseOne("minecraft:milk_bucket;hydration=15;potion=water").potion);
    }
}