package com.haephestus.immersiveHealth.nutrition;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.content.ModTags;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * What a given food actually contains, in grams of each macronutrient.
 *
 * <p><b>Why a table and not a formula.</b> Vanilla food has one scalar ("food points"),
 * which cannot distinguish a steak from a carrot — both are "restores hunger". The whole
 * point of splitting nutrition into protein/carbohydrate/fat is that those three route
 * to different systems: protein is the currency for tissue repair, carbohydrate for
 * stamina, fat as the slow reserve. A single scalar cannot express that, so real values
 * are needed.
 *
 * <p><b>Values are approximations of real composition per typical serving</b>, scaled to
 * this mod's pools. They are deliberately not exhaustive: an item absent from the table
 * contributes nothing, which is a visible omission rather than a silent mis-nutrition.
 *
 * <p><b>Datapack seam.</b> These values are overridable from a datapack — see
 * {@link NutritionDataLoader}, which reads {@code data/<ns>/nutrition/<item>.json} and is the
 * authoritative source (D-028); this Java table is the fallback. Both are reached through
 * {@link #byKey}, so a caller neither knows nor cares which one supplied a row.
 */
public final class NutritionValues {

    /**
     * Grams of each macronutrient and milligrams of each tracked micronutrient in a serving.
     *
     * <p><b>Macronutrients default to 0, micronutrients default to
     * {@link #NOT_MODELLED}.</b> That asymmetry is deliberate and is the point of this record.
     * A food genuinely can contain no protein, so 0 is a true statement about it. A food we
     * simply have not researched does NOT contain no iron — writing 0 there would turn an
     * incomplete table into a gameplay fact, teaching players that bread has no micronutrients
     * because of an omission in a Java file. {@code NaN} carries "we do not know", and the
     * intake path skips it, so an unmodelled food contributes nothing rather than a lie.
     */
    public record Values(double protein, double carbohydrate, double fat,
                         double iron, double folate, double b12, double thiamin,
                         double vitaminC, double vitaminA, double vitaminD, double vitaminE,
                         double magnesium, double potassium, double calcium,
                         double phosphorus, double zinc, double iodine,
                         double sodiumMilligrams, double fiberGrams,
                         boolean fiberEstimated,
                         boolean derived) {

        /**
         * "No data", as distinct from "known to contain none".
         */
        public static final double NOT_MODELLED = Double.NaN;

        /**
         * The "nothing is known about this item" sentinel — <b>all</b> NaN, including the
         * macros.
         *
         * <p>It used to carry zeroed macros, which meant {@link #knowsAnything()} reported true
         * for it and every unmeasured item in the game would have been given a tooltip reading
         * "Protein: 0.0 g" — precisely the D-026 confusion this class exists to prevent. A
         * food that genuinely has no protein is a real measurement and gets a real row with a
         * zero; an item nobody has measured gets this, and says nothing.
         *
         * <p>It doubles as the negative cache marker for recipe-derived rows: an item for
         * which no recipe could produce a derivation is recorded as this, so the derivation
         * attempt is not repeated.
         */
        public static final Values NONE = new Values(NOT_MODELLED, NOT_MODELLED, NOT_MODELLED,
                NOT_MODELLED, NOT_MODELLED, NOT_MODELLED, NOT_MODELLED, NOT_MODELLED,
                NOT_MODELLED, NOT_MODELLED, NOT_MODELLED, NOT_MODELLED, NOT_MODELLED,
                NOT_MODELLED, NOT_MODELLED, NOT_MODELLED, NOT_MODELLED, NOT_MODELLED,
                NOT_MODELLED, false, false);

        public Values(double protein, double carbohydrate, double fat) {
            this(protein, carbohydrate, fat,
                    NOT_MODELLED, NOT_MODELLED, NOT_MODELLED, NOT_MODELLED, NOT_MODELLED,
                    NOT_MODELLED, NOT_MODELLED, NOT_MODELLED, NOT_MODELLED, NOT_MODELLED,
                    NOT_MODELLED, NOT_MODELLED, NOT_MODELLED, NOT_MODELLED, NOT_MODELLED,
                    NOT_MODELLED, false, false);
        }

        public boolean modelsIron() { return !Double.isNaN(iron); }
        public boolean modelsFolate() { return !Double.isNaN(folate); }
        public boolean modelsB12() { return !Double.isNaN(b12); }
        public boolean modelsThiamin() { return !Double.isNaN(thiamin); }
        public boolean modelsVitaminC() { return !Double.isNaN(vitaminC); }
        public boolean modelsVitaminA() { return !Double.isNaN(vitaminA); }
        public boolean modelsVitaminD() { return !Double.isNaN(vitaminD); }
        public boolean modelsVitaminE() { return !Double.isNaN(vitaminE); }
        public boolean modelsMagnesium() { return !Double.isNaN(magnesium); }
        public boolean modelsPotassium() { return !Double.isNaN(potassium); }
        public boolean modelsCalcium() { return !Double.isNaN(calcium); }
        public boolean modelsPhosphorus() { return !Double.isNaN(phosphorus); }
        public boolean modelsZinc() { return !Double.isNaN(zinc); }
        public boolean modelsIodine() { return !Double.isNaN(iodine); }
        public boolean modelsSodium() { return !Double.isNaN(sodiumMilligrams); }
        public boolean modelsFiber() { return !Double.isNaN(fiberGrams); }

        /**
         * True when at least one nutrient of any kind has data.
         *
         * <p>Used to decide whether an item gets a tooltip block at all. Note that this is not
         * the same as {@code !NONE.equals(this)}: {@link #NONE} is all-NaN and so reports false
         * here, but a macro-only row is not {@code NONE} even though it carries no micronutrient
         * data at all, and it does deserve a tooltip.
         *
         * <p>An {@link #fiberEstimated} row reports true: the value is a category guess rather
         * than a measurement, but it is a guess the player can still act on, and suppressing the
         * tooltip would make a food with a modelled macro look nutritionally blank.
         */
        public boolean knowsAnything() {
            return !Double.isNaN(protein) || !Double.isNaN(carbohydrate) || !Double.isNaN(fat)
                    || modelsIron() || modelsFolate() || modelsB12() || modelsThiamin()
                    || modelsVitaminC() || modelsVitaminA() || modelsVitaminD() || modelsVitaminE()
                    || modelsMagnesium() || modelsPotassium() || modelsCalcium()
                    || modelsPhosphorus() || modelsZinc() || modelsIodine()
                    || modelsSodium() || modelsFiber();
        }

        /**
         * Sodium in GRAMS, converted from the milligram column.
         *
         * <p>The table stores milligrams because that is what food data is published in and what a
         * datapack author will write, while {@link
         * com.haephestus.immersiveHealth.capabilities.Micronutrients} stores sodium in grams
         * because a gram figure is the readable one (D-031). This is the single conversion point
         * between them; the intake path must not divide by 1000 a second time.
         */
        public double sodiumGrams() { return this.sodiumMilligrams / 1000.0; }
    }

    private static final Map<String, Values> BY_ID = new HashMap<>();

    /**
     * Shorthand for {@link Values#NOT_MODELLED} inside the table below.
     *
     * <p>Eleven of the rows below are "we measured sodium and fibre but not the four original
     * trace nutrients", which spelled out is unreadable. The alias is package-private rather than
     * private purely so the column meaning stays visible at the call site in the same file.
     */
    private static final double NM = Values.NOT_MODELLED;

    /**
     * Estimated fibre, grams per serving, for a food that carries one of the category tags but no
     * measured row. Blessed balance values — the mean of the measured rows in each category — not
     * invented (D-032). Legume has no figure: its tag ships empty, so a guessed number would be a
     * measurement nobody made. See {@link #estimateFiber}.
     */
    private static final double ESTIMATED_FIBRE_VEGETABLE = 2.0;
    private static final double ESTIMATED_FIBRE_FRUIT = 2.0;
    private static final double ESTIMATED_FIBRE_GRAIN = 2.5;

    private NutritionValues() {}

    /**
     * The built-in food table, keyed by registry path.
     *
     * <p><b>Keyed by string, not by {@code Items} constant, and that is load-bearing.</b> A
     * table written as {@code put(Items.BEEF, ...)} cannot be unit tested at all:
     * {@code net.minecraft.world.item.Items} cannot class-initialise outside a bootstrapped
     * Minecraft registry, so merely touching this class from JUnit throws
     * {@code ExceptionInInitializerError}. That is why {@code NutritionValues} had no tests
     * before the micronutrient columns forced the question. Keying by path means the whole
     * table — every row, including the {@code NOT_MODELLED} contract — is assertable in a
     * plain test, and a datapack override can supply a row for a modded item without this
     * class ever naming it.
     */
    static {
        // --- vanilla: protein-rich ---
        put("minecraft:beef", 26, 0, 15);
        put("minecraft:porkchop", 26, 0, 14);
        put("minecraft:cooked_beef", 34, 0, 20);
        put("minecraft:cooked_porkchop", 34, 0, 19);
        put("minecraft:cooked_chicken", 32, 0, 11);
        put("minecraft:mutton", 25, 0, 14);
        put("minecraft:rabbit", 24, 0, 10);
        put("minecraft:cod", 23, 0, 3);
        put("minecraft:salmon", 23, 0, 8);
        put("minecraft:cooked_cod", 27, 0, 4);
        put("minecraft:cooked_salmon", 27, 0, 9);
        put("minecraft:cooked_rabbit", 29, 0, 12);
        put("minecraft:egg", 7, 1, 6);
        put("minecraft:baked_potato", 3, 26, 0);
        put("minecraft:golden_carrot", 1, 14, 0);

        // --- vanilla: carbohydrate-rich ---
        put("minecraft:bread", 9, 50, 3);
        put("minecraft:wheat", 13, 68, 2);
        put("minecraft:carrot", 1, 10, 0);
        put("minecraft:golden_apple", 0, 27, 0);
        put("minecraft:potato", 2, 17, 0);
        put("minecraft:beetroot", 2, 10, 0);
        put("minecraft:cake", 4, 50, 15);
        put("minecraft:pumpkin_pie", 3, 45, 17);
        put("minecraft:sugar", 0, 100, 0);
        put("minecraft:carrot_on_a_stick", 1, 11, 0);

        // --- vanilla: fat-rich ---
        put("minecraft:cookie", 2, 34, 15);

        // --- vanilla: mixed / low value ---
        put("minecraft:apple", 0, 14, 0);
        put("minecraft:melon_slice", 1, 7, 0);
        put("minecraft:sweet_berries", 1, 6, 0);
        put("minecraft:glow_berries", 1, 7, 0);
        put("minecraft:cactus", 1, 9, 0);
        put("minecraft:chorus_fruit", 2, 9, 0);
        put("minecraft:rotten_flesh", 0, 0, 0);
        put("minecraft:spider_eye", 0, 0, 0);
        put("minecraft:poisonous_potato", 1, 8, 0);
        put("minecraft:pumpkin_pie", 3, 45, 17, NM, NM, NM, NM, NM, 0.4, NM, NM,
                12, 168, 76, 103, 0.7, NM, 340, 1.6);
        // Honey: measured per bottle. Macro-only before, which voided every micronutrient
        // column of any recipe that sweetens with it — an omission a real entry defends.
        put("minecraft:honey_bottle", 0.3, 64, 0, 0.4, NM, NM, NM, 0.5, NM, NM, NM,
                2, 50, 6, 8, 0.2, NM, 4, 0.0);

        // --- measured content: macros g, iron/folate/B1 mg, B12 mg, vitamin C mg, vitamin A mg RAE,
        //     vitamin D mg, vitamin E mg, sodium mg, fibre g ---
        //
        // Only these 15 rows are measured for the four original trace nutrients. Everything else
        // is NOT_MODELLED, not zero — see Values. SPIDER_EYE is the one row that is genuinely
        // all-zero.
        //
        // VITAMIN C IS A REAL COLUMN ON EVERY ROW, INCLUDING THE ZEROS. Muscle meat, egg, bread
        // and grain genuinely contain none, and 0.0 here is a measurement: the composition tables
        // record no vitamin C in them. That is a different claim from NOT_MODELLED, which is what
        // a row nobody has looked at carries, and the whole point of the two being distinguishable.
        //
        // VITAMIN A IS STORED AS MILLIGRAMS OF RAE (retinol activity equivalents), converted from
        // the published ug figure at this boundary — the store and panel read in mg like the other
        // vitamins. Same truth discipline as C: muscle meat, white potato, wheat and bread record
        // 0.0 because the tables say so; carrot, melon, golden carrot and pumpkin pie are the real
        // sources; egg, salmon, cod and beetroot carry small real figures; and produce whose A is
        // below the 0.01 mg this table rounds at (apple, berries) stays NOT_MODELLED rather than
        // asserting a zero that is merely small. Baking does not destroy carotene the way it
        // destroys vitamin C, which is why PUMPKIN_PIE — deliberately unmodelled for C — IS
        // modelled for A (see the vitamin C block below).
        //
        // VITAMIN D IS DELIBERATELY NM EVERYWHERE BUT THE TWO FATTY-FISH ROWS. Salmon and cooked
        // salmon carry 0.01 mg (the one food D this table can round honestly); every other row is
        // below the 0.01 mg rounding or genuinely absent, and no zero is asserted because D is
        // not the nutrient that column is here to teach. D's real source is sunlight, modelled in
        // NutritionEvents, not this table — see D-041.
        //
        // VITAMIN E IS NM THROUGHOUT THIS BLOCK BY DESIGN. The table's only E sources are sweet
        // and glow berries (block 2); asserting zero for wheat, egg or meat would be the D-026
        // lie. E's berries-only vanilla coverage is flagged on DEFAULT_MAX_VITAMIN_E.
        //
        // THE SIX MINERALS (D-042) ARE REAL COLUMNS HERE. Magnesium, potassium, calcium,
        // phosphorus and zinc are published figures: beef, fish, egg and the grains carry
        // them, potato's 421 mg potassium is the biggest single number in the set, and the
        // produce rows carry small real amounts. IODINE IS THE FLAGGED COLUMN: only sea fish
        // (cod 0.1, salmon 0.03) and egg (0.02) carry it, and every other row is NOT_MODELLED
        // because terrestrial iodine is a soil story this table will not guess at — the same
        // flag shape E has, recorded in D-042. SPIDER_EYE stays all-zero on the minerals too,
        // except iodine: like vitamin D and E before it, the flagged column stays NM on that row.
        //
        // Fibre is a MEASUREMENT on every row here, including a real 0 for animal products, which
        // is why none of these set fiberEstimated. The tag-derived estimates live on the lookup
        // path, not in this table — see NutritionValues.lookup.
        //
        // Sodium is in MILLIGRAMS because that is the published unit; the capability stores grams
        // and Values.sodiumGrams() is the only conversion. Note how much it moves: bread, cake,
        // cookie and pumpkin pie are the sodium-heavy rows in the set, which is what makes the
        // bar a real signal for a player who lives on baked goods.
        put("minecraft:beef", 26, 0, 15, 2.6, 0.008, 0.0026, 0.05, 0.0, 0.0, NM, NM,
                21, 318, 12, 194, 4.5, NM, 70, 0.0);
        put("minecraft:cooked_beef", 34, 0, 20, 2.6, 0.008, 0.0026, 0.05, 0.0, 0.0, NM, NM,
                19, 246, 9, 288, 7.0, NM, 75, 0.0);
        put("minecraft:porkchop", 26, 0, 14, 0.9, 0.006, 0.0007, 0.6, 0.0, 0.0, NM, NM,
                20, 250, 5, 179, 2.3, NM, 70, 0.0);
        put("minecraft:cooked_porkchop", 34, 0, 19, 0.9, 0.006, 0.0007, 0.6, 0.0, 0.0, NM, NM,
                20, 310, 13, 242, 3.7, NM, 90, 0.0);
        put("minecraft:mutton", 25, 0, 14, 1.7, 0.003, 0.0025, 0.14, 0.0, 0.0, NM, NM,
                22, 246, 11, 184, 3.4, NM, 80, 0.0);
        put("minecraft:cod", 23, 0, 3, 0.5, 0.007, 0.0021, 0.08, 0.0, 0.01, NM, NM,
                32, 356, 11, 178, 0.5, 0.1, 70, 0.0);
        put("minecraft:salmon", 23, 0, 8, 0.3, 0.034, 0.0035, 0.22, 0.0, 0.02, 0.01, NM,
                27, 363, 9, 226, 0.4, 0.03, 60, 0.0);
        put("minecraft:cooked_salmon", 27, 0, 9, 0.4, 0.034, 0.0035, 0.25, 0.0, 0.02, 0.01, NM,
                29, 392, 15, 252, 0.4, 0.03, 70, 0.0);
        put("minecraft:egg", 7, 1, 6, 1.8, 0.047, 0.0005, 0.1, 0.0, 0.04, NM, NM,
                12, 138, 56, 198, 1.3, 0.02, 70, 0.0);
        put("minecraft:bread", 9, 50, 3, 2.5, 0.15, 0.0, 0.3, 0.0, 0.0, NM, NM,
                23, 115, 84, 84, 0.7, NM, 480, 2.7);
        put("minecraft:wheat", 13, 68, 2, 1.7, 0.05, 0.0, 0.3, 0.0, 0.0, NM, NM,
                126, 405, 29, 288, 2.6, NM, 10, 6.0);
        put("minecraft:potato", 2, 17, 0, 0.8, 0.028, 0.0, 0.1, 19.7, 0.0, NM, NM,
                23, 421, 5, 57, 0.3, NM, 10, 2.2);
        put("minecraft:carrot", 1, 10, 0, 0.3, 0.019, 0.0, 0.07, 5.9, 0.5, NM, NM,
                12, 320, 33, 35, 0.3, NM, 80, 2.8);
        put("minecraft:beetroot", 2, 10, 0, 0.8, 0.08, 0.0, 0.03, 4.9, 0.01, NM, NM,
                23, 325, 16, 40, 0.4, NM, 80, 2.8);
        put("minecraft:spider_eye", 0, 0, 0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, NM, NM,
                0, 0, 0, 0, 0, NM, 0, 0.0);

        // --- vitamin C sources: fruit and vegetables, most of which are unmeasured for the four
        //     original trace nutrients but are unambiguously vitamin C sources ---
        //
        // Per-100g figures scaled to the serving each row's macros already imply, which is how
        // the rest of this table was built. GLOW_BERRIES carries SWEET_BERRIES' figure for the
        // same reason it already carries its sodium and fibre: it is this mod's stand-in for a
        // berry, and splitting the two would imply a measurement nobody made.
        //
        // GOLDEN_APPLE and GOLDEN_CARROT inherit their base produce's figure, again matching
        // what their sodium and fibre rows already do.
        //
        // VITAMIN A on this block is a second real column, with the same rules as block 1:
        // MELON_SLICE and GOLDEN_CARROT (via carrot) are the real sources here, Baked goods
        // record a measured 0.0, and fruit whose A is below this table's 0.01 mg rounding
        // (apple, berries, cactus, golden apple) stays NOT_MODELLED. PUMPKIN_PIE is the row
        // where A and C part ways: its vitamin C is left NOT_MODELLED because baking destroys an
        // unknown fraction of it, while its A IS modelled because cooking liberates carotene
        // rather than destroying it — pumpkin pie finally has a vitamin in this table.
        //
        // VITAMIN E LIVES ON THIS BLOCK, AND ONLY HERE: SWEET_BERRIES carry 0.6 mg and GLOW_BERRIES
        // inherit it, matching how they already inherit sodium, fibre and vitamin C. This is the
        // whole of E in the vanilla table — the flagged, deliberate berries-only coverage recorded
        // in D-041, with Farmer's Delight and butchery-mod food expected to broaden it through
        // datapack files. Everything else on this block is E NM, including cookies (flour, fat,
        // sugar and egg do not carry a figure this table will assert) and apple (below rounding).
        //
        // THE MINERALS ARE REAL COLUMNS ON THIS BLOCK TOO (D-042): apple, melon, berries,
        // cactus and golden carrot carry published magnesium/potassium/calcium/phosphorus/zinc
        // figures — poisonous_potato inherits potato's 421 mg potassium, golden_carrot inherits
        // carrot's, and cake's 190 mg calcium is the block's high point. Iodine stays NM on
        // every row here: no sea fish, no figure asserted.
        put("minecraft:apple", 0, 14, 0, NM, NM, NM, NM, 4.6, NM, NM, NM,
                5, 107, 6, 11, 0.04, NM, 2, 2.4);
        put("minecraft:melon_slice", 1, 7, 0, NM, NM, NM, NM, 18.0, 0.2, NM, NM,
                12, 267, 9, 12, 0.09, NM, 16, 0.8);
        put("minecraft:sweet_berries", 1, 6, 0, NM, NM, NM, NM, 10.0, NM, NM, 0.6,
                6, 77, 8, 15, 0.1, NM, 2, 2.4);
        put("minecraft:glow_berries", 1, 7, 0, NM, NM, NM, NM, 10.0, NM, NM, 0.6,
                6, 77, 8, 15, 0.1, NM, 2, 2.4);
        // Prickly pear, which is what a cactus in the food table is closest to: the highest
        // vitamin C figure in the vanilla set by a clear margin.
        put("minecraft:cactus", 1, 9, 0, NM, NM, NM, NM, 30.0, NM, NM, NM,
                85, 257, 56, 28, 0.5, NM, 16, 2.0);
        put("minecraft:golden_apple", 0, 27, 0, NM, NM, NM, NM, 4.6, NM, NM, NM,
                5, 107, 6, 11, 0.04, NM, 10, 2.4);
        put("minecraft:golden_carrot", 1, 14, 0, NM, NM, NM, NM, 5.9, 0.5, NM, NM,
                12, 320, 33, 35, 0.3, NM, 15, 1.8);
        // Baked goods: flour, fat, sugar and egg contain no vitamin C to begin with, so 0.0 is a
        // measurement rather than a guess. The same goes for their vitamin A — an egg adds nothing
        // at this serving size. PUMPKIN_PIE is the exception on both counts, but in opposite
        // directions: unmodelled for C because baking destroys an unknown fraction of it, modelled
        // for A because cooking makes carotene more available. Cookie and cake are pure 0.0.
        put("minecraft:cookie", 2, 34, 15, NM, NM, NM, NM, 0.0, 0.0, NM, NM,
                24, 124, 20, 122, 0.9, NM, 290, 1.0);
        put("minecraft:cake", 4, 50, 15, NM, NM, NM, NM, 0.0, 0.0, NM, NM,
                8, 130, 190, 190, 1.0, NM, 400, 1.2);
        put("minecraft:poisonous_potato", 1, 8, 0, NM, NM, NM, NM, NM, 0.0, NM, NM,
                23, 421, 5, 57, 0.3, NM, 2, 1.2);
        put("minecraft:pumpkin_pie", 3, 45, 17, NM, NM, NM, NM, NM, 0.4, NM, NM,
                12, 168, 76, 103, 0.7, NM, 340, 1.6);

        // --- vitamin C only: rows where nothing else has been measured yet ---
        //
        // A row whose only older micronutrient figures are vitamin C and/or vitamin A looks odd
        // next to the blocks above, and is still the honest state: these meats have no vitamin C
        // and no vitamin A (both measured, so 0.0 — cooked_cod carries the same trace A as raw
        // cod). The six minerals graduated over this whole table in D-042, so every row here
        // DOES carry published magnesium/potassium/calcium/phosphorus/zinc (chicken, rabbit,
        // cod's potassium, baked potato) and iodine only where sea fish says so. The remaining
        // NOT_MODELLED columns — iron, folate, B12, thiamin — stay so rather than being
        // back-filled from a per-100g number on a different basis.
        put("minecraft:cooked_chicken", 32, 0, 11, NM, NM, NM, NM, 0.0, 0.0, NM, NM,
                23, 297, 10, 114, 1.4, NM, NM, NM);
        put("minecraft:rabbit", 24, 0, 10, NM, NM, NM, NM, 0.0, 0.0, NM, NM,
                12, 397, 4, 225, 1.4, NM, NM, NM);
        put("minecraft:cooked_cod", 27, 0, 4, NM, NM, NM, NM, 0.0, 0.01, NM, NM,
                32, 502, 18, 178, 0.5, 0.1, NM, NM);
        put("minecraft:cooked_rabbit", 29, 0, 12, NM, NM, NM, NM, 0.0, 0.0, NM, NM,
                12, 397, 4, 225, 1.4, NM, NM, NM);
        put("minecraft:baked_potato", 3, 26, 0, NM, NM, NM, NM, 10.0, 0.0, NM, NM,
                23, 391, 10, 70, 0.3, NM, NM, NM);

        // --- D-075 SUBSTRATE: Farmer's Delight raw ingredients ---
        //
        // These exist to give the recipe deriver (D-075) measured inputs, so a cooked FD meal is
        // the sum of measured parts instead of a table cosmetics. Every column is filled where a
        // published figure exists, because a macro-only row voids every micronutrient column of
        // any meal it goes into — which would gut FD's stews exactly where they look strongest.
        //
        // Serving basis is "one item as the mod serves it": FD's chicken_cuts is treated as one
        // raw chicken-sized portion (the two compose identically), a cabbage is one head-scale
        // serving, an onion is a whole onion. Numbers are USDA-matched to the real analogue of
        // each item, scaled to that serving; FD has no measured composition of its own to cite.
        // Cooked FD variants (cooked_bacon, cooked_chicken_cuts, beef_patty, fried_egg...)
        // deliberately have NO row here — they derive from their smoking/crafting recipes, and a
        // hand row for them would be a fifth place the same grams were written.
        put("farmersdelight:bacon", 5, 0, 17, 0.4, 0.001, 0.0003, 0.17, 0.0, 0.0, NM, NM,
                2, 68, 2, 42, 1.0, NM, 20, 0.0);
        put("farmersdelight:chicken_cuts", 12, 0, 3, 0.2, 0.002, 0.0001, 0.03, 0.0, 0.0, NM, NM,
                15, 190, 2, 60, 0.2, NM, 30, 0.0);
        put("farmersdelight:minced_beef", 26, 0, 15, 2.6, 0.008, 0.0026, 0.05, 0.0, 0.0, NM, NM,
                21, 318, 12, 194, 4.5, NM, 70, 0.0);
        put("farmersdelight:mutton_chops", 25, 0, 14, 1.7, 0.003, 0.0025, 0.14, 0.0, 0.0, NM, NM,
                22, 246, 11, 184, 3.4, NM, 80, 0.0);
        // The two fish slices inherit their whole fish's composition: cutting does not change it.
        put("farmersdelight:cod_slice", 23, 0, 3, 0.5, 0.007, 0.0021, 0.08, 0.0, 0.01, NM, NM,
                32, 356, 11, 178, 0.5, 0.1, 70, 0.0);
        put("farmersdelight:salmon_slice", 23, 0, 8, 0.3, 0.034, 0.0035, 0.22, 0.0, 0.02, 0.01, NM,
                27, 363, 9, 226, 0.4, 0.03, 60, 0.0);
        put("farmersdelight:cabbage", 1.3, 5.8, 0.1, 0.5, 0.043, 0.0, 0.06, 36.6, NM, NM, NM,
                12, 170, 40, 26, 0.2, NM, 18, 2.5);
        put("farmersdelight:cabbage_leaf", 0.4, 1.7, 0.0, 0.15, 0.013, 0.0, 0.02, 11.0, NM, NM, NM,
                4, 55, 12, 8, 0.06, NM, 6, 0.8);
        put("farmersdelight:tomato", 1.0, 3.9, 0.2, 0.3, 0.015, 0.0, 0.03, 13.7, 0.04, NM, NM,
                11, 237, 10, 24, 0.2, NM, 5, 1.2);
        put("farmersdelight:onion", 1.1, 8.6, 0.1, 0.2, 0.019, 0.0, 0.05, 7.4, NM, NM, NM,
                10, 146, 23, 29, 0.2, NM, 4, 1.4);
        put("farmersdelight:rice", 5, 60, 0.5, 0.6, 0.015, 0.0, 0.05, 0.0, 0.0, NM, NM,
                19, 65, 7, 86, 0.5, NM, 2, 1.0);
        put("farmersdelight:wheat_dough", 10, 74, 1.7, 1.2, 0.02, 0.0, 0.07, 0.0, 0.0, NM, NM,
                26, 107, 15, 117, 0.9, NM, 2, 2.3);
        put("farmersdelight:raw_pasta", 11, 74, 1.6, 1.2, 0.007, 0.0, 0.1, 0.0, 0.0, NM, NM,
                32, 88, 15, 115, 0.7, NM, 3, 2.3);
        put("farmersdelight:pumpkin_slice", 1, 6, 0, 0.8, 0.016, 0.0, 0.05, 9.0, 0.42, NM, NM,
                12, 340, 21, 36, 0.3, NM, 1, 0.5);
        // Crust is millied flour and milk by hand, not derivable cleanly (the milk tag also
        // matches a bucket of a different serving size), so it stands as its own row.
        put("farmersdelight:pie_crust", 8, 38, 9, 1.4, 0.03, 0.0002, 0.1, 0.0, 0.02, NM, NM,
                15, 90, 60, 95, 0.7, NM, 280, 1.5);
        // Milk bottle: a bottle of straight milk, measured like the dairy it is.
        put("farmersdelight:milk_bottle", 8, 12, 9, 0.1, 0.012, 0.0009, 0.11, 1.0, 0.04, 0.002, NM,
                27, 340, 300, 230, 1.0, 0.05, 100, 0.0);
        // Broth cannot derive: bones are not food, so the recipe would lose every ingredient's
        // contribution to the void rule. Collagen-rich, scant everything else.
        put("farmersdelight:bone_broth", 6, 0, 1, 0.3, NM, 0.0002, NM, NM, NM, NM, NM,
                2, 20, 10, 60, 0.3, NM, 40, 0.0);
        // Nowhere-derivable assembled foods: the pie and cake SLICES are cut from placed blocks,
        // which no recipe produces, so they stand hand-written per slice (a quarter-pie
        // serving's macros; micros stay NOT_MODELLED — a dessert row nobody has measured is a
        // macro row and nothing more).
        put("farmersdelight:apple_pie_slice", 2, 25, 10);
        put("farmersdelight:chocolate_pie_slice", 4, 30, 14);
        put("farmersdelight:sweet_berry_cheesecake_slice", 4, 26, 13);
        put("farmersdelight:cake_slice", 3, 30, 10);
        put("farmersdelight:pumpkin_pie_slice", 1.5, 22, 9);
        put("farmersdelight:honey_cookie", 4, 40, 12);

        // --- D-075 SUBSTRATE: Butchery cuts and offal ---
        //
        // Butchery cleaves its raw cuts in code (the cleaver is a procedure, not a recipe), so
        // raw cuts cannot derive from parents and need rows of their own; the cooked variants DO
        // derive, from the raw→cooked smelting/smoking/campfire recipes the mod ships in JSON.
        // Macro-only exotic rows are honest analogues: composition guessed from the real animal
        // they stand in for, micros unmodelled — a guess about a monster's zinc would be a
        // measurement nobody made. Offal gets full rows because it is precisely where the real
        // micronutrients of an animal (liver A, B12, iron) live and Butchery's point is to
        // serve it.
        put("butchery:heart", 21, 0, 4, 5.2, 0.02, 0.0025, 0.13, 1.0, 0.0, NM, NM,
                22, 230, 6, 180, 4.0, NM, 80, 0.0);
        put("butchery:liver", 20, 4, 3.6, 8.5, 0.25, 0.015, 0.25, 1.4, 3.8, NM, NM,
                18, 320, 6, 330, 4.0, NM, 80, 0.0);
        put("butchery:kidney", 16, 1, 2.6, 5.5, 0.06, 0.035, 0.3, 2.0, 0.05, NM, NM,
                17, 230, 14, 210, 2.0, NM, 100, 0.0);
        put("butchery:intestines", 15, 0, 5, 0.6, NM, 0.0008, NM, 0.0, 0.0, NM, NM,
                12, 180, 7, 120, 1.6, NM, 80, 0.0);
        put("butchery:lungs", 14, 0, 4, 3.0, 0.03, 0.005, 0.05, 1.0, 0.0, NM, NM,
                14, 190, 6, 170, 2.4, NM, 70, 0.0);
        put("butchery:stomach", 11, 0, 5, 0.5, NM, 0.0005, NM, 0.0, 0.0, NM, NM,
                10, 120, 10, 70, 1.1, NM, 60, 0.0);
        put("butchery:tongue", 19, 0, 12, 3.0, 0.005, 0.005, 0.1, 0.0, 0.0, NM, NM,
                12, 190, 7, 160, 3.0, NM, 65, 0.0);
        // Familiar meats: the minces and sausages are real foods with real analogues; the
        // sausage's sodium is the cure, and blood sausage's iron is the blood.
        put("butchery:raw_beef_mince", 26, 0, 15, 2.6, 0.008, 0.0026, 0.05, 0.0, 0.0, NM, NM,
                21, 318, 12, 194, 4.5, NM, 70, 0.0);
        put("butchery:raw_lamb_mince", 25, 0, 14, 1.7, 0.003, 0.0025, 0.14, 0.0, 0.0, NM, NM,
                22, 246, 11, 184, 3.4, NM, 80, 0.0);
        put("butchery:raw_sausage", 13, 1, 18, 1.2, 0.002, 0.0007, 0.3, 0.0, 0.0, NM, NM,
                14, 180, 8, 140, 1.8, NM, 650, 0.0);
        put("butchery:raw_ham", 23, 0, 14);
        put("butchery:cooked_ham", 26, 0, 10);
        put("butchery:raw_blood_sausage", 14, 2, 10, 9.0, 0.005, 0.004, 0.05, 0.0, 0.0, NM, NM,
                10, 80, 4, 60, 1.0, NM, 500, 0.0);
        put("butchery:meat_scraps", 18, 0, 12, 1.0, NM, NM, NM, 0.0, 0.0, NM, NM,
                14, 180, 6, 140, 2.0, NM, 60, 0.0);
        put("butchery:flesh", 3, 0, 2, 1.0, NM, NM, NM, 0.0, 0.0, NM, NM,
                8, 120, 4, 60, 1.0, NM, 40, 0.0);
        put("butchery:themightymeatball", 15, 6, 12, 1.4, NM, NM, NM, 0.0, 0.0, NM, NM,
                20, 190, 10, 150, 2.5, NM, 400, 0.5);
        put("butchery:calamari", 18, 1, 3, 1.2, 0.005, 0.0011, 0.014, 1.5, NM, NM, NM,
                30, 250, 15, 180, 1.4, NM, 150, 0.0);
        put("butchery:tentacles", 16, 1, 2, 1.1, 0.005, 0.0011, 0.014, 1.4, NM, NM, NM,
                28, 240, 14, 170, 1.4, NM, 140, 0.0);
        put("butchery:crackling", 20, 0, 30);
        // Fat: energy-only, in grams as an ingredient scale.
        put("butchery:animal_fat", 0, 0, 95, 0.1, NM, NM, NM, NM, NM, NM, NM,
                1, 5, 1, 8, 0.2, NM, 2, 0.0);
        // Seasoning: sodium only, macros 0 (none of it is a macronutrient), everything else
        // unmodelled. Gives sausage-adjacent recipes a real salt column.
        put("butchery:salt", 0, 0, 0, NM, NM, NM, NM, NM, NM, NM, NM,
                NM, NM, NM, NM, NM, NM, 380, 0.0);
        // --- domestic cut families, macro rows only ---
        put("butchery:raw_chuck_steak", 25, 0, 15);
        put("butchery:raw_ribeye_steak", 25, 0, 15);
        put("butchery:raw_rump_steak", 25, 0, 15);
        put("butchery:raw_sirloin_steak", 25, 0, 15);
        put("butchery:raw_tbone_steak", 25, 0, 15);
        put("butchery:raw_pork_leg", 24, 0, 14);
        put("butchery:raw_pork_loin", 24, 0, 14);
        put("butchery:raw_pork_shoulder", 24, 0, 14);
        put("butchery:raw_pork_belly", 14, 0, 45);
        put("butchery:raw_lamb_loin", 25, 0, 14);
        put("butchery:raw_lamb_rib", 25, 0, 14);
        put("butchery:raw_lamb_shoulder", 25, 0, 14);
        put("butchery:raw_lamb_sirloin", 25, 0, 14);
        put("butchery:raw_leg_of_lamb", 25, 0, 14);
        put("butchery:raw_chicken_leg", 19, 0, 12);
        put("butchery:raw_chicken_wing", 22, 0, 17);
        // --- exotic meats, macro rows only; analogue given in the family comment ---
        // Marine: fish-whites, squid-whites.
        put("butchery:raw_blue_axolotl_fillet", 18, 0, 3);
        put("butchery:raw_brown_axolotl_fillet", 18, 0, 3);
        put("butchery:raw_cyan_axolotl_fillet", 18, 0, 3);
        put("butchery:raw_gold_axolotl_fillet", 18, 0, 3);
        put("butchery:raw_pink_axolotl_fillet", 18, 0, 3);
        put("butchery:raw_gray_frog_leg", 20, 0, 2);
        put("butchery:raw_green_frog_leg", 20, 0, 2);
        put("butchery:raw_orange_frog_leg", 20, 0, 2);
        put("butchery:raw_dolphin_meat", 24, 0, 4);
        put("butchery:raw_cod_fillet", 23, 0, 3);
        put("butchery:raw_salmon", 23, 0, 8);
        // Feral predator/small game: rabbit-family.
        put("butchery:raw_bat_meat", 22, 0, 8);
        put("butchery:raw_cat_meat", 23, 0, 9);
        put("butchery:raw_ocelot_meat", 23, 0, 9);
        put("butchery:raw_fox_meat", 23, 0, 10);
        put("butchery:raw_wolf_meat", 24, 0, 11);
        put("butchery:raw_spider_leg", 19, 0, 2);
        put("butchery:raw_cave_spider_leg", 19, 0, 2);
        // Draft and beast of burden: lean beef-family.
        put("butchery:raw_camel_meat", 22, 0, 9);
        put("butchery:raw_horse_meat", 24, 0, 7);
        put("butchery:raw_donkey_steak", 24, 0, 7);
        put("butchery:raw_mule_steak", 24, 0, 7);
        put("butchery:raw_llama_steak", 23, 0, 9);
        // Bruisers: pork/mutton-family.
        put("butchery:raw_hoglin_chunk", 26, 0, 14);
        put("butchery:raw_ravager_meat", 24, 0, 15);
        put("butchery:raw_polar_bear_meat", 25, 0, 15);
        put("butchery:raw_panda_steak", 22, 0, 10);
        // The ones without an honest analogue at all: monster and humanoid bodies —
        // composition stands in for the mod's implied "it's meat", micros stay unmodelled.
        put("butchery:raw_bee_back_meat", 22, 0, 8);
        put("butchery:raw_creeper_leg", 21, 0, 7);
        put("butchery:raw_creeper_steak", 21, 0, 7);
        put("butchery:raw_dragon_meat", 27, 0, 12);
        put("butchery:raw_elder_guardian_meat", 22, 0, 3);
        put("butchery:raw_guardian_meat", 22, 0, 3);
        put("butchery:raw_enderman_steak", 25, 0, 9);
        put("butchery:raw_endermite_chunks", 18, 0, 2);
        put("butchery:raw_silverfish_chunks", 18, 0, 2);
        put("butchery:raw_shulker_meat", 14, 0, 2);
        put("butchery:raw_sniffer_steak", 23, 0, 8);
        put("butchery:raw_strider_meat", 22, 0, 6);
        put("butchery:raw_turtle_meat", 21, 0, 2);
        put("butchery:raw_warden_meat", 26, 0, 9);
        put("butchery:raw_evoker_meat", 24, 0, 12);
        put("butchery:raw_vindicator_meat", 24, 0, 12);
        put("butchery:raw_pillager_meat", 24, 0, 12);
        put("butchery:raw_villager_steak", 24, 0, 12);
        put("butchery:raw_witch_meat", 24, 0, 12);
        put("butchery:raw_human_meat", 25, 0, 13);
        // --- vanilla additions the recipes reach but no vanilla-composition row covered ---
        put("minecraft:brown_mushroom", 2.5, 3.5, 0.2, 0.5, 0.02, 0.0, 0.06, 2.1, NM, NM, NM,
                10, 150, 2, 90, 0.7, NM, 5, 1.0);
        put("minecraft:red_mushroom", 2.5, 3.5, 0.2, 0.5, 0.02, 0.0, 0.06, 2.1, NM, NM, NM,
                10, 150, 2, 90, 0.7, NM, 5, 1.0);
        put("minecraft:pufferfish", 16, 0, 2);
        put("minecraft:cooked_pufferfish", 20, 0, 1);
        // Kelp of both states: raw kelp and dried kelp are BOTH vanilla edibles, and FD's rolls
        // and noodles wrap dishes in dried kelp — an edible with no row voids every meal it
        // touches, so omission here is not a modelling gap, it is a bug source.
        put("minecraft:kelp", 0.4, 2.5, 0.1, 0.15, NM, NM, NM, NM, NM, NM, NM,
                5, 30, 8, 5, 0.1, 0.1, 20, 0.5);
        put("minecraft:dried_kelp", 0.5, 3.5, 0.05, 0.15, NM, 0.0002, NM, NM, NM, NM, NM,
                7, 50, 8, 5, 0.1, 0.15, 40, 0.5);
        // Raw chicken was the one vanilla meat with no row; every cut recipe (FD cutting board,
        // Butchery) that slices a chicken needs the parent, not just the cooked version.
        put("minecraft:chicken", 20, 0, 11, 0.7, 0.006, 0.0005, 0.08, 0.0, 0.0, NM, NM,
                20, 190, 10, 130, 1.4, NM, 75, 0.0);
        // Cooked mutton: same story as chicken — FD's shepherd's pie demands it, unclaimed.
        put("minecraft:cooked_mutton", 28, 0, 13, 1.7, 0.003, 0.0025, 0.14, 0.0, 0.0, NM, NM,
                22, 285, 13, 225, 3.4, NM, 80, 0.0);
        // FD's ham is carved (cleaver looting of pigs and hoglins), never a recipe — the whole
        // smoked-ham → glazed-ham chain hangs off this row because derivation cannot see
        // looting tables.
        put("farmersdelight:ham", 23, 0, 14);
    }

    private static void put(String registryPath, double protein, double carbohydrate, double fat) {
        BY_ID.put(normalise(registryPath), new Values(protein, carbohydrate, fat));
    }

    /**
     * Full row: macronutrients in grams, iron/folate/B1/vitamin C/vitamin A/vitamin D/vitamin E
     * and the six minerals (magnesium, potassium, calcium, phosphorus, zinc, iodine) in
     * <b>milligrams</b> (vitamin A as RAE, converted from the published ug), B12 in
     * milligrams, sodium in <b>milligrams</b>, fibre in <b>grams</b>.
     *
     * <p>Three units across these columns, which is the price of tracking a vitamin in
     * micrograms and a mineral in grams alongside two that are neither. Every accessor names its
     * unit and {@link Values#sodiumGrams()} is the only conversion.
     *
     * <p><b>One full-row shape, not an overload that defaults the new column.</b> When vitamin C
     * was added, the ten-argument row was widened rather than left in place with vitamin C
     * falling back to NOT_MODELLED, because two overloads that differ by one double in the
     * middle of the argument list is how a row ends up with its sodium read as vitamin C. Widening
     * every row forces each one to state, at the call site, whether it has a vitamin C figure —
     * which is the only version of this table that is worth reading. Vitamin A widened the row
     * again, to twelve values, for the same reason and with the same rule; vitamins D and E
     * widened it to fourteen, and the six minerals widened it to twenty. The rule has not changed
     * since C: the table is only as honest as the default that does not exist.
     */
    private static void put(String registryPath, double protein, double carbohydrate, double fat,
                            double iron, double folate, double b12, double thiamin,
                            double vitaminC, double vitaminA, double vitaminD, double vitaminE,
                            double magnesium, double potassium, double calcium,
                            double phosphorus, double zinc, double iodine,
                            double sodiumMilligrams, double fiberGrams) {
        BY_ID.put(normalise(registryPath), new Values(protein, carbohydrate, fat, iron, folate, b12,
                thiamin, vitaminC, vitaminA, vitaminD, vitaminE, magnesium, potassium, calcium,
                phosphorus, zinc, iodine, sodiumMilligrams, fiberGrams, false, false));
    }

    /**
     * Table key. Namespaced, lowercased, so a datapack override and the built-in table
     * agree on spelling regardless of how the registry id was cased at registration.
     */
    public static String key(Item item) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        return id == null ? "unknown" : normalise(id.toString());
    }

    private static String normalise(String registryPath) {
        return registryPath.toLowerCase(Locale.ROOT);
    }

    /**
     * Values for a registry path, or {@link Values#NONE}.
     *
     * <p>The testable and datapack-facing entry point — it needs no Minecraft registry, so a
     * datapack override and a unit test can both reach a row that {@link #lookup} cannot.
     */
    public static Values byKey(String registryPath) {
        String key = normalise(registryPath);
        // Datapack first, built-in second (D-028). The datapack is authoritative so that a
        // pack — or a generated Farmer's Delight dataset — can correct a built-in row without
        // this class being edited and recompiled.
        Values loaded = NutritionDataLoader.loaded(key);
        if (loaded != null) return loaded;
        return BY_ID.getOrDefault(key, Values.NONE);
    }

    /** Values for an item, or {@link Values#NONE} if it is not in the table. */
    public static Values lookup(Item item) {
        String itemKey = key(item);
        Values v = byKey(itemKey);
        // Row is one thing, derivation is two still-shorter: a food with no row anywhere may
        // still be derivable from the recipes that produce it (D-075). Order is deliberate —
        // datapack and built-in rows beat derivation, so an author's hand value is never
        // second-guessed by a recipe sum.
        if (!v.knowsAnything()) {
            Values derived = DerivedNutrition.lookup(item);
            if (derived != null) return derived;
        }
        if (!v.modelsFiber()) {
            Values withEstimate = withEstimatedFiber(item, v);
            if (withEstimate != null) return withEstimate;
        }
        if (!v.knowsAnything()) {
            ImmersiveHealth.LOGGER.debug("[ImmersiveHealth] No nutrition values for {} — contributes nothing.",
                    item);
        }
        return v;
    }

    /**
     * Fibre default for an unmeasured food, derived from what category of thing it is — or
     * {@code null} when nothing applies and the honest answer stays {@code NOT_MODELLED}.
     *
     * <p><b>These are estimates and are marked as such</b> (D-032). The built-in table measures 15
     * foods, so without a fallback the fibre reading sits near zero for nearly every meal and the
     * row is decoration. But a category average is a guess, and rendering a guess identically to a
     * measurement is the failure D-026 exists to prevent — an incomplete table silently becoming
     * a gameplay fact. So the returned row carries {@link Values#fiberEstimated()}, the panel
     * draws it in {@code NOT_MODELLED} grey and the tooltip prefixes it with {@code ≈}.
     *
     * <p>Deliberately does not overwrite a measured fibre value, and does not invent a fibre value
     * for a food with no category — {@code rotten_flesh} stays unmodelled rather than becoming
     * "probably some fibre".
     *
     * <p>The tag reads, and so the coverage caveat for this path, live in {@link #estimateFiber}.
     */
    private static Values withEstimatedFiber(Item item, Values v) {
        double estimate = estimateFiber(item);
        if (estimate < 0) return null;
        return new Values(v.protein(), v.carbohydrate(), v.fat(),
                v.iron(), v.folate(), v.b12(), v.thiamin(), v.vitaminC(), v.vitaminA(),
                v.vitaminD(), v.vitaminE(), v.magnesium(), v.potassium(), v.calcium(),
                v.phosphorus(), v.zinc(), v.iodine(),
                v.sodiumMilligrams(), estimate, true, v.derived());
    }

    /**
     * Grams of fibre for a food category, or -1 when no category applies.
     *
     * <p>Per-serving figures rather than per-100 g, because every macro column in this table is per
     * serving and a fibre figure on a different basis would not be comparable to the carbohydrate
     * sitting next to it. Each is the mean of the measured rows already carrying that tag, so the
     * estimate agrees with the table it stands in for rather than being plucked from nowhere:
     * vegetable 2.0 (measured members 0.8–2.8), fruit 2.0 (0.8–2.4), grain 2.5 (1.0–6.0).
     *
     * <p><b>All four tags are this mod's own</b> — see {@link ModTags}. {@code fibre_legume} ships
     * empty and has no agreed figure, so it is deliberately not consulted here rather than given a
     * guessed number; a pack that populates the tag can also ask for a figure.
     *
     * <p>The order is vegetable, fruit, grain. A food in two categories reads as the first that
     * matches: {@code chorus_fruit} and {@code melon_slice} are in both fruit and vegetable tags,
     * so they read as vegetable. Vegetable and fruit carry the same figure, so the choice is
     * invisible today.
     *
     * <p><b>Not unit testable, and honestly so.</b> Reading item tags needs bootstrapped Minecraft
     * registries, which is the same wall D-026 documents for {@link #Items}. The arithmetic and
     * the NOT_MODELLED contract are covered by tests; tag membership is registry data and is not
     * asserted here.
     */
    private static double estimateFiber(Item item) {
        // Tag membership is queried on an ItemStack: Item has no non-deprecated is(TagKey) in
        // 1.20.1 (Item#builtInRegistryHolder is deprecated and BuiltInRegistries.ITEM with it),
        // and ItemStack#is is the public, supported route. The holder's tags are bound once the
        // item registry is frozen, which is always the case by the time a player eats.
        ItemStack stack = item.getDefaultInstance();
        if (stack.is(ModTags.FIBRE_VEGETABLE)) return ESTIMATED_FIBRE_VEGETABLE;
        if (stack.is(ModTags.FIBRE_FRUIT)) return ESTIMATED_FIBRE_FRUIT;
        if (stack.is(ModTags.FIBRE_GRAIN)) return ESTIMATED_FIBRE_GRAIN;
        return -1;
    }
}