package com.haephestus.immersiveHealth.sim;

/**
 * The age model: what a body of a given age can still build and how fast it heals.
 *
 * <p><b>Pure.</b> No {@code Player}, no capability, no config reads — an age in years and a
 * boolean arrive as arguments. Same contract as {@link Kinesis}, {@link Bleeding} and
 * {@link CombatForce}. There is deliberately no {@code Age} capability and no per-player state:
 * age is a static scalar supplied by config ([[features/physical-development]]), read at the point
 * of use. If in-game aging over real time is ever wanted, that is a new capability and a new
 * decision, not a config tweak.
 *
 * <p><b>Why it exists as its own unit.</b> Age is a single input that gates two unrelated things —
 * the ceiling a body's musculature can reach, and the rate its absorption pool refills. Both are
 * multipliers on something else's arithmetic, so they are computed here and handed out, rather than
 * sprinkled as {@code if (age > 40)} branches through the event layer where they could drift apart.
 *
 * <h2>The curves</h2>
 * Both are piecewise-linear and anchored so that a body at the default age is <em>unchanged</em>:
 * the config default is the peak window, where both factors are exactly 1.0. Aging is a switch, not
 * a default penalty — with gating off, everything reads 1.0 and the mod behaves as though age did
 * not exist.
 *
 * <ul>
 *   <li><b>Ceiling</b> — a child is still developing, so its potential is a fraction that rises to
 *       1.0 at {@link #ADULT_YEARS}; the peak window holds at 1.0 through {@link #PEAK_END_YEARS};
 *       after that potential declines at {@link #CEILING_DECLINE_PER_YEAR} a year, floored so an
 *       old body can still train <em>something</em>.</li>
 *   <li><b>Regen factor</b> — recovery slows with age on the same shape but at half the rate,
 *       because healing slows more gently than peak strength. It floors higher (0.7 vs 0.4).</li>
 * </ul>
 *
 * <p>Both floors are reached exactly at {@link #MAX_YEARS}, so neither is decorative: a floor the
 * curve could not reach would be a constant claiming a guarantee it never applies.
 *
 * <p>The ceiling is a <em>cap on what can be reached</em>, never a target: training still starts at
 * zero and only climbs as far as the ceiling allows. A young body is not given muscle it has not
 * earned; it is merely allowed to earn more of it.
 */
public final class Age {

    /** At or below this age a body is still growing; the ceiling ramps from {@link #CHILD_CEILING}. */
    public static final int ADULT_YEARS = 18;

    /** The youngest a config can ask about. Below this the ceiling is simply the child floor. */
    public static final int MIN_YEARS = 0;

    /**
     * The eldest a config can ask about. Both curves reach their floor exactly here, so the floors
     * are not decorative: they are the endpoints of the decline, and the config range must match
     * this value or a settable age would silently clamp.
     */
    public static final int MAX_YEARS = 100;

    /** What a newborn's musculature potential is, as a fraction of an adult's. */
    public static final double CHILD_CEILING = 0.5;

    /** The ceiling holds at 1.0 up to here, then begins to decline. */
    public static final int PEAK_END_YEARS = 40;

    /** Potential lost per year of age past {@link #PEAK_END_YEARS}. */
    public static final double CEILING_DECLINE_PER_YEAR = 0.01;

    /** The lowest the ceiling can fall, reached at {@link #MAX_YEARS} — an old body can always train a little. */
    public static final double CEILING_FLOOR = 0.4;

    /** Recovery lost per year of age past {@link #PEAK_END_YEARS}; half the strength decline. */
    public static final double REGEN_DECLINE_PER_YEAR = 0.005;

    /** The lowest the regen factor can fall, reached at {@link #MAX_YEARS}. */
    public static final double REGEN_FLOOR = 0.7;

    private Age() {}

    /**
     * The fraction of full musculature potential a body of this age can reach.
     *
     * @param years    age in years; clamped to [{@link #MIN_YEARS}, {@link #MAX_YEARS}]
     * @param gatingOn false when age gating is switched off, in which case this is always 1.0
     * @return 1.0 at the peak window, down to {@link #CEILING_FLOOR} for the oldest bodies
     */
    public static double musculatureCeiling(int years, boolean gatingOn) {
        if (!gatingOn) return 1.0;
        int age = clampYears(years);
        if (age < ADULT_YEARS) {
            return CHILD_CEILING + (1.0 - CHILD_CEILING) * (age / (double) ADULT_YEARS);
        }
        if (age <= PEAK_END_YEARS) {
            return 1.0;
        }
        return Math.max(CEILING_FLOOR,
                1.0 - CEILING_DECLINE_PER_YEAR * (age - PEAK_END_YEARS));
    }

    /**
     * The multiplier on how fast the absorption pool refills at this age.
     *
     * @param years    age in years; clamped to [{@link #MIN_YEARS}, {@link #MAX_YEARS}]
     * @param gatingOn false when age gating is switched off, in which case this is always 1.0
     * @return 1.0 at the peak window, down to {@link #REGEN_FLOOR} for the oldest bodies
     */
    public static double regenFactor(int years, boolean gatingOn) {
        if (!gatingOn) return 1.0;
        int age = clampYears(years);
        if (age <= PEAK_END_YEARS) {
            return 1.0;
        }
        return Math.max(REGEN_FLOOR,
                1.0 - REGEN_DECLINE_PER_YEAR * (age - PEAK_END_YEARS));
    }

    private static int clampYears(int years) {
        if (years < MIN_YEARS) return MIN_YEARS;
        return Math.min(years, MAX_YEARS);
    }
}
