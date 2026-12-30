package com.haephestus.immersiveHealth.sim;

import java.util.Set;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.Thirst;
import com.haephestus.immersiveHealth.capabilities.WoundType;

/**
 * Loss of circulating volume through an open wound. Pure logic: no events, no entities,
 * no config reads — every rate arrives as an argument.
 *
 * <p><b>This is the half of bleeding that {@link WoundType} cannot express.</b> A wound is
 * a flag; how fast it bleeds is a magnitude, and the two live apart on purpose. The flag
 * is vocabulary ({@code WoundType}); the rate is here. The per-type constants below are the
 * relative severity of one wound kind against another; the absolute litres-per-tick is the
 * integration layer's config, so balance stays a TOML edit rather than a recompile.
 *
 * <p><b>What it actually does.</b> Every bleeding region contributes its <em>effective</em>
 * severity — the stored figure after its dressing, {@link WoundCare#effectiveBleed} — to a
 * total rate. A bandage hides part of the wound from this sum and a tourniquet all of it, so
 * stopping a bleed is a matter of changing what the drain reads, not of deleting the wound.
 * The drain removes that many litres from the body <em>isotonically</em>
 * ({@link BodyVolumes#removeIsotonic}) — blood carries its own solute, so a haemorrhage is a
 * pure volume problem and osmolality is left untouched. The vascular compartment is drawn
 * first, which is why an acute bleed reads as hypovolemia immediately and the thirst drive
 * (the worse of dehydration and hypovolemia) rises the same tick.
 *
 * <p><b>Why it is not a disease.</b> Bleeding is a property of the injury, not an infection
 * that seeds and incubates; modelling it as a {@code SeededDisease} would put a roll between
 * a stab wound and the blood loss it obviously causes. It is a per-tick drain: the volume
 * that leaves drives the thirst ladder as hypovolemia, and the <em>occult</em> part of it
 * additionally presents as the haemorrhagic syndrome ({@link #occultSeverity}) — a host-driven
 * contribution, not a seeded case, so the drain still runs the same tick the wound lands.
 *
 * <p><b>Natural clotting is partial.</b> External bleeding still needs treatment or a fully
 * healed region to stop. Occult/internal bleeding (no external opening) also resolves slowly
 * on its own over time via {@link #naturalClot}, so an internal bleed is dangerous but not
 * permanently stuck without surgery. Bleeding still does not "time out" in general — an open
 * external wound remains something you have to deal with.
 */
public final class Bleeding {

    private Bleeding() {}

    /**
     * How hard one wound of this kind bleeds, 0..1, relative to the worst there is.
     *
     * <p>These are relative weights, not rates: a CUT and an INTERNAL wound are both a full
     * {@code 1.0}, a PUNCTURE is a little less (the track is narrow), and a BLUNT injury mostly
     * bleeds inward and slowly. Everything else — burns, sprains, frostbite, neurological
     * damage, {@code NONE} — does not bleed at all.
     *
     * <p><b>The invariant this must keep:</b> a non-zero weight here exactly when
     * {@link WoundType#isBleedingType()} is true. {@code BleedingTest} pins it, because the
     * two lists are the same fact written twice and nothing else would tie them together.
     */
    public static float factorFor(WoundType type) {
        return switch (type) {
            case CUT -> 1.0f;
            case PUNCTURE -> 0.8f;
            case INTERNAL -> 1.0f; // no wound to see, and among the fastest to kill
            case BLUNT -> 0.3f;    // mostly internal, and slow
            default -> 0.0f;
        };
    }

    /**
     * The worst bleed among a set of simultaneous wounds — the one that decides how hard the
     * region is bleeding. A hit that opens both a cut and a puncture bleeds like the cut, not
     * like the sum; the region still only has so much blood to lose.
     */
    public static float severityFor(Set<WoundType> wounds) {
        float worst = 0f;
        for (WoundType wound : wounds) {
            worst = Math.max(worst, factorFor(wound));
        }
        return worst;
    }

    /**
     * Total <em>occult</em> bleeding across the body, 0..1 — the internal part of the bleed
     * that has no wound to see and no dressing to hold it.
     *
     * <p>This is the magnitude the haemorrhagic presentation reads (see
     * {@code DiseaseEvents.applyInjurySymptoms}): a body bleeding inward with no opening is
     * discovered by the symptoms it causes, which is the whole point of the injury spec's
     * "no visible wound, presents only as escalating symptoms". It is a presentation figure,
     * not a drain — the actual volume still leaves through {@link #lossPerTick}, which sums
     * the <em>whole</em> effective bleed (external and internal alike), because the body
     * cannot tell where its blood went.
     *
     * <p>Saturating at 1 so the caller can feed it straight to a syndrome severity, which is
     * 0..1 by contract. A body with two regions bleeding inward reads as hard as one, the same
     * way {@link #severityFor} takes the worst wound rather than the sum — the body's
     * presentation is not a count of its injuries.
     *
     * <p>{@code internalBleeding} false (the {@code enableInternalBleeding} config, off) makes
     * the occult component contribute nothing at all — the presentation reads 0 no matter what
     * the body carries. External bleeding does not pass through this method.
     */
    public static double occultSeverity(Injury injury) {
        return occultSeverity(injury, true);
    }

