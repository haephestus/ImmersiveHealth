package com.haephestus.immersiveHealth.sim;

/**
 * The electrolyte and sugar half of a drink: the osmotic load it carries into the body water.
 *
 * <p><b>Pure.</b> No {@code Player}, no Minecraft types, no config reads. Every amount arrives as
 * an argument, so the whole conversion unit-tests in milliseconds — same contract as
 * {@link BodyVolumes} and {@link Hydration}.
 *
 * <h2>Why this exists</h2>
 * D-051 split the body into two compartments plus a separate {@code solute} scalar, which is what
 * lets intake that is <em>water alone</em> dilute ({@link BodyVolumes#correctDilution} then dumps
 * the excess) while intake that <em>carries its own electrolytes</em> holds. Until now every drink
 * passed {@code solute = 0.0}, so all of them diluted: the drink list's electrolytes only fed the
 * {@code Micronutrients} stores and never touched the water model. This class is the missing half —
 * it turns a drink's sodium, potassium and sugar into the solute load that decides whether the
 * drink's water is kept or excreted. It is the slice the hydration spec deferred as
 * "electrolyte (sodium/potassium) and glucose modulation".
 *
 * <h2>Units</h2>
 * {@link BodyVolumes} normalises solute so a healthy body reads osmolality exactly {@code 1.0}:
 * {@code NOMINAL_SOLUTE} (42) units over {@code NOMINAL_TOTAL} (42 L). One solute unit is therefore
 * one litre of body water held, which is close to plasma's ~290 mOsm/L. The sodium figure below
 * follows from that:
 * <ul>
 *   <li>1 g sodium &#8776; 43.5 mmol; with its anion &#8776; 87 mOsm; &#8776; 87/290 &#8776;
 *       <b>0.30 units</b>.</li>
 *   <li>1 g potassium &#8776; 25.6 mmol; with its anion &#8776; 51 mOsm; &#8776; 0.6 of sodium's
 *       per-gram, so it is expressed as a ratio rather than a second constant.</li>
 * </ul>
 *
 * <p><b>Sugar is not an osmole here — it is the carrier.</b> Sodium is absorbed from the gut by the
 * SGLT1 cotransporter, which takes glucose with it; without glucose, most of a salty drink's sodium
 * is never absorbed (the mechanism behind seawater's dehydration). So sugar scales how much of the
 * drink's sodium actually reaches the body water. It is deliberately <em>not</em> added as solute
 * of its own, because glucose is metabolised and would otherwise raise the body's osmolality
 * permanently, which the model would then never correct.
 *
 * <p><b>Scope caveat (recorded honestly).</b> This conversion is physical osmoles, so the
 * electrolyte term is small next to the shipped drink magnitudes: the default water bottle restores
 * 30 units (&#8776; 12.6 L of body water), which would need &#8776; 42 g of sodium to hold with
 * nothing left to excrete — well past the 36 g toxicity ceiling and most of the 60 g store. The
 * mechanism below is therefore real but only bites for a strongly electrolyte-replete drink; on
 * plain water the correct outcome (dilution, then dilute diuresis) is unchanged. Making it bite on
 * ordinary drinks is a balance decision — either a smaller drink volume or a larger
 * {@link #UNITS_PER_GRAM_SODIUM} — not a change to this maths.
 */
public final class Electrolytes {

    /**
     * Solute units carried per gram of sodium. See the class javadoc for the derivation; the value
     * is physical, and this is the one knob to turn if a balance pass wants the electrolyte term to
     * matter more at the shipped drink magnitudes.
     */
    public static final double UNITS_PER_GRAM_SODIUM = 0.30;

    /**
     * Potassium's osmolality per gram as a share of sodium's. 1 g K is a larger molecule than 1 g
     * Na (39.1 vs 23 g/mol), so it carries fewer osmoles: 0.18/0.30 &#8776; 0.6.
     */
    public static final double POTASSIUM_OSMOLE_RATIO = 0.6;

    /**
     * Grams of sugar per gram of sodium at which the SGLT1 coupling is saturated and the sodium
     * load is fully absorbed. Oral rehydration solution carries glucose and sodium in roughly
     * equimolar amounts; at 180 g/mol glucose against 23 g/mol sodium that is about 8:1 by mass,
     * and this is the point the absorption floor reaches 1.0.
     */
    public static final double GLUCOSE_PER_SODIUM_FOR_FULL_ABSORPTION = 8.0;

    /**
     * The share of a sodium load that is absorbed without any sugar to carry it. Not zero: passive
     * paracellular uptake still moves some sodium, and a floor keeps a sugar-free salty drink from
     * being treated as pure water.
     */
    public static final double SODIUM_BASELINE_ABSORPTION = 0.25;

    private Electrolytes() {}

    /**
     * The share of a drink's sodium that actually reaches the body water, 0.25..1.0.
     *
     * <p>Rises from {@link #SODIUM_BASELINE_ABSORPTION} toward 1.0 as sugar approaches
     * {@link #GLUCOSE_PER_SODIUM_FOR_FULL_ABSORPTION} grams per gram of sodium, and saturates there.
     * A drink with no sodium returns 0.0 — there is nothing to carry — so no caller has to special
     * case it.
     */
    public static double sodiumAbsorption(double sodiumGrams, double glucoseGrams) {
        double sodium = nonNeg(sodiumGrams);
        if (sodium <= 0.0) return 0.0;
        double carried = nonNeg(glucoseGrams) / (GLUCOSE_PER_SODIUM_FOR_FULL_ABSORPTION * sodium);
        double fraction = SODIUM_BASELINE_ABSORPTION
                + (1.0 - SODIUM_BASELINE_ABSORPTION) * Math.min(1.0, carried);
        return clamp01(fraction);
    }

    /**
     * The solute load, in {@link BodyVolumes} units, that a drink of this composition contributes.
     *
     * <p>The sodium term is scaled by how well sugar lets it be absorbed (see
     * {@link #sodiumAbsorption}); potassium is taken at full value, because it is not rate-limited
     * by the same transporter. A drink with none of the three contributes nothing, which is a plain
     * water drink and dilutes the body exactly as before.
     */
    public static double soluteUnits(double sodiumGrams, double potassiumGrams, double glucoseGrams) {
        double sodium = nonNeg(sodiumGrams);
        double potassium = nonNeg(potassiumGrams);
        double fromSodium = sodium * sodiumAbsorption(sodium, glucoseGrams) * UNITS_PER_GRAM_SODIUM;
        double fromPotassium = potassium * POTASSIUM_OSMOLE_RATIO * UNITS_PER_GRAM_SODIUM;
        return fromSodium + fromPotassium;
    }

    private static double nonNeg(double v) {
        if (Double.isNaN(v)) return 0.0;
        return Math.max(0.0, v);
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }
}
