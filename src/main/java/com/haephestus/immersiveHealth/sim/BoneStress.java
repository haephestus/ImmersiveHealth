package com.haephestus.immersiveHealth.sim;

import com.haephestus.immersiveHealth.capabilities.Injury;

/**
 * Bones worsen with use. A cracked rib becomes a broken one if you keep swinging; a
 * fracture you keep walking on opens up.
 *
 * <p>This is the "chance of worsening with extended use" half of D-081's skeletal model.
 * The bone pool already says <em>how damaged</em> a bone is ({@code isCracked} between
 * intact and fractured); this class says what using it anyway <em>does</em> about that.
 *
 * <p>A fracture is special: grinding on itself bleeds a little <em>every use</em>,
 * deterministically ({@link #accrueStressBleed}), and the compound roll only governs
 * whether a use tears the callus loose. The bleed is an accumulating fact of load, not a
 * dice outcome — which is why delaying it is a matter of a smaller per-use figure, not a
 * rarer roll.
 *
 * <p><b>Pure.</b> The roll arrives as a double in [0,1) so the decision is testable and
 * the caller owns the randomness; the effects mutate the region state exactly the way
 * {@link BodyDamage} does. What counts as "a use" is the wiring's job ({@code
 * events.BoneStressEvents}): a landed swing for the arm that swung, sustained sprinting
 * for the legs that carried.
 *
 * <p><b>Why chance and not certainty.</b> A certainty rule ("swing once on a cracked
 * bone and it breaks") makes every crack a countdown the player can trivially respect by
 * doing nothing — the crack might as well be a fracture. A chance rule keeps the pressure
 * on without making the outcome foregone: most of the time you get away with it, and the
 * one time you do not is the story.
 */
public final class BoneStress {

    /**
     * Chance, per use event, that a cracked bone deepens toward a fracture. Two in a
     * hundred swings is "usually fine, occasionally not" — the tuned meaning of "extended
     * use" at the event cadence the wiring chooses.
     */
    public static final double CRACK_WORSEN_CHANCE = 0.02;

    /**
     * Chance, per use event, that a fracture being used compounds: the callus tears loose
     * and healing progress halves. Higher than the crack chance because a fractured bone
     * grinding on itself is worse than a hairline crack taking another load. The bleeding
     * itself is not on this gamble — see {@link #accrueStressBleed}.
     */
    public static final double FRACTURE_COMPOUND_CHANCE = 0.05;

    /**
     * How much bone a deepening crack loses, as a fraction of the region's bone pool. A
     * fifth of the pool per bad roll means roughly four unlucky uses take a crack the rest
     * of the way — long odds per event, real danger over a fight.
     */
    public static final float DEEPEN_FRACTION = 0.2f;

    /**
     * Bleeding torn open per use of a fractured limb, on the 0..1 severity scale — every
     * use, deterministically, not on the compound roll. A fracture grinds on itself with
     * every swing or stride; the tearing is no gamble, only the size of it is. 0.003 a use
     * means a long fight earns real blood loss instead of one catastrophic 0.3 on a lucky
     * roll — the delay is the point.
     */
    public static final float COMPOUND_BLEED_PER_USE = 0.003f;

    private BoneStress() {}

    /** What using a damaged bone did, this time. */
    public enum Outcome {
        /** The bone took the load. Nothing changed. */
        NONE,
        /** A crack deepened — measurably closer to a fracture. */
        DEEPENED,
        /** A fracture compounded — it opened, bleeds, and lost healing progress. */
        COMPOUNDED
    }

    /**
     * The decision: does this use event worsen the bone?
     *
     * <p>The chances arrive as arguments, not constants — same contract as
     * {@link Hemorrhage#damagePerSecond}: the sim owns the shape, the config owns the
     * rates, and the shipped defaults live here as the constants above.
     *
     * @param state           the region whose bone is being loaded
     * @param crackChance     chance per use that a crack deepens
     * @param compoundChance  chance per use that a fracture compounds
     * @param roll            a double in [0,1) — the caller's random draw
     */
    public static Outcome roll(Injury.RegionState state,
                              double crackChance, double compoundChance, double roll) {
        if (state.isFractured()) {
            return roll < compoundChance ? Outcome.COMPOUNDED : Outcome.NONE;
        }
        if (state.isCracked()) {
            return roll < crackChance ? Outcome.DEEPENED : Outcome.NONE;
        }
        return Outcome.NONE;
    }

    /**
     * The bleed a use of a <em>fractured</em> limb leaks — every use, unconditionally, the
     * slow tear the compound roll never was. Sits outside {@link #worsen} because the caller
     * must apply it to every use event, not only the 5% that produce a
     * {@link Outcome#COMPOUNDED}; it is the per-use load, not the gamble.
     *
     * <p>A cracked-but-not-fractured bone tears nothing — the tear is the fracture's gift,
     * and a crack keeps its own fate.
     */
    public static void accrueStressBleed(Injury.RegionState state) {
        if (!state.isFractured()) return;
        state.addBleeding(COMPOUND_BLEED_PER_USE);
    }

    /**
     * The effect of a worsening roll, applied to the region.
     *
     * <p>A deepened crack takes {@code DEEPEN_FRACTION} of the bone pool off — the crack
     * grows, and enough of them become the fracture they were always threatening to be.
     * A compounded fracture loses half its union progress — the callus the use tore
     * loose; the bleeding it leaked is {@link #accrueStressBleed}, applied to every use,
     * not gated on the roll.
     */
    public static void worsen(Injury.RegionState state, Outcome outcome) {
        switch (outcome) {
            case NONE -> {}
            case DEEPENED -> {
                state.addBoneDamage(state.getBoneMaxHealth() * DEEPEN_FRACTION);
                // A crack deepened to nothing IS the fracture it was threatening to be.
                // addBoneDamage only moves the pool — the flag is what the aggregate, the
                // splint rules and the penalties all read, so the transition completes here.
                if (state.getBoneHealth() <= 0f) {
                    state.setFractured(true);
                }
            }
            case COMPOUNDED -> state.setFractureHealing(state.getFractureHealing() * 0.5f);
        }
    }
}