    /** As {@link #occultSeverity(Injury)}, with the internal-bleeding master switch passed explicitly. */
    public static double occultSeverity(Injury injury, boolean internalBleeding) {
        double total = 0.0;
        for (BodyRegion region : BodyRegion.values()) {
            total += WoundCare.occultBleed(injury.get(region), internalBleeding);
        }
        return Math.min(1.0, total);
    }

    /** Total litres this body loses to bleeding this tick, 0 when nothing is bleeding. */
    public static double lossPerTick(Injury injury, double litresPerTickPerUnit) {
        return lossPerTick(injury, litresPerTickPerUnit, true);
    }

    /**
     * As {@link #lossPerTick(Injury, double)}, with the internal-bleeding master switch passed
     * explicitly. With {@code internalBleeding} false a region bleeding purely inward
     * contributes nothing — a region carrying only an internal-type wound is read as not
     * bleeding. A region with an open wound keeps bleeding (through the same effective-bleed
     * figure), the same house approximation the bandage and the clotting floor already make.
     */
    public static double lossPerTick(Injury injury, double litresPerTickPerUnit, boolean internalBleeding) {
        double rate = Math.max(0.0, litresPerTickPerUnit);
        if (rate <= 0.0) return 0.0;
        double severity = 0.0;
        for (BodyRegion region : BodyRegion.values()) {
            severity += WoundCare.effectiveBleed(injury.get(region), internalBleeding);
        }
        // Thinned blood leaves faster: the anticoagulant raises the drain itself, so it hits
        // every region — external and occult alike — including wounds opened after the dose.
        double factor = injury.isAnticoagulated() ? WoundCare.ANTICOAGULANT_BLEED_FACTOR : 1.0;
        return severity * rate * factor;
    }

    /**
     * Default natural clotting per tick, as a fraction of a region's bleed reduced without
     * treatment. Configurable via {@code naturalClotPerTick}.
     *
     * <p>Internal/occult bleeding clots faster than external bleeding. External wounds still clot
     * naturally, but slowly; treatment remains important.
     */
    public static final float DEFAULT_NATURAL_CLOT_PER_TICK = 0.0002f;

    /**
     * Removes this tick's blood loss from the body as isotonic volume.
     *
     * <p>The drain clamps to what the body actually holds, so a fatal bleed empties it and
     * stops rather than driving the compartments negative. Returns the litres actually
     * removed, so a caller can tell a real bleed from a body that has already emptied.
     */
    public static double tick(Injury injury, Thirst thirst, double litresPerTickPerUnit) {
        return tick(injury, thirst, litresPerTickPerUnit, true);
    }

    /** As {@link #tick(Injury, Thirst, double)}, with the internal-bleeding switch passed explicitly. */
    public static double tick(Injury injury, Thirst thirst, double litresPerTickPerUnit,
                             boolean internalBleeding) {
        return tick(injury, thirst, litresPerTickPerUnit, internalBleeding, DEFAULT_NATURAL_CLOT_PER_TICK);
    }

    /** As {@link #tick(Injury, Thirst, double)}, with internal-bleeding and natural-clot rates explicit. */
    public static double tick(Injury injury, Thirst thirst, double litresPerTickPerUnit,
                             boolean internalBleeding, double naturalClotPerTick) {
        double loss = lossPerTick(injury, litresPerTickPerUnit, internalBleeding);
        double removed = 0.0;
        if (loss > 0.0) {
            BodyVolumes.State before = thirst.state();
            BodyVolumes.State after = BodyVolumes.removeIsotonic(before, loss);
            thirst.setState(after);
            removed = before.total() - after.total();
        }
        naturalClot(injury, internalBleeding, naturalClotPerTick);
        return removed;
    }

    /**
     * Slowly reduces bleeding over time.
     *
     * <p>Both internal/occult and external bleeding clot naturally, but external openings clot
     * much more slowly than internal bleeding and still benefit from treatment. This reduces
     * stored bleed severity; it does not remove wounds or heal tissue.
     *
     * <p>Rates are per tick. External wounds are intentionally slow so dressings/coagulants remain
     * the right response for serious bleeding.
     */
    public static void naturalClot(Injury injury, boolean internalBleeding) {
        naturalClot(injury, internalBleeding, DEFAULT_NATURAL_CLOT_PER_TICK);
    }

    /** As {@link #naturalClot(Injury, boolean)} with an explicit per-tick clot rate. */
    public static void naturalClot(Injury injury, boolean internalBleeding, double naturalClotPerTick) {
        if (naturalClotPerTick <= 0.0) return;
        for (BodyRegion region : BodyRegion.values()) {
            Injury.RegionState state = injury.get(region);
            if (!state.isBleeding()) continue;

            float rate = (float) naturalClotPerTick;
            boolean hasExternal = WoundCare.hasExternalBleed(state);
            boolean hasInternal = WoundCare.hasInternalBleed(state, internalBleeding);
            if (!hasExternal && !hasInternal) {
                // Bleeding value with no recognized bleed source; still let it settle.
                rate *= 0.25f;
            } else if (hasExternal) {
                // External wounds clot naturally, but slowly; treatment is still valuable.
                rate *= hasInternal ? 0.35f : 0.25f;
            }
            state.setBleeding(Math.max(0f, state.getBleeding() - rate));
        }
    }
}
