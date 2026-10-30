package com.haephestus.immersiveHealth.capabilities;

/**
 * A field dressing applied to a {@link BodyRegion}: the persistent, removable thing a
 * player does to a wound, as opposed to a one-shot chemical treatment.
 *
 * <p><b>Why this is stored state and not derived from {@link WoundType}.</b> A bandaged
 * cut and an open cut are the same wound, the same health, the same everything else — a
 * flag set cannot tell them apart. The difference is entirely in what has been put over
 * the wound, so it has to be its own field, exactly as {@code bleed} is
 * ({@link Injury.RegionState#getBleeding()}).
 *
 * <p><b>Why one enum and not two booleans.</b> A region wears at most one dressing: you do
 * not bandage over a tourniquet, and putting a tourniquet on replaces whatever was there.
 * Modelling the two as independent flags would allow a state — bandaged <em>and</em>
 * tourniqueted — that has no meaning and no defined bleed. The enum makes that state
 * unrepresentable.
 *
 * <p><b>Clotting agent is deliberately absent.</b> A clotting agent is consumed on use and
 * changes the wound there and then; it does not sit on the body afterwards. It needs no
 * persistent state, so it is an operation in
 * {@link com.haephestus.immersiveHealth.sim.WoundCare}, not a value here.
 */
public enum Dressing {

    /** Bare skin. */
    NONE,

    /** Cloth over a wound: holds light external bleeding, and a knock takes it off. */
    BANDAGE,

    /**
     * A small adhesive patch for a scrape: holds only light external bleeding, and is
     * consumed outright rather than left in place. See {@code sim.WoundCare#applyPlaster}.
     *
     * <p>It is a separate dressing rather than a second tier of bandage because the two are
     * not the same thing in the world: a plaster is disposable and single-use, a bandage is
     * a reusable cloth. That difference is the whole reason to have both — a player who has
     * run out of plasters still has bandages, and the panel should not pretend otherwise.
     */
    PLASTER,

    /**
     * A tourniquet: stops the flow by cutting circulation, and is killing the limb it is
     * on for as long as it stays. See {@code sim.WoundCare}'s ischemia tick.
     */
    TOURNIQUET;

    /**
     * Reverse lookup by name, for NBT. Case-sensitive, matching
     * {@link WoundType#byName(String)} and for the same reason: an enum identifier that is
     * misspelled in a save should be a loud fall-back to {@link #NONE}, not a silent match.
     *
     * @return the matching dressing, or null if the name is not one
     */
    public static Dressing byName(String name) {
        for (Dressing dressing : values()) {
            if (dressing.name().equals(name)) return dressing;
        }
        return null;
    }
}
