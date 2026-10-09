package com.haephestus.immersiveHealth.sim;

import java.util.List;
import java.util.Map;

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
                         Map<String, Double> syndromes) {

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
     */
    public record Row(String translationKey, double amount, double capacity, String unit,
                      double deficiency, String note) {
        /** Fraction of the store remaining, 0..1; 0 when capacity is 0. */
        public double fraction() {
            return capacity <= 0 ? 0 : Math.max(0, Math.min(1, amount / capacity));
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
        List<Row> macros = new java.util.ArrayList<>(4);
        macros.add(new Row("panel.immersivehealth.protein", nutrition.getProtein(), nutrition.getMaxProtein(), "g",
                nutrition.getProteinFraction() < 0.2 ? 1 - nutrition.getProteinFraction() / 0.2 : 0, ""));
        macros.add(new Row("panel.immersivehealth.carbohydrate", nutrition.getCarbohydrate(), nutrition.getMaxCarbohydrate(), "g",
                nutrition.getCarbohydrateFraction() < 0.1 ? 1 - nutrition.getCarbohydrateFraction() / 0.1 : 0, ""));
        macros.add(new Row("panel.immersivehealth.fat", nutrition.getFat(), nutrition.getMaxFat(), "g",
                nutrition.getFatFraction() < 0.05 ? 1 - nutrition.getFatFraction() / 0.05 : 0, ""));
        if (hydration != null) {
            // No deficiency term: hydration reads as "how full is the reservoir", and the thirst
            // drive that actually produces symptoms is a separate quantity from the water level.
            // The examination table does not chart it, so this row carries amount and capacity only.
            macros.add(new Row("panel.immersivehealth.hydration",
                    hydration.getHydration(), hydration.getMaxHydration(), "L", 0, ""));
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

        // Sodium - electrolyte, essential but has toxicity ceiling
        macros.add(new Row("panel.immersivehealth.sodium",
                micronutrients.get(Micronutrients.Micronutrient.SODIUM),
                micronutrients.getMax(Micronutrients.Micronutrient.SODIUM), "g",
                micronutrients.excessSeverity(Micronutrients.Micronutrient.SODIUM),
                ""));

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

        List<Row> micros = MICRONUTRIENT_ORDER.stream()
                .map(n -> new Row("panel.immersivehealth.micro." + n.name().toLowerCase(java.util.Locale.ROOT),
                        micronutrients.get(n), micronutrients.getMax(n), n.unit(),
                        micronutrients.deficiencySeverity(n),
                        micronutrients.deficiencySeverity(n) > 0 ? n.syndrome() : ""))
                .toList();

        return new BloodPanel(List.copyOf(macros), micros,
                Starvation.phaseOf(nutrition),
                nutrition.getAtrophy(),
                micronutrients.worstDeficiency(),
                syndromes);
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
