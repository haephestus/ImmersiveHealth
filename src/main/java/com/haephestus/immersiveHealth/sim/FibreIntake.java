package com.haephestus.immersiveHealth.sim;

/**
 * Dietary fibre as a rolling intake average, not a body store.
 *
 * <p><b>Pure arithmetic, no Minecraft types</b>, so it is testable in plain JUnit and so
 * {@code sim} keeps its zero-import property (D-025). The field it updates lives on
 * {@code Nutrition}, because it must persist per-player and round-trip NBT; this class owns
 * only the maths, exactly as {@link Starvation} owns the atrophy curve and {@link TissueRepair}
 * owns the healing rate.
 *
 * <h2>Why not a store</h2>
 * Fibre is not absorbed. There is no tissue pool of it, so a "fibre body store" has no referent
 * — and a tank that drains on a timer while the food table credits nothing for most of the game
 * would display a false deficiency to nearly every player (D-032).
 *
 * <h2>What this models instead</h2>
 * A 3-day exponentially-weighted mean of daily intake, in grams/day, read against a target. Eating
 * 30 g today does not "fill" anything; it raises the average, and the average decays toward zero
 * over three days if you stop. That is what a rolling window means, and it is the honest shape
 * for a quantity with no reservoir.
 *
 * <h2>Why exponentially weighted and not a real sliding window</h2>
 * A true sliding window needs 72000 ticks of history retained per player to average over. This is
 * one double that decays. The difference is that a single large meal three days ago lingers
 * slightly longer here than it would in a true mean — the approximation is generous to the
 * player, never punishing, and it costs one field instead of a ring buffer per body.
 */
public final class FibreIntake {

    /**
     * Fraction of the running average retained per tick.
     *
     * <p>Derived so the time constant is three Minecraft days: {@code 1 - exp(-1/72000)}. At
     * 24000 ticks/day, 72000 ticks is three days — the same constant the micronutrient drains
     * use as {@code pool/72000}, and deliberately so, because the target here <em>is</em> a
     * three-day mean. Written as the literal expansion rather than an {@code exp} call so the
     * number is inspectable and the test can assert it directly.
     */
    public static final double DECAY_PER_TICK = 1.0 / 72000.0;

    /** Ticks in the averaging window: three days at 24000 ticks/day. */
    public static final int WINDOW_TICKS = 72000;

    private FibreIntake() {}

    /**
     * Advances the rolling average by one tick with no new intake.
     *
     * <p>Strictly this is a decay toward zero, which for a value that means "grams per day
     * averaged over three days" is the right behaviour: stop eating fibre and the reading of your
     * recent intake falls, which is the fact the row is reporting.
     */
    public static double decay(double current) {
        return current - current * DECAY_PER_TICK;
    }

    /**
     * Folds one meal into the running average.
     *
     * <p>The addition is spread across the window rather than applied at once. A naive
     * {@code current + grams} would make eating 10 g of fibre spike the reading by 10 g/day
     * instantly and then sit there for three days, which is not what a daily average does —
     * one 10 g serving is 10 g spread over the day, not an extra 10 g/day on top of it.
     *
     * <p>Not clamped. An average has no maximum: a player who genuinely eats 60 g/day should see
     * 60, and the panel's ceiling is what decides whether that is too much. Clamping here would
     * hide the very number the row exists to show.
     *
     * @param current the current rolling average, grams/day
     * @param grams   fibre in this meal, grams; negative values are treated as zero
     * @return the updated rolling average, grams/day
     */
    public static double intake(double current, double grams) {
        return decay(current) + Math.max(0, grams) / WINDOW_TICKS;
    }

    /**
     * The reading as a fraction of target, for the panel's bar.
     *
     * <p>Uncapped above and floored at 0, matching {@link #intake}'s refusal to clamp. A full bar
     * is <em>not</em> "target met and no more" — see D-030: the bar maps this through a ceiling, so
     * a body far over target still reads as over rather than pinned at 1.0.
     *
     * @param gramsPerDay the rolling average
     * @param targetGrams the configured daily target; a non-positive target yields 0 rather than
     *                    a division by zero, so a misconfigured pack gets an empty bar and not a
     *                    crash
     */
    public static double fractionOfTarget(double gramsPerDay, double targetGrams) {
        return targetGrams <= 0 ? 0 : Math.max(0, gramsPerDay / targetGrams);
    }

    /**
     * How far below target this body is, 0 to 1 — 0 once the average meets the target.
     *
     * <p>The deficiency half of the row, and the only one fibre has: there is no such thing as
     * fibre toxicity, so unlike sodium (D-031) fibre has a floor and no ceiling of its own. The
     * panel supplies the ceiling.
     */
    public static double shortfall(double gramsPerDay, double targetGrams) {
        if (targetGrams <= 0) return 0;
        double f = gramsPerDay / targetGrams;
        return f >= 1.0 ? 0.0 : 1.0 - f;
    }
}