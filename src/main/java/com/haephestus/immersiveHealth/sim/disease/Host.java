package com.haephestus.immersiveHealth.sim.disease;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.BodyComposition;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.Micronutrients.Micronutrient;
import com.haephestus.immersiveHealth.capabilities.Nutrition;
import com.haephestus.immersiveHealth.capabilities.WoundType;

/**
 * A read-only view of the body a disease is acting on.
 *
 * <p>The framework never reaches into the capabilities directly. A disease asks this interface
 * questions ("how deficient is iron", "is this leg fractured") and the game layer supplies the
 * answers. Two reasons:
 * <ul>
 *   <li>It keeps the disease classes testable. A unit test implements this with four lines and
 *       no Minecraft bootstrap, which is the whole reason the {@code sim} seam exists (D-011).</li>
 *   <li>It keeps the disease classes from growing a dependency on NBT layout. {@link Injury}
 *       stores its state as a tag; a disease that read the tag would break the first time a
 *       region field is renamed, for no clinical reason.</li>
 * </ul>
 *
 * <p>The {@code of(...)} factories are the only place the capability types are touched, and they
 * are convenience adapters for the game layer — the interface itself is pure.
 */
public interface Host {

    /** Micronutrient deficiency, 0 (full) to 1 (completely depleted). */
    double deficiency(Micronutrient nutrient);

    /** Protein deficiency, 0 (at or above onset) to 1 (empty). The macro half of {@link #deficiency}. */
    double proteinDeficiency();

    /** Carbohydrate depletion, 0 to 1. The other macro deficiency a malnourished body grades from. */
    double carbohydrateDepletion();

    /** Fat deficiency, 0 to 1. The reserve-shortage presentation, above the terminal starvation phase. */
    double fatDeficiency();

    /**
     * Body-mass index, or 0 when the body carries no composition (a neutral host).
     *
     * <p>Default rather than abstract so the many neutral/adapter hosts do not each have to
     * declare a composition they do not have. The composition consequences read 0 from a host with
     * no BMI, so a body without one simply never presents them.
     */
    default double bmi() { return 0.0; }

    /** Underweight consequence, 0 (normal) to 1 (severe thinness). See D-065. */
    default double underweightSeverity() { return 0.0; }

    /** Obesity consequence, 0 (normal) to 1 (severe obesity). The "too much mass" half. */
    default double obesitySeverity() { return 0.0; }

    /** Macronutrient protein store as a fraction of capacity, 0..1. */
    double proteinFraction();

    /** A region's remaining health as a fraction of its own capacity, 0..1. */
    double regionHealthFraction(BodyRegion region);

    boolean isFractured(BodyRegion region);

    boolean hasWound(BodyRegion region, WoundType type);

    /** Radiation damage occupying a region's health, in HP. */
    double radiationDamage(BodyRegion region);

    /**
     * How well this body can resist an infection, 0 (no resistance) to 1 (a whole, well-fed body).
     *
     * <p>A single rough composite, not a clinical quantity. It exists because incubation is not a
     * property of the pathogen alone: a body that is already wounded, depleted or wasting brings a
     * weaker response, and the same dose takes hold sooner. Rather than have each disease encode
     * that guess, the engine reads one number and every disease inherits the same behaviour.
     *
     * <p>Composed as the mean of three already-meaningful signals: how intact the body's regions
     * are, how far the worst micronutrient store has fallen, and how much protein remains. Each is
     * independently 0..1, so the mean is too. A neutral host answers 1.0.
     */
    default double vitality() {
        BodyRegion[] regions = BodyRegion.values();
        double regionHealth = 0.0;
        for (BodyRegion region : regions) {
            regionHealth += regionHealthFraction(region);
        }
        regionHealth /= regions.length;

        double worstDeficiency = 0.0;
        for (Micronutrient nutrient : Micronutrient.values()) {
            worstDeficiency = Math.max(worstDeficiency, deficiency(nutrient));
        }

        double protein = Math.max(0.0, Math.min(1.0, proteinFraction()));
        double vitality = (regionHealth + (1.0 - worstDeficiency) + protein) / 3.0;
        return Math.max(0.0, Math.min(1.0, vitality));
    }

    /** Every store full, every region whole. The baseline a test reasons against. */
    static Host neutral() {
        return new Host() {
            @Override public double deficiency(Micronutrient nutrient) { return 0.0; }
            @Override public double proteinDeficiency() { return 0.0; }
            @Override public double carbohydrateDepletion() { return 0.0; }
            @Override public double fatDeficiency() { return 0.0; }
            @Override public double proteinFraction() { return 1.0; }
            @Override public double regionHealthFraction(BodyRegion region) { return 1.0; }
            @Override public boolean isFractured(BodyRegion region) { return false; }
            @Override public boolean hasWound(BodyRegion region, WoundType type) { return false; }
            @Override public double radiationDamage(BodyRegion region) { return 0.0; }
        };
    }

