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
 * <p><b>No natural clotting — yet.</b> Bleeding stops when the region heals to full (it has
 * no open tissue left) or when a medical item stops it; it does not time out on its own,
 * because the whole point of the bandage/clotting-agent/tourniquet feature is that a bleeding
 * wound is something you have to deal with.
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
     */
    public static double occultSeverity(Injury injury) {
        double total = 0.0;
        for (BodyRegion region : BodyRegion.values()) {
            total += WoundCare.occultBleed(injury.get(region));
        }
        return Math.min(1.0, total);
    }

    /** Total litres this body loses to bleeding this tick, 0 when nothing is bleeding. */
    public static double lossPerTick(Injury injury, double litresPerTickPerUnit) {
        double rate = Math.max(0.0, litresPerTickPerUnit);
        if (rate <= 0.0) return 0.0;
        double severity = 0.0;
        for (BodyRegion region : BodyRegion.values()) {
            severity += WoundCare.effectiveBleed(injury.get(region));
        }
        // Thinned blood leaves faster: the anticoagulant raises the drain itself, so it hits
        // every region — external and occult alike — including wounds opened after the dose.
        double factor = injury.isAnticoagulated() ? WoundCare.ANTICOAGULANT_BLEED_FACTOR : 1.0;
        return severity * rate * factor;
    }

    /**
     * Removes this tick's blood loss from the body as isotonic volume.
     *
     * <p>The drain clamps to what the body actually holds, so a fatal bleed empties it and
     * stops rather than driving the compartments negative. Returns the litres actually
     * removed, so a caller can tell a real bleed from a body that has already emptied.
     */
    public static double tick(Injury injury, Thirst thirst, double litresPerTickPerUnit) {
        double loss = lossPerTick(injury, litresPerTickPerUnit);
        if (loss <= 0.0) return 0.0;
        BodyVolumes.State before = thirst.state();
        BodyVolumes.State after = BodyVolumes.removeIsotonic(before, loss);
        thirst.setState(after);
        return before.total() - after.total();
    }
}
