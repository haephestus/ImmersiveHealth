package com.haephestus.immersiveHealth.sim;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Dressing;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.WoundType;

/**
 * Wound care: what the four medical items actually do to a region. Pure logic: no events,
 * no entities, no config reads — every rate arrives as an argument.
 *
 * <p><b>The wound and the dressing are kept apart, and that is the whole design.</b>
 * {@link Injury.RegionState#getBleeding()} is how hard the wound <em>would</em> bleed;
 * {@link #effectiveBleed} is how much of that reaches the body once a dressing is on. A
 * bandage does not write the bleeding down — it covers it. So taking the bandage off (or
 * sweating it off) restores the full bleed with no information lost, which is exactly what
 * makes bandaging a thing you have to keep doing rather than a one-time heal.
 *
 * <p><b>Why the four items are operations here and not item classes.</b> Same reason
 * {@link Bleeding} and {@link BodyDamage} are classes: the rules are the hard part and they
 * have to be testable without a Minecraft runtime. An item's {@code use} method is the
 * adapter; this is the model.
 *
 * <p><b>The specification is the item table in
 * {@code .steward/features/injury-types-and-bleeding.md}.</b> Bandage handles light
 * external bleed and comes off under exertion; clotting agent stops external bleeding and
 * only slows internal; the tourniquet stops everything and kills the limb; the splint only
 * fits a fracture, and only after the bleeding has stopped.
 *
 * <h2>Deliberate approximations</h2>
 * A region carries one {@code bleed} number, not separate external and internal ones. That
 * is enough for every item here except one corner: a region with <em>both</em> an external
 * wound and occult internal bleeding. The code approximates rather than pretending to a
 * precision it does not have:
 * <ul>
 *   <li><b>Bandage</b> reduces the whole figure, but only when an external wound is
 *       present at all; on a region bleeding purely internally it does nothing, which is
 *       the medically honest answer (a dressing on the skin cannot touch it).</li>
 *   <li><b>Tourniquet</b> zeroes the whole figure. It is the emergency stop, and the model
 *       does not try to leave an internal remainder it cannot size.</li>
 *   <li><b>Clotting</b> reduces the figure and, when an internal wound is present, floors
 *       it above zero — "slows, does not stop" the occult bleed. With the
 *       {@code enableInternalBleeding} switch off the floor is inert and clotting stops the
 *       bleed outright, exactly like an external one; see {@link #applyClotting(Injury, BodyRegion, boolean)}.</li>
 * </ul>
 * <p><b>The occult split is inferred, not stored.</b> The internal-bleeding presentation
 * ({@link #occultBleed}) reads internal-ness off the region's <em>wound set</em> — a region
 * that carries an inward-bleeding wound and no opening is bleeding where you cannot see — so
 * the field stays one number. Storing a second figure would remove the both-wounds corner
 * above, but the presentation is the only consumer of the distinction today and the wound set
 * already carries it for every region except the both-wounds one, where "the visible wound is
 * what shows" is a defensible answer rather than a gap. Split the field the day something
 * needs the two numbers to differ independently of which wounds are present.
 */
public final class WoundCare {

    /**
     * How much bleeding, 0..1, one bandage takes off a region. A light cut — the kind a
     * sword leaves on a full-health limb — reads around 0.3-0.4 and the bandage covers it;
     * a deep one bleeds through. First-pass balance, not a measured value.
     */
    public static final float BANDAGE_CAPACITY = 0.5f;

    /**
     * How much bleeding, 0..1, one plaster takes off a region. A plaster is thinner than a
     * bandage: it holds a scrape, but nothing a tourniquet or bandage would be needed for.
     */
    public static final float PLASTER_CAPACITY = 0.3f;

    /**
     * How much bleeding a clotting agent removes. At or above the 1.0 ceiling a region can
     * reach, so a blot clot stops any purely external bleed outright. Balance, first pass.
     */
    public static final float CLOTTING_STRENGTH = 1.0f;

