package com.haephestus.immersiveHealth.capabilities;

import java.util.EnumMap;
import java.util.Map;

import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.util.INBTSerializable;

/**
 * Per-player MICRONUTRIENT state — the vitamins and minerals that
 * {@link Nutrition} does not cover.
 *
 * <p>Why this is a separate capability rather than four more fields on
 * {@code Nutrition}: the macronutrients are <em>fuel</em>, tracked in grams,
 * depleted in a strict order, and the whole starvation model is about which one
 * is currently being burned. The micronutrients are not fuel at all — they are
 * cofactors, there is no "next one to burn", they are required in trace
 * amounts, and deficiency is a <em>specific syndrome per nutrient</em>, not a
 * shared "you are hungry" flag. Iron and folate both cause anaemia but by
 * different mechanisms and with different panels; B12 causes anaemia
<em>and</em> neuropathy; thiamin causes neither and instead causes
 * encephalopathy. Folding them into one pool would throw away the only
 * interesting part.
 *
 * <p>Tracked in <strong>milligrams</strong> for the fourteen stores that are genuinely trace
 * quantities, with two documented exceptions carried by {@link Micronutrient#unit()} rather
 * than by a second class: B12 is in micrograms (its real daily requirement is ~2.4 ug, so a
 * milligram label would format a <em>full</em> store as {@code 0.0} and read as empty) and
 * sodium is in grams (its store is tens of grams, so milligrams would read {@code 60000} next
 * to iron's {@code 18.0}). The mixed-unit alternative — one unit for all fifteen — was
 * rejected: two units across fifteen fields is a per-field conversion bug waiting to happen,
 * and {@code unit()} is already per-field, so the alternative is a label nobody can forget to
 * update. Vitamin C joined the milligram stores with nothing to declare: a 90 mg store reads
 * next to iron's 18.0 without needing its own unit. Vitamin A is stored in mg of RAE (900 ug
 * RAE is the adult RDA); the ug figures in the food table convert to mg at the boundary, and
 * the panel and tooltip keep the mg formatting every other vitamin already uses. Vitamins D
 * and E are milligram stores too (D is 15 ug = 0.015 mg of the day's requirement; E is 15 mg).
 * The six minerals that graduated in D-042 — magnesium, potassium, calcium, phosphorus, zinc
 * and iodine — are all plain milligram stores; iodine's 0.15 mg RDA is small the way B12's is,
 * but 0.15 still formats legibly under the mg label, so no second unit is needed for it.
 *
 * <p><b>These stores have three consumers.</b> They are drained every tick and credited
 * from food by {@code NutritionEvents}, they persist, and the examination table and nutrition
 * panel display them. They act on the body through the D-060 ledger — each deficiency
 * presents its syndrome as debuffs (D-044) — through the spending paths that charge a store
 * outright (bone healing spends calcium and vitamin D), and since D-063 through the intake
 * gate: {@link #macroAbsorptionFactor} scales what a deficient body takes up. What remains
 * open is a per-store effect the syndrome ladder does not already carry, and starting one
 * here would be the second, parallel effect path D-060 forbids — so it is not started.
 *
 * <p>Saved to disk via {@link #saveNBTData} / {@link #loadNBTData}, exactly as
 * {@link Nutrition} is.
 */
public class Micronutrients implements INBTSerializable<CompoundTag> {

    // --- baseline maxima (milligrams) ---
    //
    // Compile-time defaults, same reasoning as Nutrition.DEFAULT_MAX_*: this class is a
    // pure value object that must construct in a JUnit test with no Forge config context
    // loaded, so the live config is applied once at attach time by MicronutrientProvider.
    //
    // Iron, thiamin and vitamin A are the adult RDAs (8 mg iron for men is commonly rounded to
    // 18 mg from the premenopausal-women's figure; 1.2 mg thiamin; 900 ug RAE vitamin A).
    // Folate is 400mcg DFE and B12 is 2.4mcg, expressed in mg. The minerals are adult RDAs too:
    // magnesium 400 mg, potassium 3400 mg (the male figure; 2600 mg is the female one),
    // calcium 1000 mg, phosphorus 700 mg, zinc 11 mg, iodine 150 ug = 0.15 mg.
    public static final double DEFAULT_MAX_IRON = 18.0;
    public static final double DEFAULT_MAX_FOLATE = 0.4;
    public static final double DEFAULT_MAX_B12 = 0.0024;
    public static final double DEFAULT_MAX_THIAMIN = 1.2;

    /**
     * Magnesium store capacity, in milligrams. 400 mg is the adult RDA. The mineral page's
     * anchor is wheat (126 mg per serving), with meat, fish, beetroot and the berry pair all
     * real sources — this is the least scarce of the six minerals (D-042).
     */
    public static final double DEFAULT_MAX_MAGNESIUM = 400.0;

    /**
     * Potassium store capacity, in milligrams. 3400 mg is the adult male RDA (2600 mg is the
     * female figure; one number is taken, same as every other single-figure store here). The
     * potato is the anchor of its food column (421 mg per serving). Deficiency-only even
     * though real hyperkalaemia is dangerous: that is a clinical-state condition — kidney
     * failure, supplements, crush injuries — not a store level vanilla food can reach.
     */
    public static final double DEFAULT_MAX_POTASSIUM = 3400.0;

