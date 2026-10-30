package com.haephestus.immersiveHealth.capabilities;

import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.util.INBTSerializable;

/**
 * Per-player <b>body composition</b>: the long-term shape of the body, which is a different
 * quantity from the three short-term fuel pools in {@link Nutrition}.
 *
 * <p><b>Why this is separate from {@code Nutrition}.</b> The three macro pools are <em>daily
 * capacity</em> — tanks that fill when you eat and drain when you move. A body's adiposity is
 * <em>composition</em> — how much of you is fat — and the two come apart in both directions: a
 * person can carry a large fat mass and still have an empty fuel tank at the end of a fast, and a
 * lean person can be fully fed. Bolting a composition scalar onto {@code Nutrition} would make the
 * metabolic capability claim a shape it does not have (D-061), so composition lives here.
 *
 * <h2>Why mass is not stored, but lean base is</h2>
 * D-061 said body mass is an <em>injected</em> attribute, not derived: a future genetics/creation
 * mod owns how big a player's frame is, and IH must not invent it. The resolution is that the
 * <b>fat-free base mass is the injected quantity</b> (skeleton, organs, baseline muscle — what IH
 * cannot derive), and the <b>body-fat fraction is the stored scalar</b>. Total mass and BMI then
 * follow from those two, so overfeeding genuinely raises measured mass instead of leaving it fixed
 * while only the split moves — which is the whole point of a composition model.
 *
 * <p>Nothing injects a base mass yet, so it defaults to a well-fed adult (70&nbsp;kg at 22% body
 * fat).
 *
 * <h2>What moves it</h2>
 * <ul>
 *   <li><b>Surplus</b> — energy eaten past what the macro pools can store becomes adipose
 *       ({@link #gainAdiposeFromKcal}).</li>
 *   <li><b>Deficit</b> — energy drawn from the fat reserve once glycogen is gone (ketosis and
 *       beyond) comes off adipose ({@link #loseAdiposeFromKcal}).</li>
 * </ul>
 * Both run through the same {@link #KCAL_PER_KG_BODY_FAT} conversion, so a body that eats at
 * maintenance does not drift: it only changes when intake genuinely exceeds or falls short of what
 * it can hold.
 */
public final class BodyComposition implements INBTSerializable<CompoundTag> {

    // --- well-fed adult baseline ---
    //
    // 70 kg at 22% body fat: fat mass 15.4 kg, fat-free mass 54.6 kg. The compile-time defaults
    // are the values a fresh body uses; only the fat-free base is meant to be replaced by an
    // injected genome, and the fraction is the one field gameplay moves.
    public static final double DEFAULT_FAT_FREE_MASS_KG = 54.6;
    public static final double DEFAULT_BODY_FAT_FRACTION = 0.22;
    public static final double DEFAULT_HEIGHT_METERS = 1.75;

    /**
     * Essential-fat floor: the fraction below which a body cannot go without losing structural
     * and hormonal fat. Composition clamps here rather than at zero — a body that burned to 0% fat
     * would be a modelling artefact, not a survivable one.
     */
    public static final double MIN_BODY_FAT_FRACTION = 0.03;

    /** A ceiling so a runaway surplus cannot drive the fraction past physical plausibility. */
    public static final double MAX_BODY_FAT_FRACTION = 0.65;

    /** Energy in a kilogram of body fat. The standard figure, and the only conversion used here. */
    public static final double KCAL_PER_KG_BODY_FAT = 7700.0;

    /** Energy in a gram of dietary/fuel fat; ties the fuel cascade to the same accounting. */
    public static final double KCAL_PER_GRAM_FAT = 9.0;

    // --- BMI bands (WHO cut-points), for the consequence conditions ---
    public static final double BMI_UNDERWEIGHT = 18.5;
    public static final double BMI_OVERWEIGHT = 25.0;
    public static final double BMI_OBESE = 30.0;

    /** BMI at or below which underweight is at full severity (severe thinness). */
    public static final double BMI_SEVERE_THINNESS = 15.0;

    /** BMI at or above which obesity is at full severity (class III). */
    public static final double BMI_SEVERE_OBESITY = 40.0;

    private double bodyFatFraction = DEFAULT_BODY_FAT_FRACTION;
    private double fatFreeMassKg = DEFAULT_FAT_FREE_MASS_KG;
    private double heightMeters = DEFAULT_HEIGHT_METERS;

    // --- getters ---

    public double getBodyFatFraction() { return bodyFatFraction; }
    public double getFatFreeMassKg() { return fatFreeMassKg; }
    public double getHeightMeters() { return heightMeters; }

    /** Fat mass in kg, from the fraction and the fat-free base: {@code ffm * f / (1 - f)}. */
    public double getFatMassKg() {
        double f = bodyFatFraction;
        if (f >= 1.0) return Double.MAX_VALUE;
        return fatFreeMassKg * f / (1.0 - f);
    }

    /** Total body mass in kg — the injected fat-free base plus the derived fat mass. */
    public double getTotalMassKg() {
        return fatFreeMassKg + getFatMassKg();
    }

