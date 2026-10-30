package com.haephestus.immersiveHealth.sim;

/**
 * The two-fuel energy model, in fractions and absolute units only.
 *
 * <p><b>Pure.</b> No {@code Player}, no Minecraft types, no config reads — every rate and endpoint
 * arrives as an argument. Same contract as {@link Hydration} and {@link Starvation}, for the same
 * reason: the model unit-tests in milliseconds and the event layer is reduced to plumbing.
 *
 * <h2>Two fuels, one readout</h2>
 * The body carries two energy stores that are spent on different clocks and answer different
 * questions:
 *
 * <ul>
 *   <li><b>Stamina</b> is the fast anaerobic pool (ATP-PCr + glycolysis, fed by muscle glycogen
 *       via blood glucose). It is spent by <em>explosive</em> work — sprint, jump, melee, parkour
 *       — and it is what permits <em>true sprint speed</em>. It is small and refills quickly.</li>
 *   <li><b>Endurance</b> is the slow aerobic reserve (beta-oxidation, fat). It is the
 *       <em>long</em> tank: total sub-maximal work, measured in minutes to a day, not seconds. It
 *       is tapped only once stamina is dry.</li>
 * </ul>
 *
 * <p>The two are sequential, not blended: movement spends stamina first and only the overflow is
 * paid out of endurance. That is an abstraction — real aerobic metabolism contributes from the
 * first stride — and it is recorded here so nobody mistakes it for physiology. What it buys is a
 * legible two-speed feel: full sprint while stamina lasts, a capped jog on endurance, and the
 * floor when both are gone.
 *
 * <h2>Speed is the readout, not a bar</h2>
 * The player does not read a stamina number to know their state; they read their speed. {@link
 * #speedMultiplier} is the whole point of keeping two fuels: {@link Fuel#ANAEROBIC} = full speed,
 * {@link Fuel#AEROBIC} = a jog whose ceiling eases from {@link #UNFIT_JOG_SPEED} to
 * {@link #ELITE_JOG_SPEED} as conditioning rises, {@link Fuel#DEPLETED} = the floor. The aerobic
 * ceiling is deliberately below 1.0 even at elite conditioning: fat oxidation cannot match
 * glycolysis for peak power, which is exactly why the second speed is a jog and not a sprint.
 */
public final class Kinesis {

    // ---- speed ceilings -------------------------------------------------------------------

    /** Full sprint, while any stamina remains. */
    public static final double SPRINT_SPEED = 1.00;

    /** Jog ceiling for an untrained body (conditioning 0). */
    public static final double UNFIT_JOG_SPEED = 0.85;

    /** Jog ceiling for a fully trained body (conditioning 1). Still below {@link #SPRINT_SPEED}. */
    public static final double ELITE_JOG_SPEED = 0.97;

    /** The floor when both fuels are gone: exhausted, barely moving. */
    public static final double DEPLETED_SPEED = 0.70;

    private Kinesis() {}

    /** Which fuel is currently carrying the body, and therefore what the speed ceiling is. */
    public enum Fuel {
        /** Stamina remains: full sprint. */
        ANAEROBIC,
        /** Stamina dry, endurance remains: capped jog. */
        AEROBIC,
        /** Both dry: exhausted. */
        DEPLETED
    }

    /** Which fuel carries the body at the given levels. A negative value reads as empty. */
    public static Fuel fuelOf(double stamina, double endurance) {
        if (stamina > 0) return Fuel.ANAEROBIC;
        if (endurance > 0) return Fuel.AEROBIC;
        return Fuel.DEPLETED;
    }

    /**
     * The speed multiplier for the current fuel.
     *
     * @param conditioning 0 (untrained) to 1 (fully trained); clamps outside that range. Only the
     *                     aerobic ceiling reads it — an untrained body sprints as fast as a
     *                     trained one while stamina lasts, it just cannot hold it for long
     */
    public static double speedMultiplier(Fuel fuel, double conditioning) {
        double c = clamp01(conditioning);
        return switch (fuel) {
            case ANAEROBIC -> SPRINT_SPEED;
            case AEROBIC -> UNFIT_JOG_SPEED + (ELITE_JOG_SPEED - UNFIT_JOG_SPEED) * c;
            case DEPLETED -> DEPLETED_SPEED;
        };
    }

