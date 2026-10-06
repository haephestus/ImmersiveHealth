package com.haephestus.immersiveHealth.sim;

import com.haephestus.immersiveHealth.capabilities.Thirst;

/**
 * The water model: two tiers, coupled, running at different speeds.
 *
 * <p><b>Pure.</b> No {@code Player}, no Minecraft types, no config reads — every rate arrives
 * as an argument, so the whole model unit-tests in milliseconds. Same contract as
 * {@link Starvation}, and for the same reason.
 *
 * <h2>Why two tiers and not one number</h2>
 * A single "hydration" value cannot express the thing a player actually experiences, because
 * two different failures are being averaged into it:
 *
 * <ul>
 *   <li><b>Hydration</b> — the reservoir. How much water is <em>in the body</em>. It drains
 *       slowly, because a body holds its water well, and it is spent by activity: running,
 *       jumping, fighting, parkour. Sweat is the loss. It is refilled by drinking.</li>
 *   <li><b>Thirst</b> — the drive. How thirsty you are <em>right now</em>. It is a signal, not
 *       a store: it tracks the body rather than accumulating on a clock, so it rises while you
 *       exert and falls when you stop. See {@link #driveTarget}.</li>
 * </ul>
 *
 * <p>The two are not independent, and that is the point. {@link #driveTarget} sets the drive from
 * two inputs: how hard the body is working, and how empty the reservoir already is. A body that
 * has lost water is a body whose osmolality has risen, and rising osmolality <em>is</em> what
 * thirst reports; sweat does the same thing faster and without emptying anything. So the drive
 * leads the reservoir under exertion and is floored by it during a passive bleed.
 *
 * <p>This is also why they can legitimately disagree, and why the disagreement is informative:
 * a player can be parched from a sprint while the reservoir is still nearly full (sweat lost
 * without replacing it), and can hold a nearly empty reservoir with the drive long since
 * settled, if the loss was slow enough to adapt to. One number would hide both states.
 *
 * <p><b>The drive is reversible, and that is the load-bearing property.</b> The first draft
 * built it as a monotonic per-tick rise with nothing ever subtracting, which made thirst a
 * stopwatch: a motionless player crossed {@link #DRY_THROAT_THIRST} in under three minutes and
 * then held nausea indefinitely with a 91%-full reservoir. A signal the body cannot switch off
 * teaches the player that the bar is a timer to be ignored. Relaxing toward a target instead
 * makes rest a cure, which is both true and legible.
 *
 * <h2>Symptom order is not severity order</h2>
 * The ladder in {@link #symptomOf} is deliberately split across the two tiers, because the body
 * does it that way. Mucous membranes dry on <em>concentration</em>, which rises at small deficits
 * and is what thirst reports — so {@link Symptom#DRY_THROAT} is keyed to <b>thirst</b> and can
 * fire while the reservoir is still nearly full. Dizziness and collapse are keyed to
 * <b>deficit</b>, because they are a function of falling <em>circulating volume</em>, and volume
 * only falls meaningfully once the reservoir is genuinely low. Thirst therefore precedes
 * dehydration, exactly as it does in a real body, and the gap between "thirsty" and "in trouble"
 * is the window where drinking still fixes everything cheaply.
 */
public final class Hydration {

    // ---- thresholds -----------------------------------------------------------------------

    /**
     * Thirst at which a dry throat starts. Keyed to the drive, not the deficit: this is the
     * symptom of rising concentration, and concentration rises well before volume falls.
     */
    public static final double DRY_THROAT_THIRST = 0.35;

    /** Reservoir deficit at which a dry throat becomes a dry cough. */
    public static final double COUGH_DEFICIT = 0.20;

    /** Reservoir deficit at which falling blood volume shows up as dizziness. */
    public static final double DIZZY_DEFICIT = 0.40;

