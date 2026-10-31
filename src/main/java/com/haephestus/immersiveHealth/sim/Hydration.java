package com.haephestus.immersiveHealth.sim;

import com.haephestus.immersiveHealth.capabilities.Thirst;

/**
 * The thirst drive and symptom ladder over the compartment model (D-051).
 *
 * <p><b>Pure.</b> No {@code Player}, no Minecraft types, no config reads — every rate arrives
 * as an argument, so the whole model unit-tests in milliseconds. Same contract as
 * {@link Starvation}, and for the same reason.
 *
 * <h2>What changed from the two-pool model</h2>
 * D-050 tracked a fast "thirst" pool that produced immediate relief; D-051 folds that into the
 * <b>vascular</b> compartment, because absorption already lands there first (see
 * {@link BodyVolumes#drink}). The gut buffer added later sits <em>in front of</em> the body:
 * {@link #drink} banks intake there and {@link #tick} feeds it in at a fixed rate, so the
 * vascular space no longer receives a whole drink in one tick — but it is still the first
 * compartment anything absorbed reaches. There is no second pool to temper the drive. The drive
 * is read straight off the body, excluding the gut, because a full stomach is not a hydrated
 * body:
 *
 * <ul>
 *   <li><b>Dehydration</b> — total body water below nominal. Slow, homeostatic (below).</li>
 *   <li><b>Hypovolemia</b> — the vascular space below its setpoint. Fast: a wound is felt this
 *       tick, because it happens in the compartment the drive reads. This is the signal the old
 *       model could not express: a body can be well-hydrated by total water and still be in shock
 *       from a bleed.</li>
 * </ul>
 *
 * <p>The drive is the worse of the two. Over-hydration (drinking past nominal) does not produce a
 * negative drive — it is reported as a separate {@code overload} signal, not as "less thirsty than
 * not thirsty".
 *
 * <p><b>Rest moves nothing.</b> There is no rest term anywhere in this class. Only drinking
 * refills the body; rest only slows the drain, via the activity multiplier.
 */
public final class Hydration {

    // ---- drive (visible thirst) thresholds -------------------------------------------------

    /**
     * The share of the baseline drain that survives even at an empty body.
     *
     * <p>Without this the homeostatic factor would be the water fraction alone, which reaches zero
     * at empty. The drain would then vanish as the body emptied, the deficit would approach 1.0
     * asymptotically and never arrive, and the visible drive — the bar — would stall to a crawl in
     * the last third. At {@code 0.3} the body still defends itself as it dries (drain is 30% of
     * baseline at empty instead of 100%), but it no longer defends itself perfectly: the body
     * empties in finite time, EXHAUSTED becomes reachable, and the bar keeps moving the whole way
     * down. At full water the factor is still 1.0, so the early game is untouched.
     */
    public static final double HOMEOSTASIS_FLOOR = 0.3;

    /**
     * Drive at which a dry throat starts. The bar is {@code 1 - drive}, so this is roughly the top
     * half.
     *
     * <p>The thresholds are bands of the <em>drive</em>, and they must stay ordered by
     * severity: {@link #symptomOf} evaluates most-severe-first, so any tier whose threshold is at
     * or below a milder one is unreachable dead code.
     */
    public static final double DRY_THROAT_DRIVE = 0.15;

    /**
     * Drive at which falling blood volume shows up as dizziness.
     *
     * <p><b>The bar is inverted.</b> The HUD fill is {@code 1 - drive}, so the drive value is the
     * complement of the bar level. Dizziness is meant to start when the bar is nearly empty — 15%
     * left — which is drive {@code 0.85}, <em>not</em> {@code 0.15}.
     */
    public static final double DIZZY_DRIVE = 0.85;

    /**
     * Drive at which the body is in trouble rather than merely dry. Must sit above
     * {@link #DIZZY_DRIVE} for the ladder to stay ordered.
     */
    public static final double EXHAUSTED_DRIVE = 0.95;

    /**
     * Legacy config/drink values are expressed in 0..100 units; the body is litres. One unit is
     * {@code NOMINAL_TOTAL / 100} litres, so a full 0..100 bar is exactly the nominal 42 L.
     */
    public static final double LITRES_PER_UNIT = BodyVolumes.NOMINAL_TOTAL / 100.0;

    private Hydration() {}

    /**
     * What the body is doing, and therefore how fast it loses water.
     *
     * <p>The multipliers are a severity ladder, not measurements. They are ordered so that the
     * activities the design calls out — sprinting, jumping, fighting, parkour — cost meaningfully
     * more than walking, and parkour most of all, because it is the one that keeps a player at a
     * sprint <em>and</em> climbing. {@link #of} maps a live player onto this; everything else in
     * the class takes the enum, which is what makes it testable.
     */
    public enum Activity {
        RESTING(1.0),
        WALKING(1.6),
        JUMPING(2.2),
        SPRINTING(3.0),
        FIGHTING(3.4),
        PARKOUR(4.5);