    /**
     * Calcium store capacity, in milligrams. 1000 mg is the adult RDA. Egg (56 mg), cake
     * (190 mg) and the dairy-less bread (84 mg) are the real sources in the vanilla set; the
     * classic calcium story — milk and cheese — requires a modded dairy food, which is a
     * datapack compat note recorded in D-042 rather than a hole here.
     */
    public static final double DEFAULT_MAX_CALCIUM = 1000.0;

    /**
     * Phosphorus store capacity, in milligrams. 700 mg is the adult RDA. Almost every
     * protein row carries a real figure (beef 194, egg 198), because phosphorus is the one
     * mineral whose food column is the meat itself — see D-042.
     */
    public static final double DEFAULT_MAX_PHOSPHORUS = 700.0;

    /**
     * Zinc store capacity, in milligrams. 11 mg is the adult RDA. Cooked beef (7 mg) and
     * the grains (wheat 2.6, bread 0.7) are the sources; produce is small but real.
     */
    public static final double DEFAULT_MAX_ZINC = 11.0;

    /**
     * Iodine store capacity, in milligrams. 0.15 mg (150 ug) is the adult RDA.
     *
     * <p><b>Flagged, like vitamin E: vanilla food coverage is the sea-fish rows only.</b>
     * Cod and cooked cod carry 0.1 mg, salmon and cooked salmon 0.03, egg 0.02 — and every
     * other row is deliberately NOT_MODELLED, because terrestrial food iodine is a soil story
     * this table will not guess at (D-026 would call a guessed zero a lie). A vanilla diet
     * without fish reads deficient in iodine by design; datapack compat food (seaweed,
     * iodized bread, dairy) is the expected fix, same mechanism as D-041's E.
     */
    public static final double DEFAULT_MAX_IODINE = 0.15;

    /**
     * Vitamin C store capacity, in milligrams.
     *
     * <p>90 mg is the adult RDA (75 mg is the female figure). One number, same as iron and
     * thiamin take one number: a per-sex pool would be a second config knob for a store whose
     * only observable behaviour is "empty or not".
     *
     * <p>The depth is a <b>game timescale</b> choice, not a physiological one, and it is more
     * openly so than the others. A real body's vitamin C reserve runs dry in about a month of
     * zero intake and scurvy follows weeks later; at {@link #BASE_VITAMIN_C_DRAIN} this pool is
     * empty in three Minecraft days, so the deficiency is reachable inside one play session of
     * neglect. That is the whole reason {@link #DEFICIENCY_ONSET} exists.
     */
    public static final double DEFAULT_MAX_VITAMIN_C = 90.0;

    /**
     * Vitamin A store capacity, in milligrams of RAE (retinol activity equivalents).
     *
     * <p>0.9 mg is the adult RDA expressed in mg of RAE (900 ug RAE). The food table stores
     * ug RAE and converts to mg at the boundary, so the store reads next to the other vitamins
     * without a second unit.
     *
     * <p>Two things a real nutritionist would object to, decided here because the game is the
     * point: (1) real vitamin A is fat-soluble and the liver holds weeks of reserve, while this
     * store runs dry in three days like every other pool — the drain is a game-timescale balance
     * number, the same openly-compressed choice vitamin C and thiamin already make; (2) real
     * preformed retinol accumulates to toxicity (polar-bear liver is the classic), but every
     * food column this store reads is provitamin-A carotene — carrots, pumpkin, melon — which
     * the body converts on demand and which is benign in excess, so a toxicity ceiling would be
     * modelling a poisoning vanilla cannot deliver. Deficiency-only store, like the rest.
     */
    public static final double DEFAULT_MAX_VITAMIN_A = 0.9;

    /**
     * Vitamin D store capacity, in milligrams.
     *
     * <p>0.015 mg is the adult RDA expressed in mg (15 ug; 600 IU is the vitamin's own unit,
     * deliberately not introduced — this mod does not model a fourth unit). Like vitamin A,
     * real D is fat-soluble with a weeks-long reserve; the three-day drain is the same
     * game-timescale compromise.
     *
     * <p><b>Sunlight, not a food column, is this store's source.</b> D is the one nutrient whose
     * vanilla supply is genuinely environmental: the food table carries almost nothing (fatty
     * fish only, and below most rows' rounding), and the intake path credits daylight instead —
     * see {@link #BASE_VITAMIN_D_SUNLIGHT} and {@code NutritionEvents}. That is what makes it a
     * store a player can act on: an indoor diet drains it, and being outdoors in day, under open
     * sky, not in rain, refills it.
     */
    public static final double DEFAULT_MAX_VITAMIN_D = 0.015;

    /**
     * Vitamin E store capacity, in milligrams.
     *
     * <p>15 mg is the adult RDA. Deficiency-only like every store here — real E has a toxicity
     * ceiling measured in hundreds of milligrams, unreachable by eating this mod's vanilla set.
     *
     * <p><b>Flagged: vanilla food coverage of E is berries only.</b> Sweet berries (and glow
     * berries, which inherit them) are the composition table's only E sources; every other row
     * is NOT_MODELLED, because asserting zero for wheat, egg or meat would be the D-026 lie.
     * That means a vanilla diet that never eats berries reads deficient in E by design. The
     * deliberate fix is outside this mod's vanilla table: Farmer's Delight and butchery-mod
     * foods are expected to carry E (and D) through datapack nutrition files once those
     * compat packs land — see D-041.
     */
    public static final double DEFAULT_MAX_VITAMIN_E = 15.0;

