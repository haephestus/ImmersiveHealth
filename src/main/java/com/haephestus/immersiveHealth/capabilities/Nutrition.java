package com.haephestus.immersiveHealth.capabilities;

import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.util.INBTSerializable;

import com.haephestus.immersiveHealth.sim.FibreIntake;

/**
 * Per-player NUTRITION state. Not a read of vanilla {@code FoodData} — a
 * distinct tank that drains over time and fuels regional healing.
 *
 * <p>Three macronutrient pools, each tracked separately:
 * <ul>
 *   <li>{@code protein} — gates tissue repair (healing) and muscle growth</li>
 *   <li>{@code carbohydrate} — primary energy for stamina/endurance actions</li>
 *   <li>{@code fat} — long-term reserve, slow to mobilise, protects against starvation</li>
 * </ul>
 *
 * <p>Values are in <em>grams</em>, not abstract "food points". This makes the
 * system relatable to real food data and lets datapacks define nutrition per
 * item in grams. Default max values represent a well-fed adult baseline.
 *
 * <p>Saved to disk via {@link #saveNBTData} / {@link #loadNBTData} (Forge calls
 * these through {@link NutritionProvider}).
 */
public class Nutrition implements INBTSerializable<CompoundTag> {

    // --- baseline maxima (grams) ---
    //
    // These are the COMPILE-TIME defaults, and IHConfig reuses them as the config file's
    // defaults so the number is written once. They are deliberately not read from
    // IHConfig here: this class is a pure value object that has to construct in a JUnit
    // test with no Forge config context loaded, and a config read at construction would
    // throw. The live config is applied once, at attach time, by NutritionProvider.
    public static final double DEFAULT_MAX_PROTEIN = 120.0;
    public static final double DEFAULT_MAX_CARBOHYDRATE = 200.0;
    public static final double DEFAULT_MAX_FAT = 300.0;

    // --- per-tick drain (grams/tick at rest) ---
    //
    // Defaults only, same reasoning as the maxima above; IHConfig supplies the live values.
    public static final double BASE_PROTEIN_DRAIN = 0.00015;   // ~0.072g/min, ~4.3g/hr
    public static final double BASE_CARBOHYDRATE_DRAIN = 0.0004;
    public static final double BASE_FAT_DRAIN = 0.00005;

    /**
     * Fat yields this fraction of the quick energy that carbohydrate does, so once
     * carbohydrate runs out the reserve trickles rather than paces.
     *
     * <p>A modelling choice, not a tuning knob — a pack author who wants fat to be a
     * genuine fallback rather than a slight handicap reads this number as "what real
     * metabolism looks like", and there is nothing to balance against it. So it stays a
     * named constant instead of joining the config block.
     */
    public static final double FAT_QUICK_ENERGY_EFFICIENCY = 0.25;

    private double protein = DEFAULT_MAX_PROTEIN;
    private double carbohydrate = DEFAULT_MAX_CARBOHYDRATE;
    private double fat = DEFAULT_MAX_FAT;

    private double maxProtein = DEFAULT_MAX_PROTEIN;
    private double maxCarbohydrate = DEFAULT_MAX_CARBOHYDRATE;
    private double maxFat = DEFAULT_MAX_FAT;

    /**
     * Last observed vanilla {@code FoodData} food level. Used only to detect the tick a
     * player finishes eating, so intake can be attributed to the item in hand.
     *
     * <p>Transient — deliberately not in NBT. It is an event-detection cursor, not
     * physiology: reloading mid-meal must not re-trigger intake, and a saved cursor from
     * a session that ended at food level 7 would suppress the first meal after load.
     *
     * <p>Lives here rather than in a {@code Map<UUID, Integer>} in the events class so
     * that logout cleanup is a non-issue: it is discarded with the player, and no static
     * map can leak one entry per player who ever joined.
     */
    /**
     * Cumulative muscle wasting, 0 (full musculature) to 1 (critical).
     *
     * <p><b>This is the coarse, body-wide version.</b> The codebase's real muscle model is
     * per-region — {@code BodyRegion}, {@code KinesisModifiers}, and D-010's
     * musculature-derived absorption cap — so per-region atrophy is the honest upgrade and
     * is deliberately NOT done here: {@code Nutrition} is three flat doubles with no
     * dependency on {@code Injury}, and threading region identity into it to carry one more
     * field would couple the metabolic capability to the injury capability for a scalar that
     * nothing modulates per-region yet. Kept body-wide until something needs the split, and
     * the split is a better decision made with a consumer in hand.
     *
     * <p>See {@link com.haephestus.immersiveHealth.sim.Starvation} for how it accumulates and
     * what it kills.
     */
    private double atrophy = 0.0;

