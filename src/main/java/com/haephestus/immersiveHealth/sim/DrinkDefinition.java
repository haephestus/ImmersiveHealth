package com.haephestus.immersiveHealth.sim;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A configurable drink: what it restores, how much of it is in the container, and how clean it is.
 *
 * <p><b>Design note — what "capacity" means here.</b> The request was for a per-item "how many
 * times you can drink from it". The two readings are a per-<i>stack</i> charge counter stored in
 * the item's NBT, or a per-<i>item-type</i> constant that just scales how much one drink gives.
 * This implements the <b>charge counter</b>, because the other reading cannot express water
 * purification at all: you cannot "purify" something that refills itself from a config value, and
 * the whole point of purification is that a container carries untreated water with it and has to
 * be processed somewhere. See {@link Purity}.
 *
 * <p>This class is immutable and lives in {@code sim} with no Forge imports so the whole parsing
 * and clamping story is testable in plain JUnit. The NBT charge bookkeeping that consumes these
 * definitions lives with the events, because it needs {@code ItemStack}.
 */
public final class DrinkDefinition {

    /** Resource-location-ish id of the item, used for lookup and for error messages. */
    public final String itemId;

    /**
     * Drinks remaining in the container. 0 means "not a container" — see
     * {@link #isContainer()}. Negative values are rejected at parse time.
     */
    public final int capacity;

    /** Hydration restored per drink, in the same units as {@code Hydration.drink}. */
    public final double hydration;

    /** Grams of each macro per drink. */
    public final double protein, carbohydrate, fat, fibre;

    /**
     * Per-micronutrient amounts per drink. Units are the nutrient's own store units: milligrams
     * for iron/folate/thiamin, micrograms for B12, grams for sodium. That inconsistency is
     * inherited from {@code Micronutrients} and is why the config keys are spelled out explicitly
     * rather than guessed.
     */
    public final Map<String, Double> micronutrients;

    /**
     * How clean the water is, 0..1. 1.0 is fully purified and skips the sickness roll entirely.
     *
     * <p>This is the seam that water purification plugs into. Right now the value comes only from
     * config, so a pack author can mark a custom item as "already purified" without any
     * purification mechanic existing yet. The intended progression is:
     * <pre>
     *   1. this field + config (done)          — "trust me, this is clean"
     *   2. a per-NBT purity value on containers — untreated water is 0.0, boiling raises it
     *   3. a treatment recipe / campfire action  — writes the value, consumes fuel and time
     *   4. weather / depth / source dependences  — stagnant &lt; running &lt; rain &lt; boiled
     * </pre>
     * Step 2 is the one that makes it a mechanic rather than a whitelist, and it is why
     * {@link #charges} is kept on the stack rather than in config.
     */
    public final double purity;

    /**
     * Optional item id this becomes when the last charge is drunk, e.g. an empty bottle.
     * Null means the container simply stops working at 0 charges.
     */
    public final String emptiesInto;

    /**
     * Optional potion id this must be, e.g. {@code "water"} — only meaningful for
     * {@code minecraft:potion} and its variants.
     *
     * <p><b>This field exists because of a real trap, not for flexibility.</b> In 1.20.1 every
     * drinkable potion is the <em>same item id</em>: {@code minecraft:potion}, with the variant in
     * NBT. So an item-id-only drink list containing {@code minecraft:potion} matches water,
     * healing, night vision and everything else — and a player who drinks a healing potion would
     * silently get 30 hydration and a sickness roll. Matching on id alone cannot tell them apart.
     *
     * <p>Kept as a plain string so this class stays free of Minecraft imports; resolving the id
     * against {@code PotionUtils} happens in {@code DrinkEffects}.
     */
    public final String potion;

    private DrinkDefinition(Builder b) {
        this.itemId = b.itemId;
        this.capacity = b.capacity;
        this.hydration = b.hydration;
        this.protein = b.protein;
        this.carbohydrate = b.carbohydrate;
        this.fat = b.fat;
        this.fibre = b.fibre;
        this.micronutrients = Collections.unmodifiableMap(new LinkedHashMap<>(b.micronutrients));
        this.purity = b.purity;
        this.emptiesInto = b.emptiesInto;
        this.potion = b.potion;
    }

    /** A capacity of 0 or 1 both mean "one drink and done"; 0 is treated as non-container. */
    public boolean isContainer() {
        return capacity > 1;
    }

