package com.haephestus.immersiveHealth.sim;

import com.haephestus.immersiveHealth.capabilities.Thirst;

/**
 * The water model: two pools, coupled by percolation (D-050).
 *
 * <p><b>Pure.</b> No {@code Player}, no Minecraft types, no config reads — every rate arrives
 * as an argument, so the whole model unit-tests in milliseconds. Same contract as
 * {@link Starvation}, and for the same reason.
 *
 * <h2>Two pools, not a pool and a drive</h2>
 * The previous model had a slow reservoir and a fast <em>signal</em> ("thirst") that relaxed
 * toward an activity-and-deficit target with τ ≈ 5 s. D-050 replaces the signal with a second
 * physical store, because the signal was wrong twice: it reported exertion rather than water
 * state (a sprint crossed the dry-throat threshold in seconds while the reservoir was still
 * 95% full), and it was rest-curable — standing still cleared thirst, which taught players
 * that the thing on screen was a timer, not a body.
 *
 * <ul>
 *   <li><b>Hydration</b> — total body water (ICF + ECF + plasma). Slow, and
 *       <em>homeostatic</em>: its baseline drain falls as it empties, because a dehydrated
 *       body defends itself (ADH). It is spent by activity (sweat) and refilled only by the
 *       fast pool percolating in.</li>
 *   <li><b>Thirst</b> — the fast, small pool: water <em>in transit</em> (gut → plasma).
 *       Drinking fills it quickly; it percolates into hydration on a slower cycle. Its fullness
 *       is the immediate sensation of relief — which is why a drink quenches in seconds while
 *       rehydration takes longer.</li>
 * </ul>
 *
 * <p><b>Rest moves neither pool.</b> There is no rest term anywhere in this class. Rest does
 * not refill hydration and does not refill thirst; only drinking does. (Rest still lets the
 * reservoir fall more slowly — a resting body sweats less — but that is the activity
 * multiplier on drain, not a recovery term.)
 *
 * <p><b>Absorption is osmolality-driven for this slice</b> (per D-050, electrolyte/glucose
 * modulation is a follow-up slice, not here): the drive is a function of hydration deficit
 * — osmolality — tempered by the fast pool's relief. With the reservoir this empty and the
 * pool this full, the body is still short of water but the mouth is wet, so the symptom reads
 * as thirsty-and-improving rather than collapsed. {@link #driveFraction} and {@link #symptomOf}
 * express exactly that tempering, and neither can read the pools in any other combination.
 */
public final class Hydration {

    // ---- drive (visible thirst) thresholds -------------------------------------------------

    /**
     * How strongly a full fast pool tempers the deficit-driven thirst. 0 = no tempering (drive
     * is raw deficit), 1 = a full pool zeroes it entirely. {@code 0.5} is deliberately in
     * between: a recently drunk body is relieved but not cured.
     */
    public static final double RELIEF_TEMPER = 0.5;

    /** Drive at which a dry throat starts. Rising osmolality; early, and cheap to fix. */
    public static final double DRY_THROAT_DRIVE = 0.15;

    /** Drive at which the throat has been dry long enough to irritate. */
    public static final double DRY_COUGH_DRIVE = 0.30;

    /** Drive at which falling blood volume shows up as dizziness. */
    public static final double DIZZY_DRIVE = 0.45;

    /** Drive at which the body is in trouble rather than merely dry. */
    public static final double EXHAUSTED_DRIVE = 0.65;

    private Hydration() {}