    /**
     * The lowest a clotting agent can drive a region that is bleeding <em>internally</em>.
     * A chemical on the surface does not reach a bleed under it, so internal bleeding is
     * slowed to this floor and no further — the reason internal bleeding stays dangerous.
     */
    public static final float CLOTTING_INTERNAL_FLOOR = 0.25f;

    /**
     * How long one anticoagulant dose keeps the blood thinned, in ticks (10 minutes). The
     * window is refreshed, not stacked: a second dose inside the window moves the expiry,
     * it does not add another multiplier.
     */
    public static final int ANTICOAGULANT_WINDOW_TICKS = 12_000;

    /**
     * How much harder a body loses blood while its blood is thinned. The thinner is exactly
     * what makes a wound dangerous, so it raises the drain, applied at the single point all
     * effective bleeds sum through ({@link Bleeding#lossPerTick}).
     */
    public static final float ANTICOAGULANT_BLEED_FACTOR = 1.5f;

    /**
     * The clotting-agent internal floor while the blood is thinned. A clotting chemical must
     * fight the thinner for platelets, so the floor it can drive an internal bleed to rises
     * halfway from the sober figure toward "barely slowed".
     */
    public static final float CLOTTING_INTERNAL_FLOOR_ANTICOAGULATED = 0.5f;

    private WoundCare() {}

    /** What happened when an item was applied, for the caller to report and consume from. */
    public enum Outcome {
        /** The treatment did its job; the region changed. */
        APPLIED,
        /** Nothing here matches the item — no bleeding, or no fracture. */
        NOTHING_TO_TREAT,
        /** The item only treats a different kind of injury than what this region has. */
        WRONG_WOUND,
        /** Tourniquets and splints only fit limbs, not vital regions. */
        NOT_A_LIMB,
        /** There is already a dressing on this region; take it off first. */
        ALREADY_DRESSED,
        /** There is already a splint on this region. */
        ALREADY_SPLINTED,
        /** A splint will not go on while the limb is still bleeding. */
        BLEEDING_NOT_STOPPED,
        /** The dressing or splint came off (the {@code REMOVE} operation, which spends no item). */
        REMOVED
    }

    // ---- the reading the drain uses ----

    /**
     * How hard this region is bleeding <em>after</em> its dressing, 0..1.
     *
     * <p>This — not {@link Injury.RegionState#getBleeding()} — is what
     * {@link Bleeding#lossPerTick} sums. The stored figure stays the wound's severity so the
     * dressing is removable without losing it.
     */
    /**
     * As {@link #effectiveBleed(Injury.RegionState)} with the internal-bleeding master switch
     * passed explicitly. With {@code internalBleeding} false a region bleeding purely inward
     * reads as not bleeding at all: it contributes nothing to the drain. A region with an open
     * wound keeps its effective figure, the same approximation the dressing paths already make.
     */
    public static float effectiveBleed(Injury.RegionState region, boolean internalBleeding) {
        float effective = switch (region.getDressing()) {
            case TOURNIQUET -> 0f;
            case BANDAGE -> bandaged(region);
            case PLASTER -> bandagedPlaster(region);
            case NONE -> region.getBleeding();
        };
        if (!internalBleeding && hasOccultWounds(region) && !hasExternalBleed(region)) {
            return 0f;
        }
        return effective;
    }

    /**
     * How hard this region is bleeding <em>after</em> its dressing, 0..1.
     *
     * <p>This — not {@link Injury.RegionState#getBleeding()} — is what
     * {@link Bleeding#lossPerTick} sums. The stored figure stays the wound's severity so the
     * dressing is removable without losing it.
     */
    public static float effectiveBleed(Injury.RegionState region) {
        return effectiveBleed(region, true);
    }

    // ---- the systemic drug window ----

    /**
     * True while the body is under an anticoagulant's window. A systemic state on the root
     * {@link Injury}, not a per-region one: the drug thins the blood taken to the wound, not
     * the wound itself, so a fresh bleed on any region reads it.
     *
     * <p>Counted down by {@link #tickAnticoagulation}, so nothing here needs a clock.
     */
    public static boolean isAnticoagulated(Injury injury) {
        return injury.isAnticoagulated();
    }