    /**
     * Sodium store capacity, in GRAMS — the one micronutrient not tracked in milligrams.
     *
     * <p>Grams because the number is large: total-body sodium in an adult is roughly 60-100 g, so
     * a milligram store would read {@code 60000} and be unreadable next to iron's {@code 18.0}.
     * The {@link Micronutrient#unit()} accessor already exists precisely so this can differ per
     * nutrient, and B12 was already the odd one out in micrograms.
     *
     * <p><b>This is the exchangeable pool, not total-body sodium</b>, which is a real
     * distinction rather than a fudge: a large share of body sodium sits in bone and skin and is
     * not readily mobilised. It is also game-tunable by design — like every other pool here it is
     * sized so that running out is observable inside one play session rather than on a
     * real-world timescale.
     */
    public static final double DEFAULT_MAX_SODIUM = 60.0;

    // --- per-tick drain (milligrams/tick at rest) ---
    //
    // Each default is exactly (its pool / 72000 ticks). 72000 ticks is three Minecraft
    // days at 24000 ticks/day, so a full store runs dry in three days of total absence of
    // the nutrient, and — see DEFICIENCY_ONSET — deficiency begins at 0.8 of that, about
    // 2.4 days in.
    //
    // These are deliberately much faster than the macronutrient drains relative to their
    // own pools. That is not a balance choice so much as a consequence of doing the
    // arithmetic honestly: real body stores for these nutrients last weeks to years, which
    // in game would mean a deficiency that a player could never realistically observe. The
    // macronutrient pools are sized so a full body is 7.5 full repairs; these pools are
    // sized so a deficiency is reachable inside one play session of neglect.
    public static final double BASE_IRON_DRAIN = 0.00025;      // 18.0 / 72000
    public static final double BASE_FOLATE_DRAIN = 0.000005555555; // 0.4 / 72000
    public static final double BASE_B12_DRAIN = 0.000000033333333; // 0.0024 / 72000
    public static final double BASE_THIAMIN_DRAIN = 0.000016666666; // 1.2 / 72000

    /**
     * Magnesium lost per tick, milligrams. Same pool/72000 convention as every other store:
     * three days without a magnesium source reaches the deficiency threshold. The real body
     * holds far more — this is the game-timescale choice every pool here makes explicitly.
     */
    public static final double BASE_MAGNESIUM_DRAIN = 0.005555555556; // 400.0 / 72000

    /**
     * Potassium lost per tick, milligrams. Same pool/72000 convention. The largest drain in
     * the milligram stores — 3400/72000 per tick — simply because the pool is the largest;
     * the two-and-a-half-day deficiency story is identical to every other store.
     */
    public static final double BASE_POTASSIUM_DRAIN = 0.047222222222; // 3400.0 / 72000

    /**
     * Calcium lost per tick, milligrams. Same pool/72000 convention.
     */
    public static final double BASE_CALCIUM_DRAIN = 0.013888888889; // 1000.0 / 72000

    /**
     * Phosphorus lost per tick, milligrams. Same pool/72000 convention.
     */
    public static final double BASE_PHOSPHORUS_DRAIN = 0.009722222222; // 700.0 / 72000

    /**
     * Zinc lost per tick, milligrams. Same pool/72000 convention.
     */
    public static final double BASE_ZINC_DRAIN = 0.000152777778; // 11.0 / 72000

    /**
     * Iodine lost per tick, milligrams. Same pool/72000 convention, and the flagged
     * consequence: a no-fish diet drains the 0.15 mg store to deficiency in three days,
     * exactly as D-041's vitamin E did for a no-berry diet.
     */
    public static final double BASE_IODINE_DRAIN = 0.00000208333333; // 0.15 / 72000

    /**
     * Vitamin C lost per tick, milligrams. Same pool/72000 convention as every other store here,
     * so a
     * body with no dietary vitamin C at all reaches the deficiency threshold in about two and a
     * half days.
     *
     * <p>Worth stating why this is not modelled as a build-up-then-plateau: vitamin C is
     * water-soluble and the body does <em>not</em> stockpile it, so intake has to keep pace with
     * loss continuously. A store that only fell when you stopped eating fruit entirely would make
     * scurvy a state you have to work at; this way, a diet with no fruit in it gets there.
     */
    public static final double BASE_VITAMIN_C_DRAIN = 0.00125;     // 90.0 / 72000

    /**
     * Vitamin A lost per tick, milligrams of RAE. Same pool/72000 convention as every other
     * store here, so a diet with no produce or offal in it reaches the deficiency threshold
     * in about two and a half days. The real body stores weeks of fat-soluble A; this is the
     * game-timescale choice DEFAULT_MAX_VITAMIN_A records.
     */
    public static final double BASE_VITAMIN_A_DRAIN = 0.0000125;   // 0.9 / 72000

    /**
     * Vitamin D lost per tick, milligrams. Same pool/72000 convention as every other store, so
     * an indoor-only body — no daylight credit, see {@link #BASE_VITAMIN_D_SUNLIGHT} — reaches
     * the deficiency threshold in about two and a half days.
     */
    public static final double BASE_VITAMIN_D_DRAIN = 0.000000208333333; // 0.015 / 72000