    /**
     * What the body is doing, and therefore how fast the reservoir empties.
     *
     * <p>The multipliers are a severity ladder, not measurements. They are ordered so that the
     * activities the design calls out — sprinting, jumping, fighting, parkour — cost
     * meaningfully more than walking, and parkour most of all, because it is the one that keeps
     * a player at a sprint <em>and</em> climbing. {@link #of} maps a live player onto this;
     * everything else in the class takes the enum, which is what makes it testable.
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
        /** Dry throat. Rising osmolality; early, and cheap to fix. */
        DRY_THROAT,
        /** Dry cough. The throat has been dry long enough to irritate. */
        DRY_COUGH,
        /** Dizziness. Circulating volume is falling. */
        DIZZY,
        /** The body is in trouble. Deeper drives do not add a new name, they worsen this. */
        EXHAUSTED
    }

    // ---- pool plumbing ---------------------------------------------------------------------

    /** A value's share of its pool, clamped to [0,1]. A zero or negative pool reads as empty. */
    public static double fraction(double value, double max) {
        if (max <= 0) return 0.0;
        return Math.max(0.0, Math.min(1.0, value / max));
    }

    /** How much of the reservoir is gone, 0 (full) to 1 (empty). */
    public static double deficit(double hydration, double maxHydration) {
        return 1.0 - fraction(hydration, maxHydration);
    }

    /**
     * Reservoir drain this tick. <b>Homeostatic:</b> the drain scales with how full the
     * reservoir still is, so a body that is losing water defends itself and the bleed slows as
     * it empties (ADH). This is the tier that "drains slow", and the activity multiplier is the
     * reason a standing player and a sprinting one dehydrate on different clocks.
     */
    public static double hydrationDrain(double hydrationFraction, Activity activity,
                                        double baseDrainPerTick) {
        return clamp01(hydrationFraction) * activity.multiplier * Math.max(0.0, baseDrainPerTick);
    }

    /**
     * The visible thirst — the drive — out of the two pools (D-050): osmolality (deficit),
     * tempered by the fast pool's immediate relief.
     *
     * <p>A full fast pool halves the drive, and that is the whole physical story of "why does
     * a drink help before the water reaches the blood": relief is immediate, hydration is not.
     * Monotonic in deficit for every pool level, so a worsening body can never read as less
     * thirsty while it holds its water steady.
     *
     * @param hydrationDeficit how much of the reservoir is gone, 0..1
     * @param fastPoolFraction how full the fast pool is, 0..1 (1 = just drank plenty)
     */
    public static double driveFraction(double hydrationDeficit, double fastPoolFraction) {
        double deficit = clamp01(hydrationDeficit);
        double relief = 1.0 - RELIEF_TEMPER * clamp01(fastPoolFraction);
        return clamp01(deficit * relief);
    }

    /**
     * The symptom the body is currently expressing, from the same two pools and the same
     * tempering as {@link #driveFraction}: a ladder against the drive, evaluated
     * most-severe-first so a player who is both thirsty and badly dehydrated gets the bad
     * symptom, not the early one.
     */
    public static Symptom symptomOf(double hydrationDeficit, double fastPoolFraction) {
        double drive = driveFraction(hydrationDeficit, fastPoolFraction);
        if (drive >= EXHAUSTED_DRIVE) return Symptom.EXHAUSTED;
        if (drive >= DIZZY_DRIVE) return Symptom.DIZZY;
        if (drive >= DRY_COUGH_DRIVE) return Symptom.DRY_COUGH;
        if (drive >= DRY_THROAT_DRIVE) return Symptom.DRY_THROAT;
        return Symptom.NONE;
    }

    // ---- the tick -------------------------------------------------------------------------

    /**
     * The one rate that governs how fast the fast pool empties into the reservoir. A fraction
     * of the pool per tick, so "a drink rehydrates you over a few seconds" is one knob.
     *
     * @param ratePerTick fraction of the fast pool transferred per tick, (0,1]
     */
    public record PercolationTuning(double ratePerTick) {

        public PercolationTuning {
            if (ratePerTick <= 0 || ratePerTick > 1) {
                throw new IllegalArgumentException(
                        "ratePerTick must be in (0,1], got " + ratePerTick);
            }
        }

        /**
         * The shipped value: 0.5% of the fast pool per tick, so a full pool (20 units) reaches
         * the reservoir over ~50 s of ticking. Slower than the near-instant fill, which is the
         * whole point — fast relief, slower rehydration.
         */
        public static PercolationTuning defaults() {
            return new PercolationTuning(0.005);
        }
    }

    /**
     * Moves fast-pool water into the reservoir.
     *
     * <p>The pool always drains at its rate. What fits into the reservoir is absorbed; what
     * does not fit (a full tank, or a pool bigger than the deficit) is excreted. The pool must
     * drain even when there is no room, otherwise a full-hydration player who drinks would pin
     * the pool at maximum forever — relief stuck on, drinking endlessly wasted.
     */
    public static void percolate(Thirst thirst, PercolationTuning tuning) {
        double pool = thirst.getThirst();
        double leaving = pool * tuning.ratePerTick();
        double room = thirst.getMaxHydration() - thirst.getHydration();
        double absorbed = Math.min(leaving, Math.max(0.0, room));
        thirst.setHydration(thirst.getHydration() + absorbed);
        thirst.setThirst(pool - leaving);
    }

    /**
     * Applies a drink: fills the fast pool — the water is now <em>in the body but not in
     * {@code hydration}</em>. The pool is what produces immediate relief; the reservoir catches
     * up as it percolates. Overflow beyond the pool's maximum is wasted (D-050 leaves
     * "drinking refused at full pool" undecided; this slice wastes it and lets the player learn
     * the pool ceiling by feel).
     */
    public static void drink(Thirst thirst, double amount) {
        thirst.setThirst(thirst.getThirst() + Math.max(0.0, amount));
    }

    /**
     * Advances both pools one tick and returns the symptom to express.
     *
     * <p>Drain first (the deficit read by the drive is the post-drain water), then percolation
     * (a drink taken earlier finally arrives), then symptoms from the resulting state.
     *
     * @param hydrationDrainPerTick reservoir baseline, before the activity multiplier
     * @param tuning                the percolation rate; see {@link PercolationTuning}
     */
    public static Symptom tick(Thirst thirst, Activity activity,
                               double hydrationDrainPerTick, PercolationTuning tuning) {
        thirst.setHydration(thirst.getHydration()
                - hydrationDrain(thirst.getHydrationFraction(), activity, hydrationDrainPerTick));
        percolate(thirst, tuning);
        return symptomOf(deficit(thirst.getHydration(), thirst.getMaxHydration()),
                thirst.getThirstFraction());
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }
}