    /**
     * Sets or refreshes the anticoagulant window. Refresh, not stack: the second dose moves
     * the expiry rather than adding to the depth of the effect, so N doses on one evening are
     * slow bleeding for N windows, not 1.5^N bleeding.
     */
    public static void applyAnticoagulant(Injury injury) {
        injury.setAnticoagulatedTicks(ANTICOAGULANT_WINDOW_TICKS);
    }

    /** Runs one tick of the anticoagulant window's countdown. Cheap and repeated every tick. */
    public static void tickAnticoagulation(Injury injury) {
        injury.tickAnticoagulation();
    }

    private static float bandaged(Injury.RegionState region) {
        // A bandage is cover on the skin. It cannot reach bleeding that has no opening to
        // reach through, so a purely internal bleed is unchanged by it.
        if (!hasExternalBleed(region)) return region.getBleeding();
        return Math.max(0f, region.getBleeding() - BANDAGE_CAPACITY);
    }

    private static float bandagedPlaster(Injury.RegionState region) {
        // A plaster is thinner than a bandage: it covers a graze, not a serious bleed.
        if (!hasExternalBleed(region)) return region.getBleeding();
        return Math.max(0f, region.getBleeding() - PLASTER_CAPACITY);
    }

    /** True if any wound on the region is the kind that opens the skin. */
    public static boolean hasExternalBleed(Injury.RegionState region) {
        for (WoundType wound : region.getWounds()) {
            if (wound.isExternalBleeder()) return true;
        }
        return false;
    }

    /** True if any wound on the region bleeds inward rather than out of an opening. */
    public static boolean hasInternalBleed(Injury.RegionState region) {
        return hasInternalBleed(region, true);
    }

    /**
     * As {@link #hasInternalBleed(Injury.RegionState)}, with the internal-bleeding master switch
     * passed explicitly. With {@code internalBleeding} false an internal-type wound is not
     * treated as an inward bleed anywhere — no drain, no presentation, no clotting floor.
     */
    public static boolean hasInternalBleed(Injury.RegionState region, boolean internalBleeding) {
        return internalBleeding && hasOccultWounds(region);
    }

    /** True if the region carries a wound kind that bleeds inward. The master switch is not consulted. */
    private static boolean hasOccultWounds(Injury.RegionState region) {
        return region.hasWound(WoundType.INTERNAL) || region.hasWound(WoundType.BLUNT);
    }

    /**
     * How hard the region is bleeding <em>inward</em>, 0..1 — the occult part of its bleed,
     * the part with no opening to see and no dressing that can reach it.
     *
     * <p>This is the figure the haemorrhagic presentation reads ({@link Bleeding#occultSeverity}):
     * a region bleeding purely inward shows no wound, refuses a bandage, and is discovered
     * only by the symptoms it causes. A region with an opening returns 0 here — the visible
     * wound is what presents, and the internal component underneath it is the approximation
     * the class comment records.
     *
     * <p>Reads through {@link #effectiveBleed}, so a tourniquet silences it (the limb is cut
     * off, so nothing reaches the body) and a clotting agent can only slow it — the same
     * treatment answers an occult bleed gets everywhere else.
     */
    public static float occultBleed(Injury.RegionState region) {
        return occultBleed(region, true);
    }

    /** As {@link #occultBleed(Injury.RegionState)}, with the internal-bleeding master switch passed explicitly. */
    public static float occultBleed(Injury.RegionState region, boolean internalBleeding) {
        if (!hasInternalBleed(region, internalBleeding)) return 0f;
        if (hasExternalBleed(region)) return 0f;
        return effectiveBleed(region, internalBleeding);
    }

    // ---- applying treatments ----

