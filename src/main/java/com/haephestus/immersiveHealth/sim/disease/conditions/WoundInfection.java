package com.haephestus.immersiveHealth.sim.disease.conditions;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.sim.disease.Cause;
import com.haephestus.immersiveHealth.sim.disease.Exposure;
import com.haephestus.immersiveHealth.sim.disease.Host;
import com.haephestus.immersiveHealth.sim.disease.Marker;
import com.haephestus.immersiveHealth.sim.disease.MarkerSink;
import com.haephestus.immersiveHealth.sim.disease.SeededDisease;
import com.haephestus.immersiveHealth.sim.disease.SyndromeSink;
import com.haephestus.immersiveHealth.sim.disease.Syndromes;
import org.jetbrains.annotations.Nullable;

/**
 * A bacterial infection seeded through a wound — the honest bridge between the trauma model and
 * the disease model.
 *
 * <p>Before this class, a dirty cut was only a {@link com.haephestus.immersiveHealth.capabilities.WoundType}
 * with no consequence beyond bleeding. The existing trauma model already produces exactly the
 * exposure this disease wants: {@code BodyDamage.Result} carries the region, the wound set and a
 * severity, and the game layer wraps it as an {@link Exposure} of kind {@link Exposure.Kind#WOUND}.
 * From there the whole chain is ordinary: the wound seeds, incubates, inflames locally, and can
 * become systemic and then septic as severity climbs.
 *
 * <p>The seed chance is non-zero even with no contamination, because any breach of the skin can
 * infect; contamination raises it. That is a deliberate difference from "clean wounds never
 * infect", which would make the antiseptic treatment class pointless.
 */
public final class WoundInfection extends SeededDisease {

    /**
     * Registry id. Named as a constant because the topical antiseptic targets this exact disease
     * (see {@link com.haephestus.immersiveHealth.sim.disease.DiseaseEngine#prevent}), not its cause.
     */
    public static final String ID = "wound_infection";

    public WoundInfection() {
        super(ID, Cause.BACTERIAL);
    }

    @Override
    public String display() {
        return "Wound infection";
    }

    @Override
    public boolean accepts(Exposure exposure) {
        // A broken skin surface or introduced contamination. A sprain or a clean closed bruise is
        // not a route in, so this disease simply declines it; the engine rolls every disease that
        // accepts, so a sprain seeding the dislocation disease and a clean cut seeding nothing are
        // independent outcomes, not a race this class wins or loses by registry order.
        return exposure.kind() == Exposure.Kind.WOUND
                && (exposure.opensSkin() || exposure.contamination() > 0.0);
    }

    @Override
    public double seedChance(Exposure exposure) {
        double contaminated = 0.15 + 0.85 * exposure.contamination();
        return Math.min(0.9, contaminated * exposure.magnitude());
    }

    @Override
    public int baseIncubationTicks(Exposure exposure) {
        // One in-game minute for an unresisting body. Long enough to notice the wound first,
        // short enough that a play session sees the consequence.
        return 1200;
    }

    @Override
    public double initialSeverity(Exposure exposure) {
        return Math.min(1.0, 0.3 + 0.5 * exposure.magnitude());
    }

    @Override
    public void contribute(double severity, @Nullable BodyRegion region, Host host,
                           SyndromeSink sink) {
        sink.add(Syndromes.LOCAL_INFLAMMATION, severity);
        if (severity >= 0.5) {
            sink.add(Syndromes.SYSTEMIC_INFLAMMATION, severity * 0.8);
        }
        if (severity >= 0.8) {
            // The last stretch before full severity is where a wound infection becomes sepsis.
            sink.add(Syndromes.SEPSIS, (severity - 0.8) / 0.2 * 0.6);
        }
    }

    @Override
    public void markers(double severity, @Nullable BodyRegion region, Host host, MarkerSink sink) {
        sink.add(Marker.NEUTROPHILS, 0.3 + 0.6 * severity);
        sink.add(Marker.COMPLETE_BLOOD_COUNT, 0.2 + 0.5 * severity);
        sink.add(Marker.IMMUNOGLOBULIN_G, 0.2 + 0.4 * severity);
        sink.add(Marker.BASAL_FLOW, 0.2 * severity);
        if (severity >= 0.8) {
            sink.add(Marker.OSMOTIC_PRESSURE, 0.3);
        }
    }

    @Override
    public double oralBlockedSeverity() {
        return 0.8;
    }
}