    /**
     * Vitamin D gained per tick while the player is in real daylight, milligrams.
     *
     * <p>Three times the drain: half a day of direct sun roughly balances a full day's drain,
     * and a full day outdoors tops the store from empty — the balance intent is that sunlight
     * is a real cure, but not an instant one, and that a player who cannot be in daylight
     * (caves, night, rain, winter builds) pays for it. The value is a game-timescale balance
     * guess, configurable like every other rate.
     *
     * <p>Applied per tick by {@code NutritionEvents} only when the player is in day, under open
     * sky, and not in rain — clouds block the UV dose that makes the vitamin.
     */
    public static final double BASE_VITAMIN_D_SUNLIGHT = 3 * BASE_VITAMIN_D_DRAIN;

    /**
     * Vitamin E lost per tick, milligrams. Same pool/72000 convention as every other store.
     * Because vanilla food carries E only on sweet/glow berries (D-041), a diet without them
     * drains this store to deficiency in three days — the committed, flagged consequence of
     * graduating E ahead of its modded food supply.
     */
    public static final double BASE_VITAMIN_E_DRAIN = 0.000208333333; // 15.0 / 72000

    /**
     * Sodium lost per tick, grams. Same pool/72000 convention as every other store here, so a body with
     * no dietary sodium at all reaches the deficiency threshold in about two and a half days.
     *
     * <p>Sodium is unusual in that <b>excretion continues regardless of intake</b> — the body
     * does not stop losing sodium because it has stopped eating it, which is exactly why a
     * salt-free diet produces hyponatraemia over days rather than never. Modelling it as a
     * draining store rather than a build-only accumulation is what makes that true here.
     */
    public static final double BASE_SODIUM_DRAIN = 0.000833333333; // 60.0 / 72000

    /**
     * Fraction of a pool still present at which deficiency begins.
     *
     * <p>Below this, {@link #deficiencySeverity} ramps linearly from 0 to 1 as the store
     * empties. A boolean would have been simpler and worse: anaemia and cold intolerance
     * are the kind of effect that should worsen as the store empties, not switch on, and
     * the blood panel has to show "how bad", not just "yes".
     */
    public static final double DEFICIENCY_ONSET = 0.2;

    private final Map<Micronutrient, Double> amounts = new EnumMap<>(Micronutrient.class);
    private final Map<Micronutrient, Double> maxima = new EnumMap<>(Micronutrient.class);

    /**
     * Per-instance toxicity ceilings, as fractions of capacity.
     *
     * <p>An instance field rather than read straight off {@link Micronutrient#toxicityCeiling()}
     * for the same reason {@code maxima} is a field: config has to be able to move it, the value
     * object has to construct in a unit test with no Forge context, and a live config edit should
     * take effect without a recompile. The enum constant is only the default.
     */
    private final Map<Micronutrient, Double> ceilings = new EnumMap<>(Micronutrient.class);

    public Micronutrients() {
        for (Micronutrient n : Micronutrient.values()) {
            this.amounts.put(n, n.defaultMax());
            this.maxima.put(n, n.defaultMax());
            this.ceilings.put(n, n.toxicityCeiling());
        }
    }

    // --- getters ---

    public double get(Micronutrient n) { return this.amounts.get(n); }

    public double getMax(Micronutrient n) { return this.maxima.get(n); }

    /** Fraction of capacity above which this nutrient is harmful. See D-031. */
    public double getToxicityCeiling(Micronutrient n) { return this.ceilings.get(n); }

    /** Store as a fraction of capacity, 0..1. */
    public double fraction(Micronutrient n) {
        double max = this.maxima.get(n);
        return max <= 0 ? 0 : this.amounts.get(n) / max;
    }

    // --- setters (clamped) ---

    public void set(Micronutrient n, double amount) {
        this.amounts.put(n, Math.max(0, Math.min(this.maxima.get(n), amount)));
    }

    public void setMax(Micronutrient n, double max) {
        double clamped = Math.max(0, max);
        this.maxima.put(n, clamped);
        // Clamp the value down rather than leaving it floating above a shrunken pool —
        // same reason Nutrition's setMaxProtein does this.
        this.amounts.put(n, Math.min(this.amounts.get(n), clamped));
    }

    /**
     * Moves a nutrient's safe ceiling, as a fraction of capacity, clamped to 0..1.
     *
     * <p>Does <b>not</b> clamp the current amount. A ceiling is where harm begins, not a limit
     * on what the body can hold — lowering it turns a healthy store into a dangerous one on the
     * next read, which is the correct outcome: the config said this amount is now too much, and
     * the body did not shrink to comply.
     */
    public void setToxicityCeiling(Micronutrient n, double ceiling) {
        this.ceilings.put(n, Math.max(0, Math.min(1.0, ceiling)));
    }

    // --- drains ---