    /**
     * Covers a light external bleed. Refused on a region that is bleeding only internally
     * (a bandage cannot help) and on one already dressed.
     */
    public static Outcome applyBandage(Injury injury, BodyRegion region) {
        return applyDressing(injury, region, Dressing.BANDAGE);
    }

    /**
     * Covers a scrape. A plaster holds less than a bandage does — anything it cannot fully
     * absorb keeps bleeding through ({@link #bandagedPlaster}) — and it is consumed outright
     * rather than left in place, so its success is still an APPLIED outcome even though
     * nothing remains of it afterwards.
     */
    public static Outcome applyPlaster(Injury injury, BodyRegion region) {
        return applyDressing(injury, region, Dressing.PLASTER);
    }

    /**
     * Shared rule: put {@code dressing} over {@code region}'s external bleed. The dressing
     * absorbs up to its own capacity — {@code bandaged}/{@code bandagedPlaster} know that —
     * and whatever is left bleeds through: a dressing covers what it can, it does not refuse
     * a wound too deep for it. Refused when the region is already dressed, not bleeding at
     * all, or bleeding only internally.
     */
    private static Outcome applyDressing(Injury injury, BodyRegion region, Dressing dressing) {
        Injury.RegionState state = injury.get(region);
        if (state.isDressed()) return Outcome.ALREADY_DRESSED;
        if (!state.isBleeding()) return Outcome.NOTHING_TO_TREAT;
        if (!hasExternalBleed(state)) return Outcome.WRONG_WOUND;
        state.setDressing(dressing);
        return Outcome.APPLIED;
    }

    /**
     * Consumed chemical: stops external bleeding and only <em>slows</em> internal bleeding.
     *
     * <p>This does not set a dressing. It changes the wound itself, so it needs no persistent
     * state and it cannot be taken off — which is also why it is the one treatment that is
     * wasted when applied to a region that is not bleeding.
     */
    public static Outcome applyClotting(Injury injury, BodyRegion region) {
        return applyClotting(injury, region, true);
    }

    /**
     * As {@link #applyClotting(Injury, BodyRegion)}, with the internal-bleeding master switch
     * passed explicitly. With {@code internalBleeding} false the internal floor does not apply —
     * the chemical closes the bleed like any external one.
     */
    public static Outcome applyClotting(Injury injury, BodyRegion region, boolean internalBleeding) {
        Injury.RegionState state = injury.get(region);
        if (!state.isBleeding()) return Outcome.NOTHING_TO_TREAT;

        float reduced = Math.max(0f, state.getBleeding() - CLOTTING_STRENGTH);
        if (internalBleeding && state.hasWound(WoundType.INTERNAL)) {
            // The floor: sober blood clots down to the sober figure, thinned blood only as far
            // as the thinned figure — the chemical has to fight the anticoagulant. min() against
            // the current value first, so a region already below the floor is not pushed UP to
            // it — the floor is a ceiling on how far clotting can help, not a minimum the region
            // is inflated to.
            float floor = injury.isAnticoagulated()
                    ? CLOTTING_INTERNAL_FLOOR_ANTICOAGULATED
                    : CLOTTING_INTERNAL_FLOOR;
            reduced = Math.max(reduced, Math.min(floor, state.getBleeding()));
        }
        state.setBleeding(reduced);
        return Outcome.APPLIED;
    }

    /**
     * The emergency stop: cuts the flow entirely, at the cost of the limb. Only fits a limb.
     * The ongoing cost is charged by {@link #tickTourniquets}.
     */
    public static Outcome applyTourniquet(Injury injury, BodyRegion region) {
        if (region.isVital()) return Outcome.NOT_A_LIMB;
        Injury.RegionState state = injury.get(region);
        if (state.getDressing() == Dressing.TOURNIQUET) return Outcome.ALREADY_DRESSED;
        if (!state.isBleeding()) return Outcome.NOTHING_TO_TREAT;
        state.setDressing(Dressing.TOURNIQUET);
        return Outcome.APPLIED;
    }