    /**
     * A host whose micronutrient body is real and whose injury and macro state are neutral.
     *
     * <p>For a caller that only has micronutrients in hand. The macro deficiencies read
     * {@link #proteinDeficiency} and {@link #carbohydrateDepletion}, which answer 0 here, so a
     * body with a full macro store is what this describes.
     */
    static Host of(Micronutrients micronutrients) {
        return new Host() {
            @Override public double deficiency(Micronutrient nutrient) {
                return micronutrients.deficiencySeverity(nutrient);
            }
            @Override public double proteinDeficiency() { return 0.0; }
            @Override public double carbohydrateDepletion() { return 0.0; }
            @Override public double fatDeficiency() { return 0.0; }
            @Override public double proteinFraction() { return 1.0; }
            @Override public double regionHealthFraction(BodyRegion region) { return 1.0; }
            @Override public boolean isFractured(BodyRegion region) { return false; }
            @Override public boolean hasWound(BodyRegion region, WoundType type) { return false; }
            @Override public double radiationDamage(BodyRegion region) { return 0.0; }
        };
    }

    /**
     * A host with a real macro and micronutrient body and a neutral injury state.
     *
     * <p>This is the adapter the deficiency symptom pass uses: since macro malnutrition joined the
     * framework (D-062), a deficiency disease reads both the macro and the micro stores, so the
     * pass must supply both. Injury is deliberately neutral — no deficiency disease reads it, and
     * requiring it would make the pass depend on a capability it never consults.
     */
    static Host of(Nutrition nutrition, Micronutrients micronutrients) {
        return new Host() {
            @Override public double deficiency(Micronutrient nutrient) {
                return micronutrients.deficiencySeverity(nutrient);
            }
            @Override public double proteinDeficiency() {
                return nutrition.proteinDeficiencySeverity();
            }
            @Override public double carbohydrateDepletion() {
                return nutrition.carbohydrateDepletionSeverity();
            }
            @Override public double fatDeficiency() {
                return nutrition.fatDeficiencySeverity();
            }
            @Override public double proteinFraction() {
                return nutrition.getProteinFraction();
            }
            @Override public double regionHealthFraction(BodyRegion region) { return 1.0; }
            @Override public boolean isFractured(BodyRegion region) { return false; }
            @Override public boolean hasWound(BodyRegion region, WoundType type) { return false; }
            @Override public double radiationDamage(BodyRegion region) { return 0.0; }
        };
    }

    /** A host with the macro, micronutrient and body-composition state the deficiency pass reads. */
    static Host of(Nutrition nutrition, Micronutrients micronutrients, BodyComposition composition) {
        return new Host() {
            @Override public double deficiency(Micronutrient nutrient) {
                return micronutrients.deficiencySeverity(nutrient);
            }
            @Override public double proteinDeficiency() {
                return nutrition.proteinDeficiencySeverity();
            }
            @Override public double carbohydrateDepletion() {
                return nutrition.carbohydrateDepletionSeverity();
            }
            @Override public double fatDeficiency() {
                return nutrition.fatDeficiencySeverity();
            }
            @Override public double bmi() { return composition.getBmi(); }
            @Override public double underweightSeverity() { return composition.underweightSeverity(); }
            @Override public double obesitySeverity() { return composition.obesitySeverity(); }
            @Override public double proteinFraction() {
                return nutrition.getProteinFraction();
            }
            @Override public double regionHealthFraction(BodyRegion region) { return 1.0; }
            @Override public boolean isFractured(BodyRegion region) { return false; }
            @Override public boolean hasWound(BodyRegion region, WoundType type) { return false; }
            @Override public double radiationDamage(BodyRegion region) { return 0.0; }
        };
    }

    /** A host backed by the real macronutrient, micronutrient and injury capabilities. */
    static Host of(Nutrition nutrition, Micronutrients micronutrients, Injury injury) {        return new Host() {
            @Override public double deficiency(Micronutrient nutrient) {
                return micronutrients.deficiencySeverity(nutrient);
            }
            @Override public double proteinDeficiency() {
                return nutrition.proteinDeficiencySeverity();
            }
            @Override public double carbohydrateDepletion() {
                return nutrition.carbohydrateDepletionSeverity();
            }
            @Override public double fatDeficiency() {
                return nutrition.fatDeficiencySeverity();
            }
            @Override public double proteinFraction() {
                return nutrition.getProteinFraction();
            }
            @Override public double regionHealthFraction(BodyRegion region) {
                return injury.get(region).getFraction();
            }
            @Override public boolean isFractured(BodyRegion region) {
                return injury.get(region).isFractured();
            }
            @Override public boolean hasWound(BodyRegion region, WoundType type) {
                return injury.get(region).hasWound(type);
            }
            @Override public double radiationDamage(BodyRegion region) {
                return injury.get(region).getRadiationDamage();
            }
        };
    }
}
