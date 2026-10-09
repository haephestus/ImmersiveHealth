package com.haephestus.immersiveHealth.sim.disease.conditions;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Micronutrients.Micronutrient;
import com.haephestus.immersiveHealth.sim.disease.DeficiencyDisease;
import com.haephestus.immersiveHealth.sim.disease.Host;
import com.haephestus.immersiveHealth.sim.disease.Marker;
import com.haephestus.immersiveHealth.sim.disease.MarkerSink;
import com.haephestus.immersiveHealth.sim.disease.SyndromeSink;
import com.haephestus.immersiveHealth.sim.disease.Syndromes;
import org.jetbrains.annotations.Nullable;

/**
 * Beriberi from thiamin (B1) loss — the migration of {@code NutritionSyndromes.Syndrome
 * .METABOLIC_DEPRESSION}.
 *
 * <p>The real disease also damages nerves, and vanilla has no honest nerve-damage effect, so the
 * neurological half is deliberately not borrowed here — the {@link Syndromes#NEUROLOGICAL}
 * syndrome is tracked and silent. Only the metabolic depression is presented, exactly as the old
 * enum did. Preserving that judgement is the point: the migration must not quietly start
 * misrepresenting the neuropathy just because a syndrome slot now exists for it.
 */
public final class Beriberi extends DeficiencyDisease {

    public Beriberi() {
        super("beriberi");
    }

    @Override
    public String display() {
        return "Beriberi";
    }

    @Override
    public double severityFrom(Host host) {
        return host.deficiency(Micronutrient.THIAMIN);
    }

    @Override
    public void contribute(double severity, @Nullable BodyRegion region, Host host,
                           SyndromeSink sink) {
        sink.add(Syndromes.METABOLIC_DEPRESSION, severity);
    }

    @Override
    public void markers(double severity, @Nullable BodyRegion region, Host host, MarkerSink sink) {
        sink.add(Marker.BASAL_FLOW, 0.15 * severity);
    }
}
