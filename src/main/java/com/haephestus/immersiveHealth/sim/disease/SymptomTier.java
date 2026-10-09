package com.haephestus.immersiveHealth.sim.disease;

import java.util.Objects;

/**
 * One rung of a syndrome's symptom ladder: the severity at which it begins, and the effect it
 * applies at that rung.
 *
 * <p>The effect is stored as a namespaced <em>id string</em>, not a {@code MobEffect}. The sim
 * layer must construct and be tested without the game's registries bootstrapped (D-044), so it
 * cannot hold registry objects; the id is a pure value the game layer resolves when it applies
 * the symptom. That resolution living at the boundary is the same seam the markers use when they
 * become {@link com.haephestus.immersiveHealth.sim.Biomarkers}.
 *
 * <p>Thresholds are inclusive. A tier at 0.5 is active at exactly severity 0.5 — the same
 * boundary semantics {@code NutritionSyndromes.amplifier} used, kept so the migration is
 * behaviour-preserving.
 */
public record SymptomTier(double threshold, String effectId, int amplifier, int durationTicks) {

    public SymptomTier {
        Objects.requireNonNull(effectId, "effectId");
        if (effectId.isBlank()) {
            throw new IllegalArgumentException("effectId must not be blank");
        }
        if (threshold < 0.0 || threshold > 1.0) {
            throw new IllegalArgumentException("threshold must be 0..1, was " + threshold);
        }
        if (amplifier < 0) {
            throw new IllegalArgumentException("amplifier must be >= 0, was " + amplifier);
        }
        if (durationTicks <= 0) {
            throw new IllegalArgumentException("durationTicks must be > 0, was " + durationTicks);
        }
    }
}