    /**
     * Drains one nutrient by its supplied per-tick rate.
     *
     * <p><b>Per nutrient, not one positional call.</b> This was {@code drainBase}, taking iron,
     * folate, B12, thiamin and sodium as five doubles in that order — the shape
     * {@link Nutrition#drainBase} still has for its three pools. Vitamins cannot be done that
     * way: five doubles in three different store units (mg, mg, mg, mg, g), where the next
     * nutrient added would make it six, is a swap the compiler will not catch. Naming the
     * nutrient at the call site means a new nutrient costs one line instead of a signature, and
     * there is no argument order left to get wrong.
     *
     * <p>Rates are arguments rather than the {@code BASE_*} fields for the same reason
     * {@link Nutrition#drainBase} takes them: this class must never read
     * {@link com.haephestus.immersiveHealth.config.IHConfig}, because it has to construct
     * in a plain unit test and because a config edit should take effect on the next tick
     * rather than at the next player join.
     *
     * <p>Called once per player tick by {@code NutritionEvents}, alongside the macro
     * drain. The original {@code drainBase} was written before that call existed, with a
     * comment recording that nobody invoked it — kept in this project's history because a
     * drain that is never invoked looks identical to a drain that does not work, and that
     * distinction is invisible from the call site.
     *
     * @param n    which store to drain
     * @param rate change per tick, in {@code n}'s own store unit (mg for iron, folate, B12,
     *             vitamin C, vitamin A, vitamin D, vitamin E, magnesium, potassium, calcium,
     *             phosphorus, zinc and iodine; g for sodium). A negative rate is treated as zero rather
     *             than as a fill, so a mis-signed config value cannot quietly refill a store
     *             on every tick.
     */
    public void drain(Micronutrient n, double rate) {
        this.amounts.put(n, Math.max(0, this.amounts.get(n) - Math.max(0, rate)));
    }

    /**
     * Takes a fixed amount out of a store and returns what was actually taken.
     *
     * <p>The counterpart to {@link Nutrition#spendProteinForHealing}, for the same reason that
     * exists: a consumer needs to be able to say "this repair costs X of this nutrient" and
     * learn how much of it the pool could actually pay, not merely that it could not. Charging
     * the requested amount when the store is short would silently invent nutrient the body
     * never had, and a caller that cannot tell the difference cannot bill the work it did.
     *
     * <p>Unlike {@link #drain}, which takes one tick's contribution and is called with a
     * config rate, this takes an amount the caller derived from work being done — so it
     * returns the amount taken rather than the store's new value.
     *
     * @param n      which store to charge, in {@code n}'s own unit
     * @param amount amount to take; a negative amount is treated as zero
     * @return the amount actually removed, 0 when the store is empty
     */
    public double spend(Micronutrient n, double amount) {
        double requested = Math.max(0, amount);
        double taken = Math.min(this.amounts.get(n), requested);
        this.amounts.put(n, this.amounts.get(n) - taken);
        return taken;
    }

    // --- intake ---

    /**
     * Adds a nutrient to its store, in that nutrient's own unit ({@code milligrams} for every
     * nutrient today; sodium's callers pass grams because sodium is stored in grams).
     *
     * <p>Credited by {@code NutritionEvents.addMicronutrients} when a food is eaten and by
     * {@code DrinkEffects} when a configured drink is drunk, both of which read the food
     * composition table first and skip any column that is
     * {@link com.haephestus.immersiveHealth.nutrition.NutritionValues.Values#NOT_MODELLED}.
     * The skip is the load-bearing part: a food nobody has measured must credit nothing, not
     * zero, so an incomplete table can never make a body look fed.
     */
    public void add(Micronutrient n, double milligrams) {
        this.amounts.put(n, Math.min(this.maxima.get(n), this.amounts.get(n) + Math.max(0, milligrams)));
    }

    // --- deficiency scoring ---

    /**
     * How deficient this nutrient is, 0 (healthy) to 1 (completely depleted).
     *
     * <p>Flat zero at or above {@link #DEFICIENCY_ONSET} of the pool, then linear to 1 as
     * the store empties. Returns a ramp rather than a boolean so that effects can scale
     * with how bad it is — "tired" at 0.3 and "cannot stand" at 0.9 are the same system.
     */
    public double deficiencySeverity(Micronutrient n) {
        double f = fraction(n);
        if (f >= DEFICIENCY_ONSET) return 0.0;
        return 1.0 - (f / DEFICIENCY_ONSET);
    }

    /**
     * How far <em>above</em> its safe ceiling this nutrient is, 0 to 1.
     *
     * <p>The mirror of {@link #deficiencySeverity}, and 0 for every nutrient whose ceiling is
     * {@code 1.0} — which is iron, folate, B12, thiamin, vitamin C, vitamin A, vitamin D,
     * vitamin E, magnesium, potassium, calcium, phosphorus, zinc and iodine. Those fourteen
     * are deficiency-only: the store clamps at its own capacity, the water-soluble vitamins
     * are excreted rather than accumulated, vitamin A's only vanilla
     * sources are provitamin-A carotene, which is benign in excess, and the minerals' real
     * excesses (hyperkalaemia, calcification) are clinical-state conditions, not store levels
     * vanilla food can reach — so there is no upper bound
     * a player can reach by eating. Sodium is the exception, and it is the reason this method
     * exists: hypernatraemia is as real as hyponatraemia and points the other way.
     *
     * <p>Additive rather than a replacement. {@link #deficiencySeverity} keeps its exact
     * behaviour and its tests for all fifteen nutrients; a body can also be wrong at both ends at
     * once, which is why {@link #worstDisturbance} takes the max of the two rather than choosing.
     */
    public double excessSeverity(Micronutrient n) {
        double ceiling = this.ceilings.get(n);
        if (ceiling >= 1.0) return 0.0;                       // non-toxic: never excess
        double f = fraction(n);
        if (f <= ceiling) return 0.0;
        double span = 1.0 - ceiling;
        return span <= 0 ? 1.0 : Math.min(1.0, (f - ceiling) / span);
    }

    /** True when this nutrient's store is above its safe ceiling. */
    public boolean isExcessive(Micronutrient n) {
        return excessSeverity(n) > 0.0;
    }

