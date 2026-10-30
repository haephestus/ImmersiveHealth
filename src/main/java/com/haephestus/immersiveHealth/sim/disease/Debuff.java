package com.haephestus.immersiveHealth.sim.disease;

import java.util.Objects;

/**
 * An atomic, named presentation the body can be under — the unit a syndrome is built out of.
 *
 * <p>A {@link Syndrome} is a clinical state ("anaemia"); a debuff is the mechanical thing the
 * player feels ("slowed motion"). One syndrome composes one or more debuffs, and the same debuff is
 * shared by every syndrome that produces it, so a body with two failing systems feels one summed
 * {@code weakness} rather than two copies of it. That is what {@link DebuffLedger} exists to do.
 *
 * <p>Keyed by a stable, namespaced string id rather than an enum for the same reason {@link
 * Syndrome} is: the id is what a syndrome's data names and what {@link Debuffs} looks a definition
 * up by. Equality is by id, so a key rebuilt from data is the same key as the constant.
 */
public record Debuff(String id) {

    public Debuff {
        Objects.requireNonNull(id, "debuff id");
        if (id.isBlank()) {
            throw new IllegalArgumentException("debuff id must not be blank");
        }
    }

    @Override
    public String toString() {
        return this.id;
    }
}