    /**
     * Holds a fracture. Fits only a limb, only once it is actually broken, and only once the
     * bleeding has stopped — the ordering the spec calls the feature, not friction.
     *
     * <p>"Stopped" is read as {@link #effectiveBleed} zero, so a tourniquet counts: it is how
     * a player stops the bleeding on a shattered limb that cannot be bandaged.
     */
    public static Outcome applySplint(Injury injury, BodyRegion region) {
        return applySplint(injury, region, false, true);
    }

    /**
     * As {@link #applySplint(Injury, BodyRegion, boolean, boolean)} with internal bleeding
     * enabled — the behaviour the shipped config defaults to.
     */
    public static Outcome applySplint(Injury injury, BodyRegion region, boolean dislocated) {
        return applySplint(injury, region, dislocated, true);
    }

    /**
     * Holds a bone injury — a fracture, or a dislocation ({@code dislocated} true).
     *
     * <p>The rules are the same for both: limb only, not already held, not still bleeding. A
     * dislocation arrives as a flag rather than being read here because the disease layer owns it
     * ({@code sim.disease.conditions.BoneDislocation}); this method stays pure and free of any
     * disease dependency. The caller that knows about the dislocation ({@code content.instinct
     * .Treatment}) raises the flag and, on {@code APPLIED}, resolves the condition through the
     * disease model.
     *
     * <p>{@code internalBleeding} feeds the still-bleeding gate: with internal bleeding disabled
     * an inward bleed is not bleeding at all, so a limb haemorrhaging only inward does not hold
     * the splint back.
     */
    public static Outcome applySplint(Injury injury, BodyRegion region, boolean dislocated, boolean internalBleeding) {
        if (region.isVital()) return Outcome.NOT_A_LIMB;
        Injury.RegionState state = injury.get(region);
        if (!state.isFractured() && !dislocated) return Outcome.WRONG_WOUND;
        if (state.isSplinted()) return Outcome.ALREADY_SPLINTED;
        if (effectiveBleed(state, internalBleeding) > 0f) return Outcome.BLEEDING_NOT_STOPPED;
        state.setSplinted(true);
        return Outcome.APPLIED;
    }

    /** Takes a dressing off. Returns true if there was one. Splints are not dressings. */
    public static boolean removeDressing(Injury injury, BodyRegion region) {
        Injury.RegionState state = injury.get(region);
        if (!state.isDressed()) return false;
        state.setDressing(Dressing.NONE);
        return true;
    }

    /**
     * Takes a splint off. Returns true if there was one. Dressings are not splints.
     *
     * <p>No ordering rule: a splint can come off while the dressing stays on, and vice versa —
     * removing one does not secretly remove the other, so the caller decides whether to strip
     * both (panel "Remove" strips what is present) or just one.
     */
    public static boolean removeSplint(Injury injury, BodyRegion region) {
        Injury.RegionState state = injury.get(region);
        if (!state.isSplinted()) return false;
        state.setSplinted(false);
        return true;
    }

    /**
     * Knocks every bandage off the body. Called when the player exerts themselves — the spec's
     * "the wound re-bleeds if you resume activity". Tourniquets do not come off this way.
     *
     * @return true if any bandage was lost
     */
    public static boolean disruptBandages(Injury injury) {
        boolean any = false;
        for (BodyRegion region : BodyRegion.values()) {
            if (injury.get(region).getDressing() == Dressing.BANDAGE
                    || injury.get(region).getDressing() == Dressing.PLASTER) {
                injury.get(region).setDressing(Dressing.NONE);
                any = true;
            }
        }
        return any;
    }

