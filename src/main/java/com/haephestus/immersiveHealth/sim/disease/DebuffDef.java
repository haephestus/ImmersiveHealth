package com.haephestus.immersiveHealth.sim.disease;

import java.util.List;
import java.util.Objects;

/**
 * The definition of one {@link Debuff}: the vanilla effect it applies and the ladder that turns a
 * summed magnitude into an amplitude.
 *
 * <p>Separating the key from the definition mirrors {@link SyndromeDef}: the key is identity, this
 * is behaviour. The effect is a namespaced <em>id string</em>, never a {@code MobEffect} — the sim
 * layer must construct and be tested without the game's registries bootstrapped (D-044), so the
 * game boundary resolves the id when it applies the symptom, exactly as it does for syndrome data.
 *
 * <p>A debuff with an empty ladder is legal and deliberate: it is tracked and aggregated but
 * currently has no honest effect to apply. That is the same "no vanilla effect is a truthful proxy"
 * position {@link Syndromes} records, kept representable rather than papered over.
 */
public record DebuffDef(Debuff debuff, String effectId, List<DebuffTier> tiers) {

    public DebuffDef {
        Objects.requireNonNull(debuff, "debuff");
        Objects.requireNonNull(effectId, "effectId");
        if (effectId.isBlank()) {
            throw new IllegalArgumentException("debuff effectId must not be blank");
        }
        tiers = List.copyOf(tiers);
    }

    /** The tiers active at a summed magnitude, lowest threshold first. */
    public List<DebuffTier> activeTiers(double magnitude) {
        return this.tiers.stream().filter(t -> magnitude >= t.threshold()).toList();
    }
}
