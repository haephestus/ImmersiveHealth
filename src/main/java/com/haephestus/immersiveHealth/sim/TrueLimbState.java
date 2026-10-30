package com.haephestus.immersiveHealth.sim;

import com.haephestus.immersiveHealth.capabilities.WoundType;

/**
 * The GROUND TRUTH for one body region, on the 0..1 scale the perception filter reads.
 * Derived from a {@link BodyInjurySnapshot}'s per-region data — never shown to the player.
 *
 * <p>Ported from the body-sense screen design. Pure, loader-free.
 *
 * @param fracture  0..1. A snapped bone, or the healing tail-end of one.
 * @param bleeding  0..1, straight from the snapshot.
 * @param bruise    0..1. Contusion depth: crushed tissue, swelling, no open wound.
 * @param infection 0..1. Not modelled per-region yet; rides as zero.
 * @param cold      0..1. How frozen the region is.
 * @param nerve     0..1. Nervous-system damage: a limb that cannot report on itself.
 */
public record TrueLimbState(float fracture, float bleeding, float bruise,
                            float infection, float cold, float nerve) {

    public static final TrueLimbState NONE = new TrueLimbState(0, 0, 0, 0, 0, 0);

    public static TrueLimbState from(BodyInjurySnapshot.Limb limb) {
        float fracture = limb.fractured() ? 1.0f : 0.0f;
        // A blunt wound is the crushing/contusion outcome: real internal tissue damage
        // with little external blood, which is exactly what "bruise" means here.
        float bruise = limb.wounds().contains(WoundType.BLUNT.name()) ? 0.5f : 0.0f;
        float nerve = limb.wounds().contains(WoundType.NEUROLOGICAL.name()) ? 0.7f : 0.0f;
        return new TrueLimbState(fracture, limb.bleeding(), bruise, limb.infection(),
                limb.cold(), nerve);
    }
}
