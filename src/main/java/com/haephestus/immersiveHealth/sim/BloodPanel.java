package com.haephestus.immersiveHealth.sim;

import java.util.List;
import java.util.Map;

import com.haephestus.immersiveHealth.capabilities.BodyComposition;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.Nutrition;
import com.haephestus.immersiveHealth.capabilities.Thirst;
import org.jetbrains.annotations.Nullable;

/**
 * A snapshot of what a blood panel shows: macronutrient composition, micronutrient
 * composition, and the metabolic markers that describe which phase of starvation the body is
 * in.
 *
 * <p><b>Pure Java. No Minecraft types, not even {@code CompoundTag}.</b> That is a deliberate
 * constraint, not an accident of style: {@code sim} is currently the only package in this mod
 * with zero {@code net.minecraft} imports, and D-023's layering DoD names it as such. The moment
 * a value object here reaches for NBT, the examination table's menu can serialise it directly and
 * the sim stops being extractable — which is the coupling D-011 exists to prevent. So the
 * conversion to the wire format lives in the menu, in {@code content}, where it belongs.
 *
 * <p>Two consumers, one source: the pathological examination table renders this, and so will
 * the Phase 4 body-part HUD. Building it once here is what stops the table becoming a Phase 3
 * nutrition readout that Phase 4 has to duplicate.
 *
 * <p>It is an immutable <em>snapshot</em>. It is not a live view and holds no reference to the
 * capabilities it was built from — a menu that kept the capability and read it per frame would
 * show the server's state through a client thread, and a body that changed under an open screen
 * would make the reading unattributable.
 */
