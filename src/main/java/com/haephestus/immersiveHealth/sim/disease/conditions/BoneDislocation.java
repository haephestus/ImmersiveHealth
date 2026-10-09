package com.haephestus.immersiveHealth.sim.disease.conditions;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.WoundType;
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
 * A dislocation or bad sprain — the traumatic exemplar.
 *
 * <p>Traumatic disease is the awkward one for a "disease" model, and that is why it is included
 * first rather than last: it has no incubation, no pathogen and no transmission, yet it must
 * present through the same syndrome machinery and be treated through the same {@code Treatment}
 * path as an infection. A dislocation is seeded by an immediate {@link Exposure} (a fall that
 * produced a {@link WoundType#SPRAIN} or {@link WoundType#BLUNT}), presents as
 * {@link Syndromes#MUSCULOSKELETAL} injury, and is cured by {@code SURGICAL} treatment — which is
 * {@code Cause.TRAUMATIC}'s declared treatment set, with no special-casing in the engine.
 */
public final class BoneDislocation extends SeededDisease {

    public BoneDislocation() {
        super("bone_dislocation", Cause.TRAUMATIC);
    }

    @Override
    public String display() {
        return "Bone dislocation";
    }

    @Override
    public boolean accepts(Exposure exposure) {
        return exposure.kind() == Exposure.Kind.WOUND
                && (exposure.hasWound(WoundType.SPRAIN) || exposure.hasWound(WoundType.BLUNT));
    }

    @Override
    public double seedChance(Exposure exposure) {
        return Math.min(0.9, 0.5 * exposure.magnitude());
    }

    @Override
    public int baseIncubationTicks(Exposure exposure) {
        // Immediate. Mechanical injuries do not incubate.
        return 0;
    }

    @Override
    public double initialSeverity(Exposure exposure) {
        return Math.min(1.0, 0.4 + 0.5 * exposure.magnitude());
    }

    @Override
    public void contribute(double severity, @Nullable BodyRegion region, Host host,
                           SyndromeSink sink) {
        sink.add(Syndromes.MUSCULOSKELETAL, severity);
        sink.add(Syndromes.LOCAL_INFLAMMATION, severity * 0.5);
    }

    @Override
    public void markers(double severity, @Nullable BodyRegion region, Host host, MarkerSink sink) {
        sink.add(Marker.BASAL_FLOW, 0.15 * severity);
        sink.add(Marker.COMPLETE_BLOOD_COUNT, 0.1 * severity);
    }
}