    /**
     * Body-mass index, {@code mass / height^2}. 0 when height is unset, rather than a division
     * artefact — an unmeasured height has no BMI, and 0 reads as "not modelled" on the panel.
     */
    public double getBmi() {
        if (heightMeters <= 0) return 0.0;
        return getTotalMassKg() / (heightMeters * heightMeters);
    }

    /**
     * The underweight consequence, 0 above {@link #BMI_UNDERWEIGHT} and ramping to 1 at
     * {@link #BMI_SEVERE_THINNESS}. This is the "too little mass" half of the composition
     * consequences.
     */
    public double underweightSeverity() {
        return rampDown(getBmi(), BMI_UNDERWEIGHT, BMI_SEVERE_THINNESS);
    }

    /**
     * The obesity consequence, 0 at or below {@link #BMI_OVERWEIGHT} and ramping to 1 at
     * {@link #BMI_SEVERE_OBESITY}. The "too much mass" half.
     */
    public double obesitySeverity() {
        return rampUp(getBmi(), BMI_OVERWEIGHT, BMI_SEVERE_OBESITY);
    }

    // --- setters (clamped) ---

    public void setBodyFatFraction(double fraction) {
        this.bodyFatFraction = clampFraction(fraction);
    }

    public void setFatFreeMassKg(double kg) {
        this.fatFreeMassKg = Math.max(1.0, kg);
    }

    public void setHeightMeters(double meters) {
        this.heightMeters = Math.max(0.0, meters);
    }

    // --- dynamics ---

    /**
     * Adds energy to adipose, as when eating more than the macro pools can hold. One kilogram of
     * body fat per {@link #KCAL_PER_KG_BODY_FAT} kcal, clamped at {@link #MAX_BODY_FAT_FRACTION}.
     */
    public void gainAdiposeFromKcal(double kcal) {
        if (!(kcal > 0)) return;
        setFatMassKg(getFatMassKg() + kcal / KCAL_PER_KG_BODY_FAT);
    }

    /**
     * Removes energy from adipose, as when the fat reserve is mobilised for fuel. Floors at
     * {@link #MIN_BODY_FAT_FRACTION} rather than empty.
     */
    public void loseAdiposeFromKcal(double kcal) {
        if (!(kcal > 0)) return;
        setFatMassKg(getFatMassKg() - kcal / KCAL_PER_KG_BODY_FAT);
    }

    /** Recomputes the fraction from a target fat mass, clamped to the survivable band. */
    private void setFatMassKg(double fatMassKg) {
        double fat = Math.max(0.0, fatMassKg);
        double total = fat + fatFreeMassKg;
        this.bodyFatFraction = clampFraction(total <= 0 ? MIN_BODY_FAT_FRACTION : fat / total);
    }

    /** Flat zero past {@code healthy}, linear to 1 at {@code severe}. */
    private static double rampUp(double value, double healthy, double severe) {
        if (severe <= healthy) return value >= healthy ? 1.0 : 0.0;
        if (value <= healthy) return 0.0;
        return Math.min(1.0, (value - healthy) / (severe - healthy));
    }

    /** Flat zero below {@code healthy}, linear to 1 at {@code severe} (a lower value). */
    private static double rampDown(double value, double healthy, double severe) {
        if (healthy <= severe) return value <= severe ? 1.0 : 0.0;
        if (value >= healthy) return 0.0;
        return Math.min(1.0, (healthy - value) / (healthy - severe));
    }

    private static double clampFraction(double fraction) {
        if (Double.isNaN(fraction)) return DEFAULT_BODY_FAT_FRACTION;
        return Math.max(MIN_BODY_FAT_FRACTION, Math.min(MAX_BODY_FAT_FRACTION, fraction));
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
        tag.putDouble("bodyFatFraction", bodyFatFraction);
        tag.putDouble("fatFreeMassKg", fatFreeMassKg);
        tag.putDouble("heightMeters", heightMeters);
    }

    public void loadNBTData(CompoundTag tag) {
        // Missing tag means the well-fed baseline, not zero — the same reasoning Nutrition uses
        // for a missing pool: an older save or a fresh world should not load as a spent body.
        // Every line goes through a clamping setter so a corrupt tag cannot store a bad body.
        setFatFreeMassKg(tag.contains("fatFreeMassKg") ? tag.getDouble("fatFreeMassKg") : fatFreeMassKg);
        setHeightMeters(tag.contains("heightMeters") ? tag.getDouble("heightMeters") : heightMeters);
        setBodyFatFraction(tag.contains("bodyFatFraction") ? tag.getDouble("bodyFatFraction")
                : bodyFatFraction);
    }

    /** Deep copy of all three fields. Composition is a life-story state, so it survives death. */
    public void copyFrom(BodyComposition other) {
        setFatFreeMassKg(other.fatFreeMassKg);
        setHeightMeters(other.heightMeters);
        setBodyFatFraction(other.bodyFatFraction);
    }
}