public record BloodPanel(List<Row> macronutrients,
                         List<Row> micronutrients,
                         Starvation.Phase phase,
                         double atrophy,
                         double worstDeficiency,
                         Map<String, Double> syndromes,
                         int radiationTier) {

    /**
     * Normalises the syndrome map so the snapshot is truly immutable and never null.
     *
     * <p>Syndromes are keyed by their namespaced id string, not by a {@code Syndrome} value,
     * because {@code sim} does not depend on {@code sim.disease}: {@code Markers} already imports
     * {@code sim.Biomarkers}, so taking the dependency the other way would make the two packages a
     * cycle. The id string is the stable cross-boundary form the panel and its codec need anyway.
     */
    public BloodPanel {
        syndromes = syndromes == null ? Map.of() : Map.copyOf(syndromes);
        radiationTier = Math.max(0, Math.min(RadiationExposure.MAX_GAUGE_TIER, radiationTier));
    }

    /**
     * A panel with no radiation reading (tier 0).
     *
     * <p>Exists so a caller with no {@link Injury} — a test, or an older construction path — does
     * not have to name a tier, and so an absent reading is a real number rather than a fabricated
     * one: tier 0 means "no alienation", which is exactly what a body with no committed radiation
     * damage should read.
     */
    public BloodPanel(List<Row> macronutrients, List<Row> micronutrients, Starvation.Phase phase,
                      double atrophy, double worstDeficiency, Map<String, Double> syndromes) {
        this(macronutrients, micronutrients, phase, atrophy, worstDeficiency, syndromes, 0);
    }

    /**
     * One measured quantity on the panel.
     *
     * @param translationKey lang key for the quantity's name — a <em>key</em>, not a
     *                       {@code Component}, because {@code sim} holds no Minecraft types
     *                       and the screen is what translates it
     * @param amount         current amount, in {@code unit}
     * @param capacity       store capacity, in {@code unit}; 0 when the quantity is unbounded
     * @param unit           the unit this row's amount and capacity are in ("g", "mg", "µg")
     *                       — per-nutrient, because B12 is tracked in micrograms
     * @param deficiency     0 (healthy) to 1 (empty), for the ramped micronutrients; 0 for macros
     * @param note           clinical note — the deficiency syndrome, or empty. Deliberately not
     *                       translated: a syndrome name is clinical vocabulary, and letting a
     *                       translator rename it means the label stops naming the thing it
     *                       names.
     * @param safeFloor      fraction of capacity mapped to readout 10 (D-030) — where the red
     *                       low band ends and the healthy band begins
     * @param safeCeiling    fraction of capacity mapped to readout 70 (D-030) — the safe top;
     *                       {@code 1.0} means a full store is safe and can never render red
     */
    public record Row(String translationKey, double amount, double capacity, String unit,
                      double deficiency, String note, double safeFloor, double safeCeiling) {
        /**
         * A row with the default safe band (floor 0.1, ceiling 1.0 — cannot go red at the top).
         *
         * <p>Exists so a caller that only knows amount and capacity does not have to restate the
         * band, and so a value that predates the band (an old sample) has an honest default
         * rather than a zero ceiling that would paint every row red.
         */
        public Row(String translationKey, double amount, double capacity, String unit,
                   double deficiency, String note) {
            this(translationKey, amount, capacity, unit, deficiency, note,
                    DisplayScale.DEFAULT_SAFE_FLOOR, DisplayScale.DEFAULT_SAFE_CEILING);
        }

        /** Fraction of the store remaining, 0..1; 0 when capacity is 0. */
        public double fraction() {
            return capacity <= 0 ? 0 : Math.max(0, Math.min(1, amount / capacity));
        }

        /** True when this row can legitimately render red at the top ({@code ceiling < 1.0}). */
        public boolean toxicInExcess() {
            return safeCeiling < 1.0;
        }

        public boolean deficient() { return deficiency > 0; }
    }

    /** Micronutrients in a fixed display order (vitamin C, A, D, E then the six minerals appended as they graduated; D-039, D-040, D-041, D-042). */
    public static final List<Micronutrients.Micronutrient> MICRONUTRIENT_ORDER =
            List.of(Micronutrients.Micronutrient.IRON,
                    Micronutrients.Micronutrient.FOLATE,
                    Micronutrients.Micronutrient.B12,
                    Micronutrients.Micronutrient.THIAMIN,
                    Micronutrients.Micronutrient.VITAMIN_C,
                    Micronutrients.Micronutrient.VITAMIN_A,
                    Micronutrients.Micronutrient.VITAMIN_D,
                    Micronutrients.Micronutrient.VITAMIN_E,
                    Micronutrients.Micronutrient.MAGNESIUM,
                    Micronutrients.Micronutrient.POTASSIUM,
                    Micronutrients.Micronutrient.CALCIUM,
                    Micronutrients.Micronutrient.PHOSPHORUS,
                    Micronutrients.Micronutrient.ZINC,
                    Micronutrients.Micronutrient.IODINE);

    /**
     * Builds a panel from live capability state.
     *
     * <p>Reads both capabilities and copies every number out. Nothing here holds a reference to
     * either, so the panel cannot go stale mid-render.
     */
    public static BloodPanel from(Nutrition nutrition, Micronutrients micronutrients) {
        return from(nutrition, micronutrients, null, Map.of());
    }

    /**
     * Builds a panel, optionally including hydration.
     *
     * <p>Hydration is appended as a <b>fourth macro row</b> rather than a new field on the
     * record. Two reasons: the record's arity is part of every construction and deserialisation
     * site, and the nutrition screen's MOISTURE row is a store reading like the other three, so
     * it belongs in the same list. Consumers index positionally and must bounds-check — the row
     * is absent when {@code hydration} is {@code null}.
     *
     * <p>A {@code null} hydration <b>omits</b> the row rather than defaulting it. Defaulting
     * would put a number on a diagnostic screen that was never measured, and a full-looking
     * moisture bar is exactly the kind of plausible lie this record exists to prevent. Absence
     * is representable; that is why the row is conditional.
     *
     * @param hydration the drawer's hydration, or {@code null} to omit the MOISTURE row
     */
    public static BloodPanel from(Nutrition nutrition, Micronutrients micronutrients,
                                  @Nullable Thirst hydration) {
        return from(nutrition, micronutrients, hydration, Map.of());
    }

    /**
     * Builds a panel, including the body's active syndromes.
     *
     * <p>The syndrome map is captured at draw time like every other number here, because it is the
     * diagnostic surface: the examination table reads it to decide which disease LEDs to light, and
     * a body that changed after the sample was drawn must not change what the sample reports.
     * Deficiency syndromes are in this map too — they are syndromes like any other, produced by the
     * same engine.
     *
     * @param syndromes syndrome id to aggregated severity (0..1), never null
     */
    public static BloodPanel from(Nutrition nutrition, Micronutrients micronutrients,
                                  @Nullable Thirst hydration, Map<String, Double> syndromes) {
        return from(nutrition, micronutrients, hydration, syndromes, null);
    }

    /**
     * The same panel, plus the body-composition rows when a composition is supplied.
     *
     * <p>Mass and BMI are readouts of the composition field (D-061), appended to the macro list
     * exactly as hydration is — no new record field, because the row list is already the shape
     * that carries a variable number of measured quantities. A {@code null} composition
     * <b>omits</b> the two rows rather than defaulting them, for the same reason hydration is
     * conditional: a fabricated body measurement on a diagnostic screen is the plausible lie this
     * snapshot exists to avoid.
     *
     * <p>The BMI row carries the worse of the underweight and obesity severities in its
     * {@code deficiency} slot, so the panel can flag an out-of-band reading without a second
     * mechanism.
     */
    public static BloodPanel from(Nutrition nutrition, Micronutrients micronutrients,
                                  @Nullable Thirst hydration, Map<String, Double> syndromes,
                                  @Nullable BodyComposition composition) {
        return from(nutrition, micronutrients, hydration, syndromes, composition, null);
    }

    /**
     * The same panel, plus the radiation tier when an {@link Injury} is supplied.
     *
     * <p>The radiation reading travels as a <b>record field</b>, not as a row, because it is not a
     * store with an amount and a capacity — it is a tier on the alienation gauge (D-033). And it
     * must be captured at draw time like everything else: the gauge reads a number off a sample
     * that may have been drawn long ago, so it cannot be reconstructed from the player's live
     * injury after the fact.
     *
     * <p>A {@code null} injury means the draw happened where radiation was not measurable, which
     * reads as tier 0 (no alienation) rather than omitting the reading — a gauge with no segments
     * lit is the honest depiction of a body with no committed radiation damage.
     */
    public static BloodPanel from(Nutrition nutrition, Micronutrients micronutrients,
                                  @Nullable Thirst hydration, Map<String, Double> syndromes,
                                  @Nullable BodyComposition composition, @Nullable Injury injury) {
        List<Row> macros = new java.util.ArrayList<>(4);
        // Each macro's safe floor is its own deficiency onset — the bar turns red exactly where
        // the body becomes deficient — and its ceiling is 1.0, because no macro is toxic in
        // excess, so a full store can never render red (D-030).
        macros.add(new Row("panel.immersivehealth.protein", nutrition.getProtein(), nutrition.getMaxProtein(), "g",
                nutrition.getProteinFraction() < 0.2 ? 1 - nutrition.getProteinFraction() / 0.2 : 0, "",
                0.2, DisplayScale.DEFAULT_SAFE_CEILING));
        macros.add(new Row("panel.immersivehealth.carbohydrate", nutrition.getCarbohydrate(), nutrition.getMaxCarbohydrate(), "g",
                nutrition.getCarbohydrateFraction() < 0.1 ? 1 - nutrition.getCarbohydrateFraction() / 0.1 : 0, "",
                0.1, DisplayScale.DEFAULT_SAFE_CEILING));
        macros.add(new Row("panel.immersivehealth.fat", nutrition.getFat(), nutrition.getMaxFat(), "g",
                nutrition.getFatFraction() < 0.05 ? 1 - nutrition.getFatFraction() / 0.05 : 0, "",
                0.05, DisplayScale.DEFAULT_SAFE_CEILING));
        if (hydration != null) {
            // A real store reading in litres: total body water against nominal (D-051). The old
            // row printed the 0..100 unit value with unit "L", which read as a 100-litre body.
            // No deficiency term: the drive that actually produces symptoms is a separate
            // quantity (the worse of dehydration and hypovolemia), and the examination table does
            // not chart it, so this row carries amount and capacity only.
            macros.add(new Row("panel.immersivehealth.hydration",
                    hydration.getTotalWater(), BodyVolumes.NOMINAL_TOTAL, "L", 0, ""));
        }

        // Dietary fibre — an intake average, not a store. Its "capacity" is the daily target, so
        // the row's fraction() reads as grams-per-day / target, and the panel's safe band decides
        // whether that is enough. See com.haephestus.immersiveHealth.sim.FibreIntake and D-032.
        // Default target 25 g/day; pack authors can override via IHConfig.FIBRE_TARGET_GRAMS
        // in the callers of BloodPanel.from().
        macros.add(new Row("panel.immersivehealth.fiber",
                nutrition.getFibreGramsPerDay(),
                25.0, "g/day",
                0, ""));

        // Sodium - electrolyte, essential but has toxicity ceiling. The row reads its per-instance
        // ceiling (sodium ~0.6, D-031/D-030), which is what makes sodium the one row that *can*
        // render red at the top: it is genuinely toxic in excess.
        macros.add(new Row("panel.immersivehealth.sodium",
                micronutrients.get(Micronutrients.Micronutrient.SODIUM),
                micronutrients.getMax(Micronutrients.Micronutrient.SODIUM), "g",
                micronutrients.excessSeverity(Micronutrients.Micronutrient.SODIUM),
                "",
                DisplayScale.DEFAULT_SAFE_FLOOR,
                micronutrients.getToxicityCeiling(Micronutrients.Micronutrient.SODIUM)));

        // Energy — DERIVED, not a store. It is the caloric content of the three fuel pools
        // (4 kcal/g protein, 4 kcal/g carbohydrate, 9 kcal/g fat), computed here so the panel
        // can report total fuel at a glance without a fourth capability field that would
        // immediately disagree with the three it is summed from. Because it is derived, it can
        // never be out of step with the macros: every joule it reports is already on the plate.
        double energy = nutrition.getProtein() * 4 + nutrition.getCarbohydrate() * 4
                + nutrition.getFat() * 9;
        double energyCapacity = nutrition.getMaxProtein() * 4 + nutrition.getMaxCarbohydrate() * 4
                + nutrition.getMaxFat() * 9;
        macros.add(new Row("panel.immersivehealth.energy", energy, energyCapacity, "kcal", 0, ""));

        // Body composition — derived readouts of the composition field (D-061), not stores.
        // Mass is the injected fat-free base plus the body's fat; BMI follows mass. Both are
        // conditional on a composition being supplied, so an older caller that has none simply
        // omits them rather than printing a defaulted body.
        if (composition != null) {
            macros.add(new Row("panel.immersivehealth.body_mass",
                    composition.getTotalMassKg(), 0, "kg", 0, ""));
            macros.add(new Row("panel.immersivehealth.bmi",
                    composition.getBmi(), 0, "kg/m2",
                    Math.max(composition.underweightSeverity(), composition.obesitySeverity()),
                    ""));
        }

        List<Row> micros = MICRONUTRIENT_ORDER.stream()
                .map(n -> new Row("panel.immersivehealth.micro." + n.name().toLowerCase(java.util.Locale.ROOT),
                        micronutrients.get(n), micronutrients.getMax(n), n.unit(),
                        micronutrients.deficiencySeverity(n),
                        micronutrients.deficiencySeverity(n) > 0 ? n.syndrome() : "",
                        Micronutrients.DEFICIENCY_ONSET,
                        micronutrients.getToxicityCeiling(n)))
                .toList();

        return new BloodPanel(List.copyOf(macros), micros,
                Starvation.phaseOf(nutrition),
                nutrition.getAtrophy(),
                micronutrients.worstDeficiency(),
                syndromes,
                injury == null ? 0 : RadiationExposure.gaugeTier(injury));
    }

    /** True when the body is in ketosis or worse. */
    public boolean starving() {
        return phase != Starvation.Phase.GLYCOGEN_DEPLETION;
    }

    /**
     * True once wasting is far enough gone that the outcome is decided.
     *
     * <p>The panel reports this as a plain fact rather than hiding it, because the whole reason
     * the panel exists is that somebody is trying to work out how bad it is.
     */
    public boolean terminal() {
        return Starvation.isTerminal(atrophy);
    }
}
