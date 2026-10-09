package com.haephestus.immersiveHealth.sim.disease;

import java.util.Objects;

/**
 * A clinically-recognised presentation, shared across whatever causes produce it.
 *
 * <p>This is the entity that lets a bacterial wound infection, a viral influenza and a
 * nutritional anaemia all be reasoned about by the same code: they do not each get their own
 * symptom list, they <em>contribute to</em> a shared presentation whose severity is aggregated
 * across all contributors.
 *
 * <p>A value type keyed by a stable, namespaced string id rather than an enum, because the
 * syndrome set is data: each definition is a JSON file loaded through {@link SyndromeData}, and
 * the same machinery loads pack-added definitions without a recompile. An enum would make each
 * syndrome a compile-time constant and close that door. {@link Syndromes} still names every
 * first-party syndrome as a constant so code reads as {@code sink.add(ANEMIA, ...)} instead of
 * string literals.
 *
 * <p>Equality is by id, so a syndrome rebuilt by a loader is the same key as the constant.
 */
public record Syndrome(String id) {

    public Syndrome {
        Objects.requireNonNull(id, "syndrome id");
        if (id.isBlank()) {
            throw new IllegalArgumentException("syndrome id must not be blank");
        }
    }

    @Override
    public String toString() {
        return this.id;
    }
}
