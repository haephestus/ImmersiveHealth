package com.haephestus.immersiveHealth.sim;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.Micronutrients.Micronutrient;

/**
 * One pass of fracture repair — bone mending, as opposed to {@link TissueRepair}'s soft
 * tissue. Pure logic: no events, no entities, no config reads — every rate arrives as an
 * argument.
 *
 * <p><b>Why a second pass next to {@code TissueRepair} rather than a branch in it.</b> Bone is
 * built from different material than tissue. Soft tissue runs on protein: a wound closes by
 * laying down collagen, and protein is spent doing it. Bone additionally has to
 * <em>mineralise</em> — laid down as collagen first, then impregnated with calcium phosphate
 * into the load-bearing thing a limb can lean on. So the two repairs read different stores,
 * fail against different shortages, and a fracture can sit there unfilled next to a
 * completely well-fed, fully-healed-elsewhere body because it is short of calcium rather
 * than of protein. That is not a special case on a flat rate; it is what bone is.
 *
 * <p><b>The materials, and why these two.</b> Calcium is the mineral that actually goes in —
 * the store is 1000 mg against a real body's ~1 kg, and it is the one that empties. Vitamin D
 * is the cofactor that makes dietary calcium absorbable at all, which is why rickets is a
 * disease of sunlight deprivation rather than of not enough milk, and why its vanilla supply
 * is daylight rather than a food column. Its store is tiny (0.015 mg, three days of reserve)
 * precisely because it is a regulator and not a building block. A player can therefore mend
 * bones by being outdoors, or not at all in a cave, and that is the honest read.
 *
 * <p><b>Three gates, in the order the real healing depends on them:</b>
 * <ul>
 *   <li><b>The limb must be splinted.</b> This is the load-bearing one and it is the spec's
 *       ordering — stop the bleeding, then splint, then wait. A fracture that is not held
 *       does not heal at all. It is not punishment, it is the whole reason the splint exists
 *       past the bleeding check.</li>
 *   <li><b>Calcium and vitamin D must both be on hand.</b> The building block and the cofactor
 *       that delivers it. Running out of either stops the mending, and each is charged for the
 *       progress it paid for.</li>
 *   <li><b>The limb must still be broken.</b> A region that is not fractured is not this
 *       pass's business.</li>
 * </ul>
 * With any of them missing the pass costs nothing, which is what distinguishes this from a
 * timer: the same fracture mends quickly or barely at all depending on whether the limb is
 * held and what the body is short of, not on how long the player has been alive.
 *
 * <p><b>The curve is two-phase, and that is the part that makes it real.</b> Callus forms
 * first and fast, covering the break with soft bone; consolidation is the slow deposition that
 * mineralises it and dominates the total. So the rate at the start of healing is
 * {@link #CONSOLIDATION_SLOWDOWN} times the rate at the end, with the changeover
 * at {@link #CONSOLIDATION_START}. A single flat rate is the honest approximation of neither
 * phase.
 *
 * <h2>Deliberate approximations</h2>
 * <ul>
 *   <li><b>Vitamin D is consumed as a cost rather than modelled as a pure regulator.</b>
 *       Physically it is a hormone: it is not deposited into the bone, it controls how much
 *       calcium the gut absorbs. Modelling it as a store that bone-healing spends is the
 *       game-timescale compromise every mineral store here already makes, and it is the only
 *       way a trace-mg pool can gate anything a player can observe. The alternative — a
 *       threshold below which the calcium rate falls off — is the honest one and is the
 *       obvious next refinement.</li>
 *   <li><b>Calcium and vitamin D are charged flat per unit of union, not per bone.</b> A hand
 *       and a femur cost the same here. The honest model prices by bone size; this takes one
 *       turn of that and is recorded as balance, not physiology.</li>
 *   <li><b>An unsplinted fracture loses nothing.</b> Taking a splint off stops progress and
 *       keeps it, rather than resetting to zero or causing a malunion. Real re-injury is
 *       both harsher and more model than that.</li>
 * </ul>
 */
public final class BoneHealing {

    private BoneHealing() {}

    /**
     * Fraction of the union at which the fast callus phase hands over to the slow
     * consolidation phase. Half is the honest order: real callus bridges the break in days
     * and consolidation then takes weeks, so the early half is a minority of the time.
     */
    public static final float CONSOLIDATION_START = 0.5f;