    /**
     * Charges one interval of ischemia to every tourniqueted region: the limb dies for as
     * long as the tourniquet is on.
     *
     * <p>Damage is applied through {@link BodyDamage#apply} with {@link DamageProfile#NONE},
     * so a limb that reaches zero fractures by the same rule as any other limb damage and
     * nothing here duplicates the fracture logic.
     *
     * @return total HP lost across all tourniqueted regions; non-zero means the caller must
     *         re-sync the vanilla mirror
     */
    public static float tickTourniquets(Injury injury, float damagePerRegion) {
        if (damagePerRegion <= 0f) return 0f;
        float lost = 0f;
        for (BodyRegion region : BodyRegion.values()) {
            Injury.RegionState state = injury.get(region);
            if (state.getDressing() != Dressing.TOURNIQUET) continue;
            if (state.getHealth() <= 0f) continue;
            float before = state.getHealth();
            BodyDamage.apply(injury, region, damagePerRegion, DamageProfile.NONE);
            lost += before - state.getHealth();
        }
        return lost;
    }

    // ---- picking a region, for the interim (pre-menu) item use ----

    /** The region bleeding hardest, or null if none is. Ties resolve to the earlier region. */
    public static BodyRegion worstBleedingRegion(Injury injury) {
        BodyRegion best = null;
        float bestValue = 0f;
        for (BodyRegion region : BodyRegion.values()) {
            float bleed = injury.get(region).getBleeding();
            if (bleed > bestValue) {
                bestValue = bleed;
                best = region;
            }
        }
        return best;
    }

    /** The hardest-bleeding region a fresh bandage would actually cover, or null. */
    public static BodyRegion worstBandageableRegion(Injury injury) {
        BodyRegion best = null;
        float bestValue = 0f;
        for (BodyRegion region : BodyRegion.values()) {
            Injury.RegionState state = injury.get(region);
            if (state.isDressed() || !hasExternalBleed(state)) continue;
            float bleed = state.getBleeding();
            if (bleed > bestValue) {
                bestValue = bleed;
                best = region;
            }
        }
        return best;
    }

    /** The hardest-bleeding region whose external bleed a plaster is worth spending on. */
    public static BodyRegion worstPlasterRegion(Injury injury) {
        BodyRegion best = null;
        float bestValue = 0f;
        for (BodyRegion region : BodyRegion.values()) {
            Injury.RegionState state = injury.get(region);
            if (state.isDressed() || !hasExternalBleed(state)) continue;
            float bleed = state.getBleeding();
            if (bleed > bestValue) {
                bestValue = bleed;
                best = region;
            }
        }
        return best;
    }

    /** The hardest-bleeding limb a fresh tourniquet would go on, or null. */
    public static BodyRegion worstTourniquetableRegion(Injury injury) {
        BodyRegion best = null;
        float bestValue = 0f;
        for (BodyRegion region : BodyRegion.values()) {
            if (region.isVital()) continue;
            Injury.RegionState state = injury.get(region);
            if (state.getDressing() == Dressing.TOURNIQUET) continue;
            float bleed = state.getBleeding();
            if (bleed > bestValue) {
                bestValue = bleed;
                best = region;
            }
        }
        return best;
    }

    /** The first fractured, unsplinted limb, or null if every fracture is already held. */
    public static BodyRegion firstFracturedRegion(Injury injury) {
        for (BodyRegion region : BodyRegion.values()) {
            // Vital regions never take a splint (see applySplint); skipping them here keeps
            // targeting from stalling on one if it were ever fractured.
            if (region.isVital()) continue;
            Injury.RegionState state = injury.get(region);
            if (state.isFractured() && !state.isSplinted()) return region;
        }
        return null;
    }

    /**
     * Disinfect a region. Currently minimal: if the region needs attention (bleeding or
     * fractured/dressed in a way that warrants care) we treat application as successful so the
     * item is consumed; no persistent infection state exists yet.
     */
    public static Outcome applyDisinfect(Injury injury, BodyRegion region) {
        if (injury == null || region == null) return Outcome.NOTHING_TO_TREAT;
        Injury.RegionState state = injury.get(region);
        if (state == null) return Outcome.NOTHING_TO_TREAT;
        if (state.isBleeding()) return Outcome.APPLIED;
        if (state.isFractured()) return Outcome.APPLIED;
        if (state.isDressed()) return Outcome.APPLIED;
        return Outcome.NOTHING_TO_TREAT;
    }

}