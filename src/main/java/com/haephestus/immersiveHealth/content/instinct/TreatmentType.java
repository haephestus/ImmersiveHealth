package com.haephestus.immersiveHealth.content.instinct;

/**
 * The wound-care operations the treatment panel names.
 *
 * <p>All but one are purely regional. {@link #DISINFECT} is the exception: cleaning a wound also
 * reaches the disease model, where it prevents a wound infection on the cleaned region — see
 * {@code Treatment.disinfect(player, injury, region)}. The behaviour lives on the operation, not
 * here; this enum only names the choices.
 */
public enum TreatmentType {
    BANDAGE,
    CLOTTING,
    TOURNIQUET,
    SPLINT,
    /** Cleaning a wound: wound-care, plus topical prevention of a wound infection. */
    DISINFECT,
    /**
     * Taking a dressing or splint back off a region. Unlike the other operations this spends no
     * item: it un-does state instead of adding it. On removal the old dressing comes back as an
     * item (a dirty bandage; a tourniquet is re-usable), but a splint is cut apart — see the
     * {@code ApplyTreatmentToRegionPacket} REMOVE branch for the yields.
     */
    REMOVE
}