        /** Water cost relative to resting. */
        public final double multiplier;

        Activity(double multiplier) {
            this.multiplier = multiplier;
        }

        /**
         * Classification is most-specific-wins, and the order of the checks is the order of the
         * enum: fighting outranks parkour outranks sprint, because a player in combat is also
         * usually moving, and reporting "sprinting" for a fight understates the cost.
         */
        public static Activity of(boolean fighting, boolean airborne, boolean sprinting, boolean moving) {
            if (fighting) return FIGHTING;
            if (airborne) return PARKOUR;
            if (sprinting) return SPRINTING;
            if (moving) return WALKING;
            return RESTING;
        }
    }

    /** Ordered by severity. Each is a <i>consequence</i>, never a cause: nothing here damages. */
    public enum Symptom {
        NONE,
        /** Dry throat. Early, and cheap to fix. */
        DRY_THROAT,
        /** Dizziness. Circulating volume is falling. */
        DIZZY,
        /** The body is in trouble. Deeper drives do not add a new name, they worsen this. */
        EXHAUSTED
    }

    // ---- helpers ---------------------------------------------------------------------------

    /** A value's share of a reference, clamped to [0,1]. A non-positive reference reads as zero. */
    public static double fraction(double value, double max) {
        if (max <= 0) return 0.0;
        return Math.max(0.0, Math.min(1.0, value / max));
    }

    /** How much of the body's water is gone, 0 (full) to 1 (empty). */
    public static double deficit(double totalWater, double nominalTotal) {
        return 1.0 - fraction(totalWater, nominalTotal);
    }

    /** Converts a legacy 0..100 config/drink amount into litres. */
    public static double unitsToLitres(double units) {
        return units * LITRES_PER_UNIT;
    }

    /**
     * Water loss this tick, in legacy units. <b>Homeostatic:</b> the loss scales with how much
     * water the body still holds, so a body that is losing water defends itself and the bleed slows
     * as it empties. The factor runs from 1.0 at full to {@link #HOMEOSTASIS_FLOOR} at empty,
     * <em>not</em> to zero — a factor that reached zero would make the loss vanish as the body
     * emptied and stall the bar before the worst tiers.
     */
    public static double hydrationDrain(double totalFraction, Activity activity,
                                        double baseDrainPerTick) {
        double remaining = clamp01(totalFraction);
        double homeostatic = HOMEOSTASIS_FLOOR + (1.0 - HOMEOSTASIS_FLOOR) * remaining;
        return homeostatic * activity.multiplier * Math.max(0.0, baseDrainPerTick);
    }

    /**
     * The visible thirst — the drive — read from the body's signals.
     *
     * <p>The drive is the worse of two independent things: how empty the body is of water
     * (dehydration) and how empty the vascular space is (hypovolemia). The first is slow and
     * osmotic; the second is fast and mechanical, and it is what makes a wound thirsty before the
     * body has lost any tissue water.
     *
     * <p>Over-hydration cannot drive the value below zero: a swollen body reads as not-thirsty,
     * which is correct, and reports its surplus through {@code overload}, not here.
     */
    public static double driveFraction(BodyVolumes.Signals signals) {
        double dehydration = clamp01(1.0 - signals.totalFraction());
        double hypovolemia = clamp01(signals.hypovolemia());
        return clamp01(Math.max(dehydration, hypovolemia));
    }

    /**
     * The symptom the body is currently expressing, from the same drive as
     * {@link #driveFraction(BodyVolumes.Signals)}: a ladder against the drive, evaluated
     * most-severe-first so a player who is both thirsty and badly dehydrated gets the bad symptom,
     * not the early one.
     */
    public static Symptom symptomOf(double drive) {
        double d = clamp01(drive);
        if (d >= EXHAUSTED_DRIVE) return Symptom.EXHAUSTED;
        if (d >= DIZZY_DRIVE) return Symptom.DIZZY;
        if (d >= DRY_THROAT_DRIVE) return Symptom.DRY_THROAT;
        return Symptom.NONE;
    }

    /** The symptom for a full signal set. Convenience over {@link #symptomOf(double)}. */
    public static Symptom symptomOf(BodyVolumes.Signals signals) {
        return symptomOf(driveFraction(signals));
    }

    // ---- the tick -------------------------------------------------------------------------