    /**
     * How much slower the consolidation phase advances than the callus phase. 4 means the
     * second half of a union takes four times as long as the first — the default config is
     * calibrated against this constant.
     */
    public static final double CONSOLIDATION_SLOWDOWN = 4.0;

    /**
     * How fast a vital fracture mends WITHOUT a splint, as a fraction of the splinted rate.
     *
     * <p>Vitals cannot be splinted ({@code WoundCare.applySplint} refuses them), so without
     * this exception a skull fracture would be permanent — one bad fall, unhealable forever.
     * Bone does knit without a brace; it just has nothing holding it in line. A quarter of
     * the rate is the honest shape: four times the calendar for the same union, and the
     * same calcium bill (the charging is shared with the splinted path).
     */
    public static final double VITAL_UNSPLINTED_RATE = 0.25;

    /**
     * Total union work, expressed in callus-rate units.
     *
     * <p>The two phases add up in units of what a <em>callus-rate</em> pass would have done:
     * the first {@link #CONSOLIDATION_START} of progress at one rate, the rest at
     * {@link #CONSOLIDATION_SLOWDOWN} times less. At the shipped constants that is
     * {@code 0.5 + 0.5 x 4 = 2.5}, which is what makes a configured union time convert to a
     * rate in {@link #progressPerPassFor}.
     */
    public static final double TOTAL_WORK =
            CONSOLIDATION_START + (1.0 - CONSOLIDATION_START) * CONSOLIDATION_SLOWDOWN;

    /**
     * The per-pass progress a <em>callus-phase</em> union advances at, given an intended
     * total union time and how often this passes.
     *
     * <p>The curve makes "total time" a nonlinear function of the rate, so the config
     * exposes the thing a player or a pack author actually cares about — how long a splinted,
     * well-nourished bone takes to mend — and this converts it. Derived rather than
     * configured so the number cannot disagree with {@link #CONSOLIDATION_SLOWDOWN}; raise
     * the slowdown here and every total stays where it was set.
     *
     * @param unionHours      game-hours for a splinted, well-nourished fracture to fully unite
     * @param secondsPerPass  how often {@link #healPass} is called (20 ticks = 1.0 second)
     * @return the callus-phase progress per pass
     */
    public static double progressPerPassFor(double unionHours, double secondsPerPass) {
        if (secondsPerPass <= 0.0 || unionHours <= 0.0) return 0.0;
        double passes = (unionHours * 3600.0) / secondsPerPass;
        return TOTAL_WORK / passes;
    }

    /** The per-pass progress at a given union progress: fast while callusing, slow after. */
    public static double rateAt(double progress, double callusPerPass) {
        return progress < CONSOLIDATION_START
                ? callusPerPass
                : callusPerPass / CONSOLIDATION_SLOWDOWN;
    }

    /** How much union progress a store could pay for, in progress units. */
    private static double affordable(Micronutrients micro, Micronutrient n, double perProgress) {
        if (perProgress <= 0.0) return Double.POSITIVE_INFINITY; // this material is not required
        return micro.get(n) / perProgress;
    }

