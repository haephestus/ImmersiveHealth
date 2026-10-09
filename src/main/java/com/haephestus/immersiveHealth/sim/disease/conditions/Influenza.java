package com.haephestus.immersiveHealth.sim.disease.conditions;

import java.util.Optional;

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
 * Viral influenza — the exemplar that proves cause matters.
 *
 * <p>It presents into the <em>same</em> {@link Syndromes#RESPIRATORY} syndrome a bacterial chest
 * infection would, which is exactly the point of the shared-syndrome model: the symptom does not
 * name the cause. What distinguishes it is the treatment set ({@link
 * com.haephestus.immersiveHealth.sim.disease.TreatmentClass#ANTIVIRAL}, and <b>not</b>
 * {@code ANTIBIOTIC}) and the marker it raises — lymphocytes, where a bacterium raises
 * neutrophils. A player who reads the markers can tell the two apart before reaching for a pill.
 */
public final class Influenza extends SeededDisease {

    public Influenza() {
        super("influenza", Cause.VIRAL);
    }

    @Override
    public String display() {
        return "Influenza";
    }

    @Override
    public boolean accepts(Exposure exposure) {
        return exposure.kind() == Exposure.Kind.PATHOGEN_CONTACT;
    }

    @Override
    public double seedChance(Exposure exposure) {
        return Math.min(0.9, 0.6 * exposure.magnitude());
    }

    @Override
    public int baseIncubationTicks(Exposure exposure) {
        // Two in-game minutes for an unresisting body: a flu is not an instant event, and the
        // delay is what makes the onset feel like an illness rather than a status effect.
        return 2400;
    }

    @Override
    public double initialSeverity(Exposure exposure) {
        return Math.min(1.0, 0.3 + 0.4 * exposure.magnitude());
    }

    @Override
    public Optional<BodyRegion> regionOf(Exposure exposure) {
        // Systemic, not a region: influenza is not a chest wound.
        return Optional.empty();
    }

    @Override
    public void contribute(double severity, @Nullable BodyRegion region, Host host,
                           SyndromeSink sink) {
        sink.add(Syndromes.RESPIRATORY, severity);
        if (severity >= 0.4) {
            sink.add(Syndromes.SYSTEMIC_INFLAMMATION, severity * 0.7);
        }
    }

    @Override
    public void markers(double severity, @Nullable BodyRegion region, Host host, MarkerSink sink) {
        sink.add(Marker.LYMPHOCYTES, 0.4 + 0.5 * severity);
        sink.add(Marker.COMPLETE_BLOOD_COUNT, 0.2 + 0.4 * severity);
        sink.add(Marker.IMMUNOGLOBULIN_G, 0.2 + 0.3 * severity);
        sink.add(Marker.BASAL_FLOW, 0.3 * severity);
    }
}