    /**
     * Rolling three-day average of dietary fibre intake, grams/day.
     *
     * <p><b>Not a store.</b> Fibre is not absorbed and has no tissue pool, so there is nothing to
     * fill up — see {@link com.haephestus.immersiveHealth.sim.FibreIntake} and D-032. The value
     * is a decaying mean of what the player has actually been eating, and it lives here rather
     * than in that class because it must persist per-player and round-trip NBT.
     *
     * <p>Unclamped, unlike the three pools: an average has no maximum, and a player eating 60 g/day
     * should see 60. The panel decides whether that is too much.
     */
    private double fibreGramsPerDay = 0.0;

    private transient int lastFoodLevel = -1;

    // --- getters ---

    public double getProtein() { return protein; }
    public double getCarbohydrate() { return carbohydrate; }
    public double getFat() { return fat; }

    public double getMaxProtein() { return maxProtein; }
    public double getMaxCarbohydrate() { return maxCarbohydrate; }
    public double getMaxFat() { return maxFat; }

    public double getProteinFraction() { return maxProtein <= 0 ? 0 : protein / maxProtein; }
    public double getCarbohydrateFraction() { return maxCarbohydrate <= 0 ? 0 : carbohydrate / maxCarbohydrate; }
    public double getFatFraction() { return maxFat <= 0 ? 0 : fat / maxFat; }

    public double getAtrophy() { return atrophy; }
    public void setAtrophy(double atrophy) { this.atrophy = Math.max(0, Math.min(1, atrophy)); }

    public int getLastFoodLevel() { return lastFoodLevel; }

    public void setLastFoodLevel(int lastFoodLevel) { this.lastFoodLevel = lastFoodLevel; }

    // --- setters (clamped) ---

    public void setProtein(double protein) {
        this.protein = Math.max(0, Math.min(maxProtein, protein));
    }

    public void setCarbohydrate(double carbohydrate) {
        this.carbohydrate = Math.max(0, Math.min(maxCarbohydrate, carbohydrate));
    }

    public void setFat(double fat) {
        this.fat = Math.max(0, Math.min(maxFat, fat));
    }

    public void setMaxProtein(double maxProtein) {
        this.maxProtein = Math.max(0, maxProtein);
        this.protein = Math.min(this.protein, this.maxProtein);
    }

    public void setMaxCarbohydrate(double maxCarbohydrate) {
        this.maxCarbohydrate = Math.max(0, maxCarbohydrate);
        this.carbohydrate = Math.min(this.carbohydrate, this.maxCarbohydrate);
    }

    public void setMaxFat(double maxFat) {
        this.maxFat = Math.max(0, maxFat);
        this.fat = Math.min(this.fat, this.maxFat);
    }

    // --- drains ---

    /**
     * Drains all three pools by the supplied per-tick rates (scaled elsewhere by activity
     * level). Called once per server tick.
     *
     * <p>The rates are arguments rather than the {@code BASE_*} fields so that this class
     * never reads {@link com.haephestus.immersiveHealth.config.IHConfig}. The capability
     * has to stay constructible in a plain unit test, and reading a live config value here
     * would both throw without a Forge context and freeze the rate for the whole process.
     * The caller supplies them, which also means a config edit takes effect on the next
     * tick instead of at the next player join.
     */
    public void drainBase(double proteinDrain, double carbohydrateDrain, double fatDrain) {
        this.protein = Math.max(0, this.protein - Math.max(0, proteinDrain));
        this.carbohydrate = Math.max(0, this.carbohydrate - Math.max(0, carbohydrateDrain));
        this.fat = Math.max(0, this.fat - Math.max(0, fatDrain));
    }

    /**
     * How much of a tick's energy demand each pool actually paid, and what was left unpaid.
     *
     * <p>{@code proteinCatabolised} is kept separate from the baseline turnover in
     * {@code proteinTurnover} because the two mean different things: turnover is the
     * ordinary muscle protein balance that runs whether or not you are starving and is what
     * gates healing, while catabolism is the body eating muscle for fuel because nothing
     * else is left. Only the second one drives atrophy, so conflating them would let a
     * well-fed player accumulate wasting simply by standing still.
     *
     * @param fromCarbohydrate grams taken from glycogen
     * @param fromFat          grams taken from adipose
     * @param proteinCatabolised grams of muscle burned for fuel (energy shortfall only)
     * @param proteinTurnover  grams of ordinary turnover already applied by {@link #drainBase}
     * @param unmet            energy the body could not supply at all
     */
    public record Cascade(double fromCarbohydrate, double fromFat,
                          double proteinCatabolised, double proteinTurnover, double unmet) {
        /** True once carbohydrate AND fat are both exhausted — the terminal-starvation test. */
        public boolean burningMuscle() { return proteinCatabolised > 0; }
    }