    /**
     * Applies a plain-water drink, in legacy 0..100 units. The water does <b>not</b> land in the
     * body: it banks in the gut, and {@link #tick(Thirst, Activity, double, BodyVolumes.Tuning,
     * double)} feeds it into the compartments at the configured absorption rate. This is what
     * makes a drink "felt as it absorbs" — the relief spreads over minutes — instead of the old
     * whole-bottle teleport into the vascular space. There is no volume cap and no overflow loss:
     * the shipped drink amounts are convenience abstractions (a 30-unit bottle is ~12.6 L), so
     * losing the excess would silently reshape the item economy. A large drink simply takes
     * longer to process.
     *
     * <p>Pure water carries no solute, so what arrives dilutes the body and the excess is
     * excreted by dilute diuresis over the following ticks — exactly what
     * {@link BodyVolumes#correctDilution} exists for. A drink with its own electrolytes is
     * {@link #drink(Thirst, double, double) the other overload}.
     */
    public static void drink(Thirst thirst, double amountUnits) {
        drink(thirst, amountUnits, 0.0);
    }

    /**
     * Applies a drink that carries its own osmotic load, in legacy 0..100 units of water plus a
     * solute contribution in {@link BodyVolumes} units.
     *
     * <p>Both land in {@link Thirst#setGut the gut}, not the body — see the one-argument
     * overload for why. The solute travels <em>with</em> the water rather than ahead of it: when
     * absorption moves a fraction of the gut water, that same fraction of solute moves with it,
     * so what the body receives keeps the drink's composition. This is the "absorption is
     * osmolality-driven" half of the hydration spec: a drink whose electrolytes hold its water is
     * retained, and one that does not is excreted. The load is computed from the drink's
     * composition by {@link Electrolytes#soluteUnits}; the caller passes only water for a plain
     * drink.
     */
    public static void drink(Thirst thirst, double amountUnits, double soluteUnits) {
        double amount = Math.max(0.0, amountUnits);
        // Everything stacks: a queue, not a mixer — two drinks drunk back to back keep both
        // their waters, and the proportional-solute bookkeeping below guarantees the gut's
        // concentration only ever changes by drinks arriving or absorption leaving, never by
        // aggregation splicing two different drinks' loads together.
        thirst.setGut(thirst.getGutWater() + unitsToLitres(amount),
                thirst.getGutSolute() + Math.max(0.0, soluteUnits));
    }

    /**
     * Advances the body one tick and returns the symptom to express.
     *
     * <p>First the gut feeds: up to {@code gutAbsorptionLitresPerTick} litres of its contents
     * (with the solute dissolved in them) enter the body through the same door a drink used to
     * use, {@link BodyVolumes#drink} — so absorption dilutes and redistributes exactly like a
     * slow drink rather than creating a second, parallel intake pathway with its own rules.
     * Then the loss is computed from the body's now-current total water (a fuller body loses
     * more), and {@link BodyVolumes#tick} runs the physiology: insensible water loss (which
     * concentrates), redistribution toward the vascular setpoint, then the kidney's corrections.
     * The symptom is read from the resulting state, so a drink taken a minute ago is still
     * arriving and is felt as it redistributes.
     *
     * @param drainUnitsPerTick          loss in legacy units, before the activity multiplier
     * @param tuning                     the compartment rates; see {@link BodyVolumes.Tuning}
     * @param gutAbsorptionLitresPerTick how fast the gut empties into the body; 0 leaves the gut
     *                                   untouched (the degenerate "never absorbs" gate)
     */
    public static Symptom tick(Thirst thirst, Activity activity, double drainUnitsPerTick,
                               BodyVolumes.Tuning tuning, double gutAbsorptionLitresPerTick) {
        BodyVolumes.State state = thirst.state();
        double gutWater = thirst.getGutWater();
        if (gutWater > 0.0) {
            double moved = Math.min(gutWater, Math.max(0.0, gutAbsorptionLitresPerTick));
            // The site-the-drink's-own-concentration rule: absorbing a fraction of the water
            // carries that fraction of the solute, so the fluid the body receives keeps the
            // gut's composition. A trace residue is clamped by setGut, not trusted to cancel.
            double concentration = thirst.getGutSolute() / gutWater;
            state = BodyVolumes.drink(state, moved, moved * concentration);
            thirst.setGut(gutWater - moved, thirst.getGutSolute() - moved * concentration);
        }
        double fraction = fraction(state.total(), BodyVolumes.NOMINAL_TOTAL);
        double lossLitres = unitsToLitres(hydrationDrain(fraction, activity, drainUnitsPerTick));
        BodyVolumes.State next = BodyVolumes.tick(state, lossLitres, tuning);
        thirst.setState(next);
        return symptomOf(BodyVolumes.signals(next));
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }
}
