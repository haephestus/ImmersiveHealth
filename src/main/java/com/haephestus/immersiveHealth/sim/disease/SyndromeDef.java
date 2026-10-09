package com.haephestus.immersiveHealth.sim.disease;

import java.util.List;
import java.util.Objects;

/**
 * The data definition of one {@link Syndrome}: its display name and its symptom tiers.
 *
 * <p>Separating the definition from the {@link Syndrome} key is what makes syndromes data. The
 * key is identity; this is behaviour, and it is a value — {@link SyndromeData} builds it from a
 * JSON file without touching Java. The files shipped under {@code data/immersivehealth/syndromes/}
 * are the first-party set; a pack supplies more of the same.
 *
 * <p>A syndrome with an empty tier list is legal: it is a presentation that is tracked and
 * aggregated but currently has no honest vanilla effect to apply. That is deliberately
 * representable rather than an error, because inventing an effect for a syndrome that has none
 * is the D-026 lie — a tracked-but-silent syndrome must be expressible without pretending.
 */
public record SyndromeDef(Syndrome syndrome, String display, List<SymptomTier> tiers) {

    public SyndromeDef {
        Objects.requireNonNull(syndrome, "syndrome");
        Objects.requireNonNull(display, "display");
        tiers = List.copyOf(tiers);
    }

    /**
     * The tiers active at a severity, lowest threshold first.
     *
     * <p>A syndrome can produce more than one effect at once (sepsis applies poison early and
     * weakness as it deepens). The caller applies each returned tier; whether an amplifier
     * survives the configured strength is {@code SymptomScaling}'s call, made at the boundary,
     * not here.
     */
    public List<SymptomTier> activeTiers(double severity) {
        return this.tiers.stream().filter(t -> severity >= t.threshold()).toList();
    }
}
