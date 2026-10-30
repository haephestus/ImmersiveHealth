package com.haephestus.immersiveHealth.sim.disease;

import java.util.List;
import java.util.Objects;

/**
 * The data definition of one {@link Syndrome}: its display name and the {@link Debuff}s it composes.
 *
 * <p>Separating the definition from the {@link Syndrome} key is what makes syndromes data. The key
 * is identity; this is behaviour, and it is a value — {@link SyndromeData} builds it from a JSON
 * file without touching Java. The files shipped under {@code data/immersivehealth/syndromes/} are
 * the first-party set; a pack supplies more of the same.
 *
 * <p><b>A syndrome is a composition, not a ladder.</b> This record used to hold a list of raw
 * symptom tiers (an effect id per rung, per syndrome), which meant the same vanilla effect was
 * re-described by every syndrome that produced it and could not be added across them. Now a
 * syndrome names the debuffs it presents, flat; each debuff owns its own ladder, and
 * {@link DebuffLedger} sums a body's contributions per debuff so two causes of one effect stack
 * once, explicitly (D-060).
 *
 * <p>A syndrome with no debuffs is legal: a presentation that is tracked and aggregated but has no
 * honest vanilla effect to apply. That is deliberately representable rather than an error, because
 * inventing an effect for a syndrome that has none is the D-026 lie — a tracked-but-silent syndrome
 * must be expressible without pretending.
 */
public record SyndromeDef(Syndrome syndrome, String display, List<Debuff> debuffs) {

    public SyndromeDef {
        Objects.requireNonNull(syndrome, "syndrome");
        Objects.requireNonNull(display, "display");
        debuffs = List.copyOf(debuffs);
    }
}