    public boolean isDeficient(Micronutrient n) {
        return deficiencySeverity(n) > 0.0;
    }

    /** True when this nutrient is wrong at either end. */
    public boolean isAbnormal(Micronutrient n) {
        return isDeficient(n) || isExcessive(n);
    }

    /** Worst deficiency across all fifteen, 0..1. For a single headline readout. */
    public double worstDeficiency() {
        double worst = 0.0;
        for (Micronutrient n : Micronutrient.values()) {
            worst = Math.max(worst, deficiencySeverity(n));
        }
        return worst;
    }

    /** Worst excess across all fifteen, 0..1. */
    public double worstExcess() {
        double worst = 0.0;
        for (Micronutrient n : Micronutrient.values()) {
            worst = Math.max(worst, excessSeverity(n));
        }
        return worst;
    }

    /**
     * The single worst thing wrong with this body's micronutrients, 0..1.
     *
     * <p>This — not {@link #worstDeficiency} — is what a headline readout should report. A body
     * with dangerous sodium and healthy iron is not a healthy body, and a panel whose summary
     * line only looked at deficiency would say it was fine.
     */
    public double worstDisturbance() {
        return Math.max(worstDeficiency(), worstExcess());
    }

    // --- absorption gate (D-063) ---

    /**
     * What fraction of a meal's macronutrients this body can actually take up, 0..1 —
     * the "silent hunger" half of D-063.
     *
     * <p><b>The worst hole is the hole the meal leaks through.</b> This reads
     * {@link #worstDeficiency()} rather than a curated "metabolic cofactor" list: a curated
     * list would be a second, unvalidated estimate of the same quantity, and it is already the
     * number the panel's summary line reports, so one read means one number everywhere.
     *
     * <p><b>Macronutrients only.</b> The micronutrient credit in
     * {@code NutritionEvents.addMicronutrients} is deliberately left unscaled: a body short of
     * B1 has to be able to fix that by eating B1, and gating vitamins on vitamin deficiency
     * would make the shortfall self-sealing. That also keeps D-008's no-spiral promise honest —
     * the gate slows a refill, it never blocks eating and never empties a store the food was
     * meant to fill.
     *
     * <p><b>{@code drag} comes in as an argument, not read from config here.</b> Same reason
     * every other balance number in this package is passed in: this class must construct in a
     * JUnit test with no Forge config context loaded. It is explicitly <b>not</b>
     * {@code micronutrientSymptomStrength} — muting a presentation must not feed the body
     * better (D-063), so the two are separate knobs with separate names.
     *
     * <p>The shape is D-010's: a derived factor, hard-bounded rather than open-ended, with the
     * balance number supplied by config. What is gated is this project's <em>nutrient</em>
     * intake path, not D-010's damage absorption — see D-063's amendment.
     *
     * @param drag what a fully depleted store costs, 0..1; {@code <= 0} disables the gate
     * @return 1.0 for a body with nothing deficient, down to {@code 1 - drag} at worst
     */
    public double macroAbsorptionFactor(double drag) {
        if (!(drag > 0)) return 1.0;
        return Math.max(0.0, 1.0 - drag * worstDeficiency());
    }