    /**
     * Advance every splinted, still-fractured region one step toward union.
     *
     * <p>Each pass charges the stores for the progress the region actually <em>retained</em>,
     * the same discipline {@link TissueRepair#healPass} uses for protein — the step is clamped
     * at 1.0 on the union pass, and charging the aimed amount would tax a bone for union it
     * never stored.
     *
     * <p>Running short of either material mid-pass buys a <em>partial</em> step rather than
     * nothing: a body with a quarter of the calcium it needs still mends, at a quarter of the
     * rate. That keeps D-008's no-dead-end rule true for bone too — there is always some way
     * forward, even nearly empty.
     *
     * <p>Regions are visited in {@link BodyRegion} order, so a body too short to mend
     * everything mends the earlier bones first. Arbitrary but deterministic, and recorded
     * rather than left to look accidental.
     *
     * @param injury            regions to mend; mutated in place
     * @param micro             calcium and vitamin D source; mutated in place
     * @param callusPerPass     callus-phase progress per pass, from {@link #progressPerPassFor}
     * @param calciumPerProgress   milligrams of calcium charged per unit of union (0 disables)
     * @param vitaminDPerProgress  milligrams of vitamin D charged per unit of union (0 disables)
     * @return HP restored this pass — <b>non-zero means a fracture just united and the
     *         caller must sync the vanilla mirror</b>. Progress that has not yet reached
     *         union changes no health, and therefore owes no sync.
     */
    public static float healPass(Injury injury, Micronutrients micro,
                                 double callusPerPass,
                                 double calciumPerProgress, double vitaminDPerProgress) {
        if (callusPerPass <= 0.0) return 0f;

        float restored = 0f;
        for (BodyRegion region : BodyRegion.values()) {
            Injury.RegionState state = injury.get(region);
            if (!state.isFractured()) continue;

            // Immobilization is the first gate and the one that makes the splint a tool
            // rather than a formality. An unheld limb fracture simply does not mend.
            //
            // Vital regions are the exception (D-081): a skull or rib fracture cannot take
            // a splint — applySplint refuses vitals — so gating them on one would make a
            // single bad fall a permanent, unhealable skull fracture. The body mends those
            // on its own, slowly: bone still knits without a brace, it just has nothing
            // holding it in line.
            double rateMultiplier = 1.0;
            if (!state.isSplinted()) {
                if (!region.isVital()) continue;
                rateMultiplier = VITAL_UNSPLINTED_RATE;
            }

            double progress = state.getFractureHealing();
            if (progress >= 1.0) {
                // Should be unreachable — union clears the flag — but a save hand-edited to
                // full progress would otherwise sit fractured forever.
                restored += unite(state);
                continue;
            }

            // Both materials are required, and the one in shorter supply is what limits the
            // step. min() rather than "stop if either is short" keeps the partial-step
            // no-dead-end path alive. Vital fractures pay the same materials for the same
            // progress — slow does not mean free.
            double step = rateAt(progress, callusPerPass) * rateMultiplier;
            step = Math.min(step, 1.0 - progress);
            step = Math.min(step, affordable(micro, Micronutrient.CALCIUM, calciumPerProgress));
            step = Math.min(step, affordable(micro, Micronutrient.VITAMIN_D, vitaminDPerProgress));
            if (step <= 0.0) break;

            // Charge for the progress the region actually RETAINED, not the progress this pass
            // aimed at — the same discipline TissueRepair uses for HP, and it matters more here
            // because the accumulator is a float: the step is clamped at 1.0 on the union pass,
            // and charging the aimed amount would tax a bone for union it never stored.
            float before = state.getFractureHealing();
            state.addFractureHealing((float) step);
            float awarded = state.getFractureHealing() - before;

            micro.spend(Micronutrient.CALCIUM, awarded * calciumPerProgress);
            micro.spend(Micronutrient.VITAMIN_D, awarded * vitaminDPerProgress);

            if (state.getFractureHealing() >= 1.0f) {
                restored += unite(state);
            }
        }
        return restored;
    }

    /**
     * Completes a union: the fracture clears, the bone is whole, and the fracture's progress
     * resets for the next one.
     *
     * <p><b>Union restores the BONE, not the flesh (D-081).</b> The old premise — "the
     * fracture is what took the region to zero, so mending the bone and restoring the limb
     * are one event" — died with the single-pool model: a fracture no longer empties flesh,
     * and a broken arm can have most of its flesh intact over the dead bone. Setting flesh
     * to full here would make a splint a free full-heal for whatever soft-tissue damage
     * came with the break. Flesh recovers through {@code TissueRepair}, at tissue speed,
     * the way every other wound does.
     *
     * <p>Wounds and bleeding ARE closed with the union: a closed, knit bone means the
     * injury event is over, and intact tissue cannot bleed.
     *
     * @return the aggregate contribution this region brings back by uniting — its flesh
     *         health, which a fractured region was contributing as zero. Zero does NOT mean
     *         "nothing happened": a limb whose flesh is also gone (maimed and fractured)
     *         unites with no bar change, because there was no contribution to restore. The
     *         fracture flag clearing is the event; this figure is only whether the MIRROR
     *         owes a sync.
     */
    private static float unite(Injury.RegionState state) {
        state.setFractureHealing(0f);
        state.setFractured(false);
        state.setSplinted(false);
        state.setBoneHealth(state.getBoneMaxHealth());
        state.getWounds().clear();
        state.setBleeding(0f);
        return state.getHealth();
    }
}