    /** Reservoir deficit at which the body is in trouble rather than merely dry. */
    public static final double EXHAUSTED_DEFICIT = 0.65;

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
         *
         * @param fighting   taking or dealing damage this tick
         * @param airborne   more than a moment off the ground, so jumping and climbing both count
         * @param sprinting  the player is sprinting
         * @param moving     horizontal movement above the idle threshold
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
        /** Dry throat. Rising concentration; early, and cheap to fix. */
        DRY_THROAT,
        /** Dry cough. The throat has been dry long enough to irritate. */
        DRY_COUGH,
        /** Dizziness. Circulating volume is falling. */
        DIZZY,
        /** The body is in trouble. Deeper deficits do not add a new name, they worsen this. */
        EXHAUSTED
    }

    // ---- fractions ------------------------------------------------------------------------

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
     * Reservoir drain this tick. Slow, and activity-scaled — this is the tier that "drains slow",
     * and the reason a standing player and a sprinting one dehydrate on different clocks.
     */
    public static double hydrationDrain(Activity activity, double baseDrainPerTick) {
        return Math.max(0.0, baseDrainPerTick) * activity.multiplier;
    }

    /**
     * The drive's four rates, as one value so the group travels together and cannot be passed in
     * the wrong order. Three of them are fractions of the thirst pool, not per-tick amounts;
     * {@code relaxRatePerTick} is the only rate.
     *
     * @param restBaseline   where the drive settles for a still, fully hydrated body. Not zero,
     *                       because a body that is merely alive does ask for water
     * @param activityGain   how much exertion raises the target, at the top of the
     *                       {@link Activity} ladder. This is the term that makes thirst mean
     *                       something: sweat raises osmolality <em>now</em>
     * @param deficitGain    how strongly an emptying reservoir raises the target. This is the
     *                       slow floor under a passive bleed, long after exertion stops
     * @param relaxRatePerTick how fast the drive closes the gap to its target per tick, (0,1].
     *                       This is what makes the drive reversible
     */
    public record DriveTuning(double restBaseline, double activityGain,
                              double deficitGain, double relaxRatePerTick) {

        public DriveTuning {
            if (restBaseline < 0 || activityGain < 0 || deficitGain < 0) {
                throw new IllegalArgumentException("drive gains must be >= 0, got "
                        + restBaseline + "/" + activityGain + "/" + deficitGain);
            }
            if (relaxRatePerTick <= 0 || relaxRatePerTick > 1) {
                throw new IllegalArgumentException(
                        "relaxRatePerTick must be in (0,1], got " + relaxRatePerTick);
            }
        }

        /**
         * The shipped values. {@code restBaseline} is deliberately tiny: the bug this replaced
         * made a standing player permanently nauseated because the drive free-ran on a clock,
         * and the whole correction is that a still, hydrated body settles near satisfied.
         *
         * <p>{@code activityGain} of 0.55 puts a walking player at ~0.11, a sprinter at ~0.33
         * (just under {@link #DRY_THROAT_THIRST}) and a parkouring player at ~0.57 — so
         * exertion alone can cross the dry-throat threshold, which is what makes the drive
         * report exertion rather than merely the passage of time.
         */
        public static DriveTuning defaults() {
            return new DriveTuning(0.02, 0.55, 1.0, 0.01);
        }
    }

    /**
     * Where the drive settles, as a fraction of its pool: 0 satisfied, 1 parched.
     *
     * <p>This replaced a monotonic per-tick <em>rise</em>, and the reason is the whole point of
     * the rewrite. The old drive added a fixed amount every tick with nothing ever subtracting,
     * so it was not a physiological signal at all — it was a stopwatch. A player standing
     * perfectly still in a lit room reached the dry-throat threshold in ~2.9 minutes and stayed
     * nauseated for as long as they declined to find water, while their reservoir still read
     * 91% full. A signal the body cannot switch off is not a signal.
     *
     * <p>A target makes the drive a <em>state</em>: it rises while you exert and falls when you
     * stop, so resting genuinely recovers it and the symptom clears without a drink.
     *
     * @param deficit how much of the reservoir is gone, 0..1
     */
    public static double driveTarget(double deficit, Activity activity, DriveTuning tuning) {
        return clamp01(tuning.restBaseline()
                + tuning.activityGain() * exertion(activity)
                + tuning.deficitGain() * clamp01(deficit));
    }

    /**
     * Where the body sits on the {@link Activity} ladder, 0 at rest to 1 at parkour.
     *
     * <p>Normalised against the ladder's own ends rather than against the raw multiplier, so
     * adding a rung to {@link Activity} rescales exertion instead of silently making every
     * existing gain too small.
     */
    public static double exertion(Activity activity) {
        double span = Activity.PARKOUR.multiplier - Activity.RESTING.multiplier;
        return clamp01((activity.multiplier - Activity.RESTING.multiplier) / span);
    }

    /**
     * Moves the drive one tick toward its target.
     *
     * <p>The sign is what fixes the bug: when the target <em>falls</em> the drive falls with it.
     * Nothing in this method can only ever add.
     *
     * @param thirstFraction where the drive is now, 0..1
     * @param target         where it is heading, 0..1
     * @param ratePerTick    fraction of the remaining gap closed this tick
     */
    public static double relax(double thirstFraction, double target, double ratePerTick) {
        double rate = Math.max(0.0, Math.min(1.0, ratePerTick));
        return clamp01(thirstFraction + (target - thirstFraction) * rate);
    }

    // ---- symptoms -------------------------------------------------------------------------

    /**
     * The symptom the body is currently expressing.
     *
     * <p>Evaluated most-severe-first so a player who is both thirsty and badly dehydrated gets
     * the bad symptom, not the early one. Both arguments are fractions, not absolute amounts,
     * because the tiers are compared against different-sized pools and the thresholds are only
     * meaningful as proportions.
     */
    public static Symptom symptomOf(double hydrationDeficit, double thirstFraction) {
        double deficit = clamp01(hydrationDeficit);
        double thirst = clamp01(thirstFraction);
        if (deficit >= EXHAUSTED_DEFICIT) return Symptom.EXHAUSTED;
        if (deficit >= DIZZY_DEFICIT) return Symptom.DIZZY;
        if (deficit >= COUGH_DEFICIT) return Symptom.DRY_COUGH;
        if (thirst >= DRY_THROAT_THIRST) return Symptom.DRY_THROAT;
        return Symptom.NONE;
    }

    // ---- the tick -------------------------------------------------------------------------

    /**
     * Advances both tiers one tick and returns the symptom to express.
     *
     * <p>The reservoir is spent ({@code -=}) and the drive is <em>relaxed toward a target</em>.
     * Note the asymmetry is now in the opposite place from the first draft: the reservoir only
     * ever falls until something refills it, while the drive is a signal that follows the body
     * and so can move either way.
     *
     * <p>The deficit is sampled <em>after</em> the reservoir drains, so a sprint's water cost is
     * felt by the drive on the same tick rather than one tick late.
     *
     * @param hydrationDrainPerTick reservoir baseline, before the activity multiplier
     * @param tuning                the drive's rates; see {@link DriveTuning}
     */
    public static Symptom tick(Thirst thirst, Activity activity,
                               double hydrationDrainPerTick, DriveTuning tuning) {
        thirst.setHydration(thirst.getHydration()
                - hydrationDrain(activity, hydrationDrainPerTick));
        double deficit = deficit(thirst.getHydration(), thirst.getMaxHydration());
        thirst.setThirst(thirst.getMaxThirst() * relax(
                thirst.getThirstFraction(),
                driveTarget(deficit, activity, tuning),
                tuning.relaxRatePerTick()));
        return symptomOf(deficit, thirst.getThirstFraction());
    }

    /**
     * Applies a drink.
     *
     * <p>Drinking fills the reservoir and satisfies the drive, and it satisfies the drive
     * <em>completely</em> rather than by the same amount. That asymmetry is deliberate: a drink
     * relieves thirst at once, but the water is still to be absorbed, so the reservoir climbs
     * over the following seconds. A player who has just drunk is not thirsty, and is not yet
     * rehydrated — which is the gap {@link #symptomOf} reads to separate the two tiers.
     *
     * @param amount reservoir units to add
     */
    public static void drink(Thirst thirst, double amount) {
        thirst.setHydration(thirst.getHydration() + Math.max(0.0, amount));
        thirst.setThirst(0.0);
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }
}