    /** True if this drink is safe: fully purified and nothing to roll for. */
    public boolean isClean() {
        return purity >= 1.0;
    }

    /**
     * Sickness chance implied by this drink at a given base dirty-water chance.
     *
     * <p>Linear in impurity, not multiplicative, because the two knobs should be readable
     * independently: {@code baseChance} is "how risky is untreated water in this pack" and
     * {@code purity} is "how treated is this particular item". A multiplicative chain makes the
     * effective risk shrink quadratically and quietly, which is exactly the kind of tuning nobody
     * can reason about from the config file alone.
     */
    public double sicknessChance(double baseChance) {
        return baseChance * (1.0 - purity);
    }

    /**
     * The osmotic load this drink carries into the body water, in {@link BodyVolumes} units.
     *
     * <p>Derived from the drink's own composition: its sodium and potassium, and the sugar that
     * decides how much of the sodium is actually absorbed ({@link Electrolytes}). The keys are the
     * {@code Micronutrients} enum names, matching what {@link DrinkParser#normaliseMicroName}
     * writes — spelled as string literals so this class stays free of a capabilities dependency and
     * the parser stays the single place that maps the config vocabulary onto the model vocabulary.
     *
     * <p>Carbohydrate stands in for glucose: it is the SGLT1 carrier, and a drink's fast sugar is
     * the closest figure the config carries. A drink with none of the three returns 0.0, which is a
     * plain water drink and behaves exactly as it did before electrolytes landed.
     */
    public double soluteUnits() {
        return Electrolytes.soluteUnits(amount("SODIUM"), amount("POTASSIUM"), carbohydrate);
    }

    private double amount(String enumName) {
        Double v = micronutrients.get(enumName);
        return v == null ? 0.0 : v;
    }

    public static Builder builder(String itemId) {
        return new Builder(itemId);
    }

    /** Mutable builder; {@link #build()} is where clamping happens so callers cannot skip it. */
    public static final class Builder {
        private final String itemId;
        private int capacity;
        private double hydration;
        private double protein, carbohydrate, fat, fibre;
        private final Map<String, Double> micronutrients = new LinkedHashMap<>();
        private double purity;
        private String emptiesInto;
        private String potion;

        private Builder(String itemId) {
            this.itemId = itemId;
        }

        public Builder capacity(int v) { this.capacity = v; return this; }
        public Builder hydration(double v) { this.hydration = v; return this; }
        public Builder purity(double v) { this.purity = v; return this; }
        public Builder macros(double p, double c, double f, double fi) {
            this.protein = p; this.carbohydrate = c; this.fat = f; this.fibre = fi; return this;
        }
        public Builder micronutrient(String name, double amount) {
            this.micronutrients.put(name, amount); return this;
        }
        public Builder emptiesInto(String id) { this.emptiesInto = id; return this; }
        public Builder potion(String id) { this.potion = id; return this; }

        /**
         * Clamps every field into range. A negative amount is a config typo, not a request for
         * a withdrawal, so it is floored at 0 rather than being allowed to drain a player.
         *
         * <p>Clamping rather than throwing is deliberate. This is fed straight from a config file
         * that pack authors hand-edit, and a pack that ships a typo should degrade to "that drink
         * is a bit weak" rather than to a crash the first time the player picks it up. Malformed
         * <em>structure</em> is rejected earlier by the parser; this is only for out-of-range
         * numbers, which are recoverable.
         */
        public DrinkDefinition build() {
            capacity = Math.max(0, capacity);
            hydration = nonNeg(hydration);
            protein = nonNeg(protein);
            carbohydrate = nonNeg(carbohydrate);
            fat = nonNeg(fat);
            fibre = nonNeg(fibre);
            purity = unit(purity);
            micronutrients.replaceAll((k, v) -> nonNeg(v));
            return new DrinkDefinition(this);
        }

        /** NaN-safe floor at zero: plain {@code Math.max} propagates NaN, and a single NaN amount
         *  silently poisons every comparison it is later involved in. */
        private static double nonNeg(double v) {
            if (Double.isNaN(v)) return 0.0;
            return Math.max(0.0, v);
        }

        private static double unit(double v) {
            if (Double.isNaN(v)) return 0.0;
            return Math.max(0.0, Math.min(1.0, v));
        }
    }
}