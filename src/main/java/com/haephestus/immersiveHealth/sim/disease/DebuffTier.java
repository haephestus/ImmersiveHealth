package com.haephestus.immersiveHealth.sim.disease;

/**
 * One rung of a debuff's ladder: the magnitude at which it applies an amplitude, and for how long.
 *
 * <p>The debuff owns this ladder, not the syndrome. That is the whole point of the debuff layer: a
 * syndrome contributes its severity to a named debuff, and the debuff decides what that summed
 * magnitude means. A {@code weakness} at magnitude 0.6 and a {@code weakness} at magnitude 0.4 are
 * the same debuff seen at different depths, and the ladder is the single place that turns depth
 * into a vanilla amplitude.
 *
 * <p>Thresholds are inclusive. Only pure values:
 * the effect id lives on {@link DebuffDef}, so the sim stays free of game types (D-044).
 */
public record DebuffTier(double threshold, int amplifier, int durationTicks) {

    public DebuffTier {
        if (threshold < 0.0 || threshold > 1.0) {
            throw new IllegalArgumentException("debuff tier threshold must be in 0..1: " + threshold);
        }
        if (amplifier < 0) {
            throw new IllegalArgumentException("debuff tier amplifier must not be negative: " + amplifier);
        }
        if (durationTicks <= 0) {
            throw new IllegalArgumentException("debuff tier duration must be positive: " + durationTicks);
        }
    }
}
