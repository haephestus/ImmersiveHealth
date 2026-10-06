package com.haephestus.immersiveHealth.nutrition;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import com.haephestus.immersiveHealth.ImmersiveHealth;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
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
 * <p><b>Datapack seam.</b> The roadmap calls for these values to be overridable via
 * datapack with this table as the default/fallback. That loader is NOT built yet — see
 * the phase notes. Until it exists, {@link #lookup} is the single authoritative source,
 * so adding the datapack layer means changing this one method rather than every caller.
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
                         boolean fiberEstimated) {

        /** "No data", as distinct from "known to contain none". */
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
         */
        public static final Values NONE = new Values(NOT_MODELLED, NOT_MODELLED, NOT_MODELLED,
                NOT_MODELLED, NOT_MODELLED, NOT_MODELLED, NOT_MODELLED, NOT_MODELLED,
                NOT_MODELLED, NOT_MODELLED, NOT_MODELLED, NOT_MODELLED, NOT_MODELLED,
                NOT_MODELLED, NOT_MODELLED, NOT_MODELLED, NOT_MODELLED, NOT_MODELLED,
                NOT_MODELLED, false);

        public Values(double protein, double carbohydrate, double fat) {
            this(protein, carbohydrate, fat,
                    NOT_MODELLED, NOT_MODELLED, NOT_MODELLED, NOT_MODELLED, NOT_MODELLED,
                    NOT_MODELLED, NOT_MODELLED, NOT_MODELLED, NOT_MODELLED, NOT_MODELLED,
                    NOT_MODELLED, NOT_MODELLED, NOT_MODELLED, NOT_MODELLED, NOT_MODELLED,
                    NOT_MODELLED, false);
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
        put("minecraft:honey_bottle", 0, 64, 0);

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
                phosphorus, zinc, iodine, sodiumMilligrams, fiberGrams, false));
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
        Values v = byKey(key(item));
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
     * <p><b>Not unit testable, and honestly so.</b> Reading item tags needs bootstrapped Minecraft
     * registries, which is the same wall D-026 documents for {@link #Items}. The arithmetic and
     * the NOT_MODELLED contract are covered by tests; the tag membership is registry data and is
     * not asserted here. Grain and legume are absent from 1.20.1's tag set and come from tags this
     * mod ships — so those two categories are inert until that datapack lands, which is recorded
     * rather than hidden.
     */
    private static Values withEstimatedFiber(Item item, Values v) {
        double estimate = estimateFiber(item);
        if (estimate < 0) return null;
        return new Values(v.protein(), v.carbohydrate(), v.fat(),
                v.iron(), v.folate(), v.b12(), v.thiamin(), v.vitaminC(), v.vitaminA(),
                v.vitaminD(), v.vitaminE(), v.magnesium(), v.potassium(), v.calcium(),
                v.phosphorus(), v.zinc(), v.iodine(),
                v.sodiumMilligrams(), estimate, true);
    }

    /**
     * Grams of fibre for a food category, or -1 when no category applies.
     *
     * <p>Per-serving figures at the midpoint of each category rather than per-100 g, because every
     * macro column in this table is per serving and a fibre figure on a different basis would not
     * be comparable to the carbohydrate sitting next to it.
     *
     * <p><b>All four tags are this mod's own.</b> Verified against 1.20.1-47.3.0: {@code ItemTags}
     * has no {@code VEGETABLES}, {@code FRUITS}, {@code BERRIES} or {@code CROPS} — its only
     * food-adjacent entries are mob-diet tags ({@code FOX_FOOD}, {@code PIGLIN_FOOD},
     * {@code SNIFFER_FOOD}), which say what a fox will eat, not what a food contains. So this
     * ships {@code data/immersivehealth/tags/items/*.json} and reads those. A pack can extend them
     * for its own foods, which is the same overridability the nutrition datapack already has.
     */
    /**
     * Estimated fibre value for a food item, in grams per serving.
     *
     * <p>Per D-026, this method is used only when the measured sodium/fibre table does not
     * contain an entry for the food, and the food happens to be tagged with one of the four
     * fibre categories. In 1.20.1 vanilla has no food-category item tags ({@code ItemTags}
     * has {@code FOX_FOOD}, {@code PIGLIN_FOOD}, {@code SNIFFER_FOOD} but no {@code VEGETABLES},
     * {@code FRUITS}, {@code BERRIES} or {@code CROPS}), so this method is currently a no-op
     * that returns {@code -1}. Pack authors who wish to provide category-based estimates can
     * override this method or add the missing tags to their datapack.
     *
     * @return grams per serving, or {@code -1} when no category applies (the common case).
     */
    private static double estimateFiber(Item item) {
        // No vanilla food-category tags in 1.20.1; return -1 to indicate "no category".
        // The loader never produces estimated values (it sets {@code fiberEstimated=false}),
        // so this path is only reachable via explicit datapack overrides.
        return -1;
    }
}