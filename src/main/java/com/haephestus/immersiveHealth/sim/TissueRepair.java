package com.haephestus.immersiveHealth.sim;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.Nutrition;

/**
 * One pass of protein-gated tissue repair. Pure logic: no events, no entities, no config.
 * Everything it needs arrives as arguments.
 *
 * <p>This is the entire replacement for every instant-heal item in the game. There is no
 * queue, no banked heal-points and no call into {@code LivingEntity.heal} — protein is
 * spent here, slowly, and it is <em>spent</em>: the pool goes down. See D-007.
 *
 * <p><b>Why this is its own class rather than a private method in an event handler.</b>
 * It existed there, and it had a bug that only a live client could reproduce: when protein
 * ran out part-way through the region loop, the loop <em>returned</em> rather than
 * breaking, so the "did anything change" flag was set but the caller — which synced the
 * vanilla mirror only after the loop — never saw it. Region health and the health bar
 * drifted apart and never re-converged, because the guard at the top of the next pass
 * blocked every future attempt. That is the same bug class as D-013, where the aggregate
 * silently disagreed with the regions, and it survived review because the code that
 * decides whether to sync lived on the far side of an early return from a method that
 * needed a {@code Player}.
 *
 * <p>Making the repair return what it did turns the mirror into a one-line obligation the
 * caller cannot get wrong by accident, and puts the arithmetic under JUnit. The
 * {@code TissueRepairTest} in {@code src/test} pins the exact starvation case.
 *
 * <p><b>Fractures are deliberately not repaired.</b> A fractured region needs real
 * fracture healing with its own curve; a flat protein-gated tick would heal a compound
 * fracture as fast as a paper cut. That is {@code BoneHealing}, which runs as a separate
 * pass over the same protein pool and is the only path that clears a fracture.
 *
 * <p><b>Repair does NOT require a wound, and that is a decision, not an omission.</b>
 * Taken literally, "only a wounded region may be repaired" strands five categories of
 * damage that route as {@code DamageProfile.NONE} and leave no wound to repair against:
 * <ul>
 *   <li><b>Drowning</b> — classified as NONE explicitly.</li>
 *   <li><b>Starvation</b> — falls through the whole cascade to NONE.</li>
 *   <li><b>Poison, wither, magic, the void</b> — also unclassified.</li>
 *   <li><b>Freezing below the frostbite threshold</b> — {@code DamageProfile.cold} banks
 *       exposure and wounds nothing until the threshold is crossed, so the HP it costs
 *       has no wound to hang off.</li>
 *   <li><b>Any config override set to {@code NONE}</b>, which is the documented escape
 *       hatch for "this hurts but does not maim".</li>
 * </ul>
 * Under a wound gate each of those becomes a <em>permanent</em> HP deficit — a player who
 * takes four cold damage and never gets cold enough for frostbite reads 16/20 forever,
 * with no counterplay. That is a worse failure mode than the gap it closes, and getting
 * more hurt would be what makes you healable, which is perverse.
 *
 * <p>The repairable relationship that is coherent instead: <b>an open wound means tissue
 * that is not whole, so a region that reaches full health has nothing left open.</b>
 * {@link #healPass} therefore clears a region's wounds when it fills, which keeps the two
 * states mutually consistent. Wounds stay the input to <em>bleeding</em>
 * (injury-types-and-bleeding) and to the medical items, which is where they should carry
 * weight; they are not a gate on repair.
 *
 * <p>The way to make wounds gate repair, if that is wanted, is to first give every
 * damaging source a wound — reclassify starvation and drowning to {@code INTERNAL}, which
 * is physiologically honest (catabolism and aspiration both destroy tissue) — and to let
 * cold exposure count as a wound. That is a classifier change with its own balance
 * surface, not something to bolt on as a condition.
 *
 * <p><b>The number the balance pass reasons about is the product, not either rate.</b> At
 * the shipped defaults a full 20 HP body costs 20 x 0.8 = 16 g against a 120 g pool, so
 * 7.5 full repairs per pool; and repairing costs 0.004 g/pass = 0.24 g/min, which is
 * comfortably inside the 0.18 g/min idle drain — the DAYS-pacing heal rate (see
 * healHpPerPass in IHConfig) slowed the clock without pricing anyone out of it, but
 * a wound now spends a real stretch of game time soft. Both rates stay config, and the
 * sleep-once-per-night lump (sleepHealHpPerRegion) is the pass that stands in for the
 * ticks a skipped night never ran.
 */