    /**
     * Drains a tick's energy demand in the order the body actually uses fuel:
     * <b>glycogen first, then fat, then muscle.</b>
     *
     * <p>This is what makes the three starvation phases <em>emergent</em> rather than a state
     * machine. With the old parallel {@link #drainBase}, all three pools fell together, so
     * there was no glycogen-depletion phase, no ketosis phase, and nothing to key effects off
     * — a player simply got slower and then died. Here, carbohydrate reaching zero is what
     * <em>starts</em> fat mobilisation, and fat reaching zero is what starts muscle
     * catabolism, so {@link com.haephestus.immersiveHealth.sim.Starvation#phaseOf} is a pure
     * readout of the pools with no stored phase to drift out of sync with them.
     *
     * <p><b>Baseline protein turnover is not part of this.</b> Tissue turnover runs whether or
     * not the player is starving and is applied by {@link #drainBase}. Folding it in would
     * mean protein only ever drained in terminal starvation, which would hand out free healing
     * to anyone who ate — exactly the D-024 death-loop resource.
     *
     * <p>{@code energyPerTick} deliberately EXCLUDES protein. The fuel demand is carbohydrate
     * plus fat; protein is what pays when that demand cannot be met, plus its own turnover. So
     * the existing {@code PROTEIN_DRAIN} config keeps its meaning as baseline turnover and the
     * healing gate, and this migration changes the ORDER pools are drained in without changing
     * the total burn rate — no rebalance needed to switch over.
     *
     * @param energyPerTick grams of fuel demand (carbohydrate + fat) the body must find
     * @param proteinTurnoverPerTick grams of ordinary muscle turnover, applied regardless
     * @return the breakdown, for atrophy accounting
     */
    public Cascade drainCascading(double energyPerTick, double proteinTurnoverPerTick) {
        double demand = Math.max(0, energyPerTick);

        double fromCarb = Math.min(this.carbohydrate, demand);
        this.carbohydrate -= fromCarb;
        demand -= fromCarb;

        double fromFat = 0;
        if (demand > 0) {
            fromFat = Math.min(this.fat, demand);
            this.fat -= fromFat;
            demand -= fromFat;
        }

        // Only reached with carbohydrate AND fat at zero. This is catabolism: the body
        // breaking down structural protein because there is nothing else to burn.
        double fromProtein = 0;
        if (demand > 0) {
            fromProtein = Math.min(this.protein, demand);
            this.protein -= fromProtein;
            demand -= fromProtein;
        }

        double turnover = Math.min(this.protein, Math.max(0, proteinTurnoverPerTick));
        this.protein -= turnover;

        return new Cascade(fromCarb, fromFat, fromProtein, turnover, demand);
    }

    /**
     * Drains carbohydrate for strenuous activity (sprint, jump, combat). Fat
     * contributes a small fraction when carbohydrate is depleted.
     *
     * @param grams total energy grams to drain
     * @return grams actually drained from carbohydrate (remainder taken from fat)
     */
    public double drainActivityEnergy(double grams) {
        double fromCarb = Math.min(this.carbohydrate, grams);
        this.carbohydrate -= fromCarb;
        double remaining = grams - fromCarb;
        if (remaining > 0) {
            double fromFat = Math.min(this.fat, remaining * FAT_QUICK_ENERGY_EFFICIENCY);
            this.fat -= fromFat;
        }
        return fromCarb;
    }

    // --- intake ---

    /**
     * Adds nutrition from eating a food item. All values in grams.
     */
    public void addNutrition(double protein, double carbohydrate, double fat, double fibre) {
        this.protein = Math.min(this.maxProtein, this.protein + protein);
        this.carbohydrate = Math.min(this.maxCarbohydrate, this.carbohydrate + carbohydrate);
        this.fat = Math.min(this.maxFat, this.fat + fat);
        this.fibreGramsPerDay = FibreIntake.intake(this.fibreGramsPerDay, fibre);
    }

    public double getFibreGramsPerDay() { return fibreGramsPerDay; }
    public void tickFibre() { this.fibreGramsPerDay = FibreIntake.decay(this.fibreGramsPerDay); }
    public void setFibreGramsPerDay(double gramsPerDay) { this.fibreGramsPerDay = Math.max(0, gramsPerDay); }

