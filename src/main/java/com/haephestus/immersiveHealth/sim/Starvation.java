package com.haephestus.immersiveHealth.sim;

import com.haephestus.immersiveHealth.capabilities.Nutrition;

/**
 * The starvation model: which phase the body is in, how fast muscle is being wasted, and when
 * that waste becomes lethal.
 *
 * <p><b>Pure.</b> No {@code Player}, no Minecraft types, no config reads — every rate arrives
 * as an argument. That is what lets the whole model be unit-tested in milliseconds, and it is
 * why the phases live here as a <em>readout</em> rather than as stored state.
 *
 * <h2>The three phases</h2>
 * <ol>
 *   <li><b>Glycogen depletion.</b> Liver and muscle glycogen. Carbohydrate burns; insulin falls,
 *       glucagon rises. Everything else is intact and the body is not in trouble yet.</li>
 *   <li><b>Ketosis / lipolysis.</b> Adose tissue. With glycogen gone the liver mobilises fat and
 *       converts it to ketone bodies for the brain. Weeks, not days — this is the long phase
 *       and the one that should be survivable and reversible.</li>
 *   <li><b>Terminal starvation.</b> Vital organ and muscle protein. Fat is gone, so structural
 *       protein is catabolised for fuel. Nitrogen excretion spikes. Muscle is destroyed, and
 *       at enough of it, the body dies.</li>
 * </ol>
 *
 * <h2>Why phases are derived, not stored</h2>
 * A stored {@code phase} field is a second copy of a fact the pools already encode, and the two
 * drift the moment a datapack changes a pool depth or a player eats across a boundary. So
 * {@link #phaseOf} reads the pools. The cost is that the phase changes the instant a pool
 * empties, which is also the physically correct behaviour.
 *
 * <h2>Lethality</h2>
 * Nothing kills a starving player directly. {@link #lethalityPerTick} is zero until atrophy
 * passes {@link #LETHAL_ATROPHY_THRESHOLD}, then ramps — so death is the *consequence* of
 * accumulated wasting, never a timer that runs while the player is well fed. That is the
 * mechanism behind "atrophy decaying toward lethality", and it is what keeps D-008 intact: a
 * player who is starving but still has fat is in phase 2 with zero atrophy, cannot be dying,
 * and can always be pulled back by eating. Only a player who has exhausted fat <em>and</em>
 * been catabolising muscle for long enough is in danger, and by then there is no food left to
 * eat — which is a consequence rather than a trap.
 */
public final class Starvation {

    /**
     * Atrophy at which wasting begins to kill, and the fraction of that threshold-to-full at
     * which damage actually starts.
     *
     * <p>0.6 chosen so the last 40% of the range is survivable-if-fed: a player who reverses
     * course with enough time left recovers, one who does not does not. This is a balance
     * number and lives here rather than in config because it is not independently tunable —
     * it <em>is</em> the lethality curve, and exposing it invites setting it to 0 and
     * wondering where the starvation went.
     */
    public static final double LETHAL_ATROPHY_THRESHOLD = 0.6;

    /**
     * Damage per tick at full (atrophy = 1.0). Fractional HP, same units as
     * {@code BodyDamage}; 0.02 HP/tick is 24 HP/day, which is slow enough to be a death
     * rather than an emergency and fast enough to finish in under a day once it starts.
     */
    public static final double LETHAL_DAMAGE_PER_TICK = 0.005;

    private Starvation() {}

    /** Which starvation phase the body is in, derived from the pools. Never stored. */
    public enum Phase {
        /** Glycogen still available. Nothing is wrong yet. */
        GLYCOGEN_DEPLETION,
        /** Glycogen gone, mobilising fat. Weeks. Survivable and reversible by eating. */
        KETOSIS,
        /** Fat gone. Catabolising structural protein. This is the lethal one. */
        TERMINAL
    }

    /**
     * The phase implied by the current pools.
     *
     * <p>Threshold on carbohydrate rather than {@code == 0} is deliberate: the final sliver of a
     * pool is not a meaningful glycogen reserve, and keying the transition off "less than 1% of
     * capacity" means a player hovering near empty does not flicker between phases every tick.
     */
    public static Phase phaseOf(Nutrition nutrition) {
        if (nutrition.getCarbohydrateFraction() > 0.01) return Phase.GLYCOGEN_DEPLETION;
        if (nutrition.getFatFraction() > 0.01) return Phase.KETOSIS;
        return Phase.TERMINAL;
    }

    public static boolean isStarving(Nutrition nutrition) {
        return phaseOf(nutrition) != Phase.GLYCOGEN_DEPLETION;
    }

    /**
     * Applies one starvation tick: accumulates atrophy while muscle is being burned, recovers
     * it otherwise, and returns the damage to apply.
     *
     * <p>Recovery is deliberately slower than accumulation. Muscle takes far longer to rebuild
     * than to lose, and if the two rates were equal a player could oscillate across the lethal
     * threshold indefinitely and never actually die from a bad week of eating.
     *
     * @param cascade          breakdown from {@link Nutrition#drainCascading}
     * @param recoveryPerTick  atrophy regained per tick when not catabolising (config)
     * @param damagePerTickAtFull damage per tick at atrophy 1.0 (config)
     * @return fractional HP of damage to apply this tick; 0 when below the threshold
     */
    public static double tick(Nutrition nutrition, Nutrition.Cascade cascade,
                              double recoveryPerTick, double damagePerTickAtFull) {
        if (cascade.burningMuscle()) {
            // Atrophy gain scales with how hard the body is being forced to eat muscle, so a
            // player under greater energy demand while starving wastes faster than one lying
            // still — which is why a sprinting player starves faster and not only that.
            double proteinShare = nutrition.getMaxProtein() <= 0 ? 0
                    : Math.min(1.0, cascade.proteinCatabolised() / (nutrition.getMaxProtein() * 0.001));
            nutrition.setAtrophy(nutrition.getAtrophy() + 0.0005 * (1.0 + proteinShare));
        } else {
            nutrition.setAtrophy(nutrition.getAtrophy() - Math.max(0, recoveryPerTick));
        }
        return lethalityPerTick(nutrition.getAtrophy(), damagePerTickAtFull);
    }

    /**
     * Damage per tick as a function of atrophy: zero below the threshold, then linear to
     * {@code damagePerTickAtFull} at atrophy 1.0.
     */
    public static double lethalityPerTick(double atrophy, double damagePerTickAtFull) {
        if (atrophy < LETHAL_ATROPHY_THRESHOLD) return 0.0;
        double span = 1.0 - LETHAL_ATROPHY_THRESHOLD;
        double t = span <= 0 ? 1.0 : (atrophy - LETHAL_ATROPHY_THRESHOLD) / span;
        return Math.max(0, damagePerTickAtFull) * Math.min(1.0, t);
    }

    /** True once atrophy is far enough past the threshold that the outcome is decided. */
    public static boolean isTerminal(double atrophy) {
        return atrophy >= 0.9;
    }
}