    // --- NBT ---

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        saveNBTData(tag);
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag nbt) {
        loadNBTData(nbt);
    }

    public void saveNBTData(CompoundTag tag) {
        for (Micronutrient n : Micronutrient.values()) {
            tag.putDouble(n.name(), this.amounts.get(n));
            tag.putDouble("max_" + n.name(), this.maxima.get(n));
            tag.putDouble("ceil_" + n.name(), this.ceilings.get(n));
        }
    }

    public void loadNBTData(CompoundTag tag) {
        // Maxima first so the value clamps are against the maxima this tag declares, and
        // every line goes through the clamping setter. Assigning the map directly would let
        // a tag written before a pool-depth rebalance load above its own new max forever.
        //
        // A tag missing a nutrient means "full", not "empty" — same reasoning as
        // Nutrition.loadNBTData: a fresh world or an older version must not load as a
        // body that is already anaemic.
        //
        // A missing ceiling falls back to the enum default for the same reason: a tag written
        // before sodium existed must not load sodium as non-toxic just because the key is absent.
        for (Micronutrient n : Micronutrient.values()) {
            String maxKey = "max_" + n.name();
            if (tag.contains(maxKey)) {
                setMax(n, tag.getDouble(maxKey));
            }
            String ceilKey = "ceil_" + n.name();
            setToxicityCeiling(n, tag.contains(ceilKey)
                    ? tag.getDouble(ceilKey)
                    : n.toxicityCeiling());
            set(n, tag.contains(n.name()) ? tag.getDouble(n.name()) : getMax(n));
        }
    }

    // ---- transfer ----

    /**
     * Deep copy of all values and maxima.
     *
     * <p>Used on death, for the same reason {@link Nutrition#copyFrom} is: micronutrient
     * stores are metabolic state, not injuries, and respawning full would make death a free
     * refill of every deficiency the starvation model is about to kill you for.
     */
    public void copyFrom(Micronutrients other) {
        for (Micronutrient n : Micronutrient.values()) {
            setMax(n, other.getMax(n));
            setToxicityCeiling(n, other.getToxicityCeiling(n));
            set(n, other.get(n));
        }
    }

    /**
     * The micronutrients this capability tracks, with their baselines and the
     * deficiency each one causes.
     *
     * <p>The {@link #syndrome} text is what the pathological examination table renders, so
     * it lives next to the number rather than in a lang file — a deficiency name is
     * clinical vocabulary, not a translatable UI string, and translating it would let a
     * translator render "iron deficiency" as something that no longer names a syndrome.
     */
    public enum Micronutrient {
        IRON("Iron", DEFAULT_MAX_IRON, "mg", "Anaemia: tissue hypoxia, lethargy, pallor"),
        FOLATE("Folate", DEFAULT_MAX_FOLATE, "mg", "Megaloblastic anaemia"),
        // Micrograms, not milligrams. B12's requirement is ~2.4 ug, so its stored amount in mg is
        // 0.0024 — which rounds to "0.0" under any sane milligram format and reads as an empty
        // store rather than a full one. Folate stays in mg (0.4 mg is comfortably legible);
        // converting it to ug would make the number smaller for no gain.
        B12("Vitamin B12", DEFAULT_MAX_B12, "µg", "Megaloblastic anaemia and neuropathy"),
        THIAMIN("Vitamin B1", DEFAULT_MAX_THIAMIN, "mg", "Peripheral neuropathy; encephalopathy"),

        /**
         * Magnesium — the first mineral to graduate out of the page-2 placeholders (D-042).
         *
         * <p>400 mg milligram store, deficiency-only. Its food column is the broadest of the
         * six minerals: wheat is the anchor (126 mg per serving), and meat, fish, beetroot,
         * potato and the berry pair all carry real figures, so a player who eats anything
         * green or grainy keeps this store up without thinking about it. That is the point of
         * graduating it: magnesium scarcity is the mineral page's easy story, and giving it a
         * store first means the page-2 bars stop being pure placeholder.
         */
        MAGNESIUM("Magnesium", DEFAULT_MAX_MAGNESIUM, "mg",
                "Muscle cramps, fatigue and arrhythmia"),

        /**
         * Potassium — the second mineral to graduate (D-042), and the largest store in the
         * set. 3400 mg at the male RDA; the potato is its anchor (421 mg per serving), with
         * the produce rows and fish all carrying real figures.
         *
         * <p>Deficiency-only even though real hyperkalaemia is lethal: that excess is a
         * clinical-state condition (kidney failure, supplements) that no food column in this
         * table can reach, exactly the D-040 reasoning that kept retinol's ceiling off A.
         */
        POTASSIUM("Potassium", DEFAULT_MAX_POTASSIUM, "mg",
                "Arrhythmia, weakness and paralysis"),

        /**
         * Calcium — the third mineral to graduate (D-042). 1000 mg store in a vanilla table
         * with no dairy: egg (56 mg), cake (190 mg) and bread (84 mg) are the real sources a
         * player can actually reach, which is honest — the classic calcium foods (milk,
         * cheese) are modded-food datapack content, noted in D-042 the same way E's berries
         * were flagged in D-041.
         */
        CALCIUM("Calcium", DEFAULT_MAX_CALCIUM, "mg",
                "Osteoporosis and pathological fractures"),

        /**
         * Phosphorus — the fourth mineral to graduate (D-042). 700 mg store, and the one
         * mineral whose food column is protein itself: beef 194, egg 198, fish 178-252,
         * so a body that eats meat keeps this store up as a side effect of eating. That
         * ripple — meat-eaters full, plant-only diets deficient — is why it earned a store.
         */
        PHOSPHORUS("Phosphorus", DEFAULT_MAX_PHOSPHORUS, "mg",
                "Bone pain and weakness"),

        /**
         * Zinc — the fifth mineral to graduate (D-042). 11 mg store; cooked beef (7 mg) and
         * the grains are the real sources, so it is the mineral that punishes a diet with
         * neither meat nor bread. Deficiency-only: real zinc toxicity needs supplements.
         */
        ZINC("Zinc", DEFAULT_MAX_ZINC, "mg",
                "Growth retardation, hair loss and poor healing"),

        /**
         * Iodine — the sixth mineral to graduate (D-042), and the flagged one, mirroring
         * vitamin E's D-041 trade.
         *
         * <p>0.15 mg (150 ug) store whose vanilla food column is sea fish and egg only: cod
         * 0.1 mg, salmon 0.03, egg 0.02, everything else deliberately NOT_MODELLED because
         * terrestrial iodine is a soil story this table will not guess at (D-026). A diet
         * without fish reads deficient in iodine by design; datapack compat food (seaweed,
         * iodized bread, dairy) is the expected fix.
         */
        IODINE("Iodine", DEFAULT_MAX_IODINE, "mg",
                "Goitre and hypothyroidism"),

        /**
         * Vitamin C — the first nutrient to graduate out of the panel's placeholder rows,
         * and the reason that pattern exists (D-038, D-039).
         *
         * <p>Declared exactly like the four above it: one milligram store, one drain, one
         * syndrome string, no toxicity ceiling. That is the whole point of graduating it —
         * the store and its food column landed in the same slice, so a body that eats fruit
         * tops this up and a body that does not runs down, rather than a bar that drains with
         * nothing in the game able to refill it.
         *
         * <p>The syndrome string is what scurvy <em>is</em>; making it an effect in the sim is
         * the disease-model slice D-038 records as deliberately not built, and does not block
         * this entry.
         */
        VITAMIN_C("Vitamin C", DEFAULT_MAX_VITAMIN_C, "mg",
                "Scurvy: impaired collagen synthesis, bleeding gums, poor wound healing"),

        /**
         * Vitamin A — the second nutrient to graduate out of the placeholder rows, following
         * the same rule D-039 set for C: store and food column landed in the same slice.
         *
         * <p>Stored in milligrams of RAE, deficiency-only. Real hypervitaminosis A comes from
         * preformed retinol in liver and fortified food; the vanilla food column is nearly all
         * provitamin-A carotene, which is benign in excess — so there is no toxicity ceiling,
         * and the game-timescale drain is the fat-soluble-storage compromise documented on
         * {@link #DEFAULT_MAX_VITAMIN_A}.
         */
        VITAMIN_A("Vitamin A", DEFAULT_MAX_VITAMIN_A, "mg",
                "Night blindness and xerophthalmia"),

        /**
         * Vitamin D — the third nutrient to graduate out of the placeholder rows, and the only
         * one whose source column is not on the food table. Its store is fed by daylight, not
         * by eating: {@code NutritionEvents} credits {@link #BASE_VITAMIN_D_SUNLIGHT} per tick
         * while the player is in day, under open sky, and not in rain. That is the D-038
         * graduation rule satisfied by an environmental source instead of a food column, and it
         * is recorded as such in D-041. The food table carries only fatty fish (salmon and
         * cooked salmon at 0.01 mg) — real but negligible next to a day outdoors.
         *
         * <p>Deficiency-only, in milligrams: 15 ug of RDA stored as 0.015 mg, same no-fourth-unit
         * decision as D-040's RAE conversion. Real rickets is a disease of sunlight deprivation,
         * which is exactly the failure mode this store models.
         */
        VITAMIN_D("Vitamin D", DEFAULT_MAX_VITAMIN_D, "mg",
                "Rickets and osteomalacia"),

        /**
         * Vitamin E — the fourth nutrient to graduate, and the flagged one. Its vanilla food
         * coverage is sweet berries (and glow berries inheriting them) and nothing else; every
         * other row in the composition table is NOT_MODELLED for E by design, so a diet without
         * berries reads deficient. D-041 records this as a deliberate trade: graduating E ahead
         * of its food supply, with Farmer's Delight and butchery-mod foods expected to carry E
         * through datapack nutrition files when those compat packs land.
         *
         * <p>Deficiency-only: real E is toxic only in hundreds of milligrams, unreachable by
         * eating, so there is no ceiling. Milligrams store, 15 mg RDA.
         */
        VITAMIN_E("Vitamin E", DEFAULT_MAX_VITAMIN_E, "mg",
                "Ataxia and peripheral neuropathy"),

        /**
         * Sodium — the one entry with a toxicity ceiling, and the reason {@link
         * Micronutrients#excessSeverity} exists.
         *
         * <p>The ceiling of 0.6 is a <b>balance number, not a physiological one</b>. Real sodium
         * balance is not a store at all: plasma sodium is held in a narrow band by aldosterone and
         * ADH, and eating more sodium mostly means excreting more rather than accumulating it. What
         * chronic high intake actually causes is raised blood pressure, which is a risk not a
         * store level.
         *
         * <p>So this is a deliberate simplification chosen because it is the one a player can act
         * on — a readable bar that goes red in both directions, which is clinically true of
         * sodium and false of every other nutrient here. It is placed on the bulk page rather than
         * this page's micronutrient display order (D-033) because it is bulk-quantity, but it lives
         * here because it is a mineral and this is where mineral stores live.
         */
        SODIUM("Sodium", DEFAULT_MAX_SODIUM, "g", "Hyponatraemia; hypernatraemia", 0.6);

        private final String display;
        private final double defaultMax;
        private final String unit;
        private final String syndrome;

        /** Fraction of capacity above which this nutrient is harmful rather than healthy. */
        private final double toxicityCeiling;

        Micronutrient(String display, double defaultMax, String unit, String syndrome) {
            this(display, defaultMax, unit, syndrome, 1.0);
        }

        Micronutrient(String display, double defaultMax, String unit, String syndrome,
                      double toxicityCeiling) {
            this.display = display;
            this.defaultMax = defaultMax;
            this.unit = unit;
            this.syndrome = syndrome;
            this.toxicityCeiling = toxicityCeiling;
        }

        public String display() { return this.display; }

        public double defaultMax() { return this.defaultMax; }

        /**
         * Unit this nutrient's stores are measured in.
         *
         * <p>Per-nutrient rather than one shared "mg": B12's default max is 0.0024, which is a
         * microgram figure wearing a milligram label, and sodium is in grams.
         */
        public String unit() { return this.unit; }

        /**
         * Fraction of capacity that is the top of the healthy range.
         *
         * <p>{@code 1.0} — every value except sodium — means a full store is as good as it gets
         * and the panel's bar must never turn red at the top. Sodium's {@code 0.6} is what makes
         * its bar two-sided. See D-030 for how this drives the drawn value and D-031 for why the
         * excess side exists at all.
         */
        public double toxicityCeiling() { return this.toxicityCeiling; }

        /** True when this nutrient can be harmful in excess. */
        public boolean toxicInExcess() { return this.toxicityCeiling < 1.0; }

        /** Clinical name of what deficiency in this nutrient causes. */
        public String syndrome() { return this.syndrome; }
    }
}