    /**
     * How much a fit body's stride costs relative to an untrained one, from running conditioning.
     *
     * <p><b>Anchored at the untrained body.</b> The multiplier is 1.0 at conditioning 0 and falls to
     * {@code 1 - efficiencyGain} at conditioning 1 — the same "training is a reward, never a debt"
     * rule as {@link #speedMultiplier} and {@code CombatForce}. An earlier stub proposed anchoring at
     * the fittest body ({@code 0.6 + 0.4 * conditioning}), which would have made everyone 40%
     * cheaper the moment the coupling landed; the elite endpoint is identical, only the reference
     * point moves to the body that has trained nothing.
     *
     * <p>Fitness buys a cheaper stride, not a faster tank — see
     * {@code KinesisModifiers#staminaRegenMultiplier}, which deliberately does not read conditioning.
     * Stacking both would compound into a trained player who cannot be tired.
     *
     * @param conditioning   0 (untrained) to 1 (fully trained); clamps outside that range
     * @param efficiencyGain the fraction of the untrained cost that training can remove (0.4 = 40%)
     * @return 1.0 untrained, {@code 1 - efficiencyGain} at full conditioning
     */
    public static double drainEfficiency(double conditioning, double efficiencyGain) {
        return 1.0 - clamp01(conditioning) * Math.max(0.0, efficiencyGain);
    }

    /**
     * Endurance duration at the given conditioning, as a linear ramp between the unfit and elite
     * endpoints, then clamped to a hard cap.
     *
     * <p>The cap is the load-bearing part. No amount of training lets a body jog indefinitely;
     * glycogen depletion, tendon/joint stress, hydration loss and mental fatigue limit it
     * regardless of fitness. Fitness moves the body between the two endpoints and <em>never past
     * the cap</em>, which is why the cap is a separate argument rather than just "elite".
     *
     * @param conditioning  0..1, clamped
     * @param unfitSeconds  duration at conditioning 0
     * @param eliteSeconds  duration at conditioning 1
     * @param capSeconds    absolute ceiling; the result is {@code min(ramp, cap)}
     */
    public static double enduranceSeconds(double conditioning, double unfitSeconds,
                                          double eliteSeconds, double capSeconds) {
        if (unfitSeconds < 0 || eliteSeconds < 0 || capSeconds < 0) {
            throw new IllegalArgumentException("durations must be >= 0, got "
                    + unfitSeconds + "/" + eliteSeconds + "/" + capSeconds);
        }
        double ramp = unfitSeconds + (eliteSeconds - unfitSeconds) * clamp01(conditioning);
        return Math.min(ramp, capSeconds);
    }

    /**
     * Spend {@code amount} of fuel: stamina first, then a fraction of the overflow out of
     * endurance.
     *
     * <p><b>This is the single copy of the drain rule.</b> It previously existed three times with
     * two different answers ({@code KinesisEvents} applied {@code overflowRatio}, combat and
     * parkour did not), which meant the same effort cost different endurance depending on which
     * code path counted it. Keeping it here, with the ratio as a parameter, is what stops that
     * recurrence — a caller cannot introduce a fourth opinion without deleting this method.
     *
     * <p>{@code overflowRatio} is the fraction of the overflow actually charged to endurance,
     * matching the shipped intent that endurance is a deep reserve rather than a mirror of
     * stamina. The result is clamped so endurance cannot go negative.
     *
     * @return new levels; the input is not mutated
     */
    public static Levels spend(Levels levels, double amount, double overflowRatio) {
        if (amount <= 0) return levels;
        double stamina = levels.stamina();
        if (stamina >= amount) {
            return new Levels(stamina - amount, levels.endurance());
        }
        double overflow = amount - stamina;
        double endurance = Math.max(0.0, levels.endurance() - overflow * clamp01(overflowRatio));
        return new Levels(0.0, endurance);
    }

    /**
     * Additive recovery, clamped to the caps.
     *
     * <p>Recovery is never gated on a single input: stamina recovers from rest <em>plus</em> water
     * <em>plus</em> glucose; endurance from rest <em>plus</em> eating <em>plus</em> sleeping well.
     * Each contribution is simply summed by the caller and passed here. Negative deltas are
     * ignored — recovery cannot itself spend.
     */
    public static Levels recover(Levels levels, double staminaDelta, double enduranceDelta,
                                 double maxStamina, double maxEndurance) {
        double stamina = Math.min(maxStamina, levels.stamina() + Math.max(0.0, staminaDelta));
        double endurance = Math.min(maxEndurance, levels.endurance() + Math.max(0.0, enduranceDelta));
        return new Levels(stamina, endurance);
    }

    /**
     * Immutable fuel levels in absolute units. {@link #fuel()} is the convenience read for the
     * current {@link Fuel}.
     */
    public record Levels(double stamina, double endurance) {

        public Levels {
            if (stamina < 0 || endurance < 0) {
                throw new IllegalArgumentException("levels must be >= 0, got " + stamina + "/" + endurance);
            }
        }

        public Fuel fuel() {
            return fuelOf(stamina, endurance);
        }
    }

    private static double clamp01(double v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }
}