public final class TissueRepair {

    private TissueRepair() {}

    /**
     * Spend protein to repair every damaged, unfractured region, once, and close the
     * wounds on any region that fills.
     *
     * <p>Each region is charged for the HP it <em>actually</em> received, not the HP the
     * pass aimed at. The two differ whenever {@code setHealth} clamps at the region
     * maximum, which is the last pass onto every region that ever fills — charging the
     * aim instead taxed each repair ~1.25% for work it did not do, and made
     * {@code proteinPerHp} a knob for "protein per HP attempted" rather than per HP.
     *
     * <p>Protein that runs out part-way buys a <em>partial</em> repair of whatever is left
     * rather than nothing: a slow trickle is kinder than a hard wall at zero and is what
     * keeps D-008's no-dead-end rule true — there is always some way back, even at 1%
     * protein.
     *
     * <p>Regions are visited in {@link BodyRegion} order, so a pool too small to repair
     * everything repairs the earlier regions first. That is arbitrary but deterministic,
     * and it is recorded here rather than left to look like an accident.
     *
     * <p>A region that reaches full health has its wounds cleared. See the class comment
     * for why repair does not run the other way round.
     *
     * <p><b>Nutrition cannot repair radiation damage.</b> Each region is bounded by
     * {@link Injury.RegionState#getRecoverableDeficit()}, so a body whose deficit is entirely
     * irradiation will not heal at all however much protein it eats. The Fester Blocker is the
     * only route back, which is a second repair path and therefore amends D-008's "the only
     * repair route is nutrition" — see D-027.
     *
     * @param injury       regions to repair; mutated in place
     * @param nutrition    protein source; mutated in place
     * @param hpPerPass    HP restored per repaired region
     * @param proteinPerHp grams of protein charged per HP restored
     * @return total HP actually restored across all regions this pass. <b>Non-zero means
     *         the regions were mutated and the caller must sync the vanilla mirror.</b>
     *         This is returned rather than signalled by a field precisely so that running
     *         out of protein cannot suppress it.
     */
    public static float healPass(Injury injury, Nutrition nutrition,
                                 double hpPerPass, double proteinPerHp) {
        if (proteinPerHp <= 0) return 0f;

        float healed = 0f;
        for (BodyRegion region : BodyRegion.values()) {
            Injury.RegionState state = injury.get(region);
            if (state.isFractured()) continue;

            // NOT the whole deficit. Radiation damage sits inside the deficit and is
            // irrecoverable, so repair is bounded by what nutrition can actually put back. Using
            // the raw deficit here would let protein heal irradiation, which makes accumulated
            // dose redundant with starvation — the body would be no worse off than any other
            // hungry player, and the gauge would measure nothing.
            float deficit = state.getRecoverableDeficit();
            if (deficit <= 0f) continue;

            // What the pool on hand can pay for, bounded by this pass's rate and by what
            // the region actually has left to fill. Deriving the repair from the pool
            // (rather than charging the pool for a repair we already assumed) is what
            // keeps the two consistent.
            double available = nutrition.getProtein();
            // break, not continue: the pool is empty, so no later region can be charged
            // either, and returning here is what stranded the mirror signal before.
            if (available <= 0) break;

            float affordableHp = (float) (available / proteinPerHp);
            float restore = Math.min(Math.min((float) hpPerPass, deficit), affordableHp);
            if (restore <= 0f) break;

            nutrition.spendProteinForHealing(restore * proteinPerHp);

            float before = state.getHealth();
            state.setHealth(before + restore);
            healed += state.getHealth() - before;

            // Full health means intact tissue, which means nothing is open any more.
            // A region held below full by radiation damage keeps its wounds, because it is
            // not full — that is the whole point of the recoverable-deficit bound above.
            if (state.getHealth() >= state.getMaxHealth()) {
                state.getWounds().clear();
                // Closed tissue cannot bleed. If this is left set, the region would keep
                // draining the body through a wound that no longer exists.
                state.setBleeding(0f);
            }
        }
        return healed;
    }
}