    // --- healing gate ---

    /**
     * Attempts to spend protein for healing. Returns grams of protein actually
     * spent (may be less than requested if pool is low).
     */
    public double spendProteinForHealing(double requiredGrams) {
        double available = this.protein;
        double spent = Math.min(available, requiredGrams);
        this.protein -= spent;
        return spent;
    }

    // --- status ---

    /** True if protein is critically low (healing will be impaired). */
    public boolean isProteinDeficient() {
        return protein < maxProtein * 0.2; // bottom 20%
    }

    /** True if carbohydrate is depleted (stamina/endurance will suffer). */
    public boolean isCarbohydrateDepleted() {
        return carbohydrate < maxCarbohydrate * 0.1;
    }

    /** True if fat is critically low (starvation effects begin). */
    public boolean isFatDepleted() {
        return fat < maxFat * 0.05;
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
        tag.putDouble("protein", protein);
        tag.putDouble("carbohydrate", carbohydrate);
        tag.putDouble("fat", fat);
        tag.putDouble("maxProtein", maxProtein);
        tag.putDouble("maxCarbohydrate", maxCarbohydrate);
        tag.putDouble("maxFat", maxFat);
        tag.putDouble("atrophy", atrophy);
        tag.putDouble("fibreGramsPerDay", fibreGramsPerDay);
    }

    public void loadNBTData(CompoundTag tag) {
        // Order matters and every line goes through a CLAMPING setter. Assigning the
        // fields directly (as this did) let a tag with protein above its own max load
        // unclamped, which is not hypothetical: the balance pass lowers pool sizes, and
        // any save written before that lands above the new max forever. RegionState does
        // the same thing correctly — see the note in Injury.RegionState#loadNBTData.
        //
        // Maxima load first so the value clamps are against the maxima this tag declares.
        setMaxProtein(tag.contains("maxProtein") ? tag.getDouble("maxProtein") : this.maxProtein);
        setMaxCarbohydrate(tag.contains("maxCarbohydrate") ? tag.getDouble("maxCarbohydrate") : this.maxCarbohydrate);
        setMaxFat(tag.contains("maxFat") ? tag.getDouble("maxFat") : this.maxFat);

        // A tag missing a pool entirely means "full", not "empty" — the same reasoning as
        // an empty Injury tag: a fresh world or an older version should not load as a
        // body on the verge of starvation.
        setProtein(tag.contains("protein") ? tag.getDouble("protein") : this.maxProtein);
        setCarbohydrate(tag.contains("carbohydrate") ? tag.getDouble("carbohydrate") : this.maxCarbohydrate);
        setFat(tag.contains("fat") ? tag.getDouble("fat") : this.maxFat);

        // Atrophy is body state, not a nutrient level, but it is persisted for the same
        // reason the pools are: it is the difference between a player who is starving and a
        // player who is DYING, and reloading mid-starvation must not heal them.
        // Missing tag means 0 (healthy), unlike a pool, which means full.
        setAtrophy(tag.contains("atrophy") ? tag.getDouble("atrophy") : 0.0);

        // Fibre is an intake average, not a pool: old tags never had it, and a missing tag
        // means "no recent measurement" rather than "full", so 0 is the safe default.
        setFibreGramsPerDay(tag.contains("fibreGramsPerDay") ? tag.getDouble("fibreGramsPerDay")
                : 0.0);
    }

    // ---- transfer ----

    /**
     * Deep copy of all seven fields.
     *
     * <p>Used on death, unlike {@link Injury#copyFrom}. Nutrition is a metabolic state,
     * not an injury: a body does not respawn with a full nutrient store, and letting it
     * would make death a free refill of the exact resource that gates repair — a player
     * out of protein and out of food could simply die and come back healed. See
     * CapabilityEvents#onPlayerClone and decision D-024.
     *
     * <p>The transient intake cursor is deliberately NOT copied. It is an event-detection
     * cursor with no meaning across two different player objects, and carrying it over
     * would suppress the first meal after respawn if the food level happened to match.
     */
    public void copyFrom(Nutrition other) {
        setMaxProtein(other.maxProtein);
        setMaxCarbohydrate(other.maxCarbohydrate);
        setMaxFat(other.maxFat);
        setProtein(other.protein);
        setCarbohydrate(other.carbohydrate);
        setFat(other.fat);
        setAtrophy(other.atrophy);
    }
}