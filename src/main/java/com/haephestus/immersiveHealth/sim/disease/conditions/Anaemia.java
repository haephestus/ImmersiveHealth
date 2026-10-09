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
 * Anaemia from iron, folate or B12 loss — the nutritional exemplar, and the migration of the
 * original {@code NutritionSyndromes.Syndrome.ANEMIA} into the shared framework.
 *
 * <p>It is the clearest illustration of why "deficiency disease" and "syndrome" are different
 * things: three distinct stores each cause anaemia by a different mechanism, and the disease
 * aggregate is a fuzzy-OR across all three. The old enum computed that directly; this class now
 * feeds the same value into {@link Syndromes#ANAEMIA}, where a future bacterial cause could feed
 * it too (chronic infection causes anaemia of inflammation) without this class knowing.
 */
public final class Anaemia extends DeficiencyDisease {

    public Anaemia() {
        super("anaemia");
    }

    @Override
    public String display() {
        return "Anaemia";
    }

    @Override
    public double severityFrom(Host host) {
        return fuzzyOr(
                host.deficiency(Micronutrient.IRON),
                host.deficiency(Micronutrient.FOLATE),
                host.deficiency(Micronutrient.B12));
    }

    @Override
    public void contribute(double severity, @Nullable BodyRegion region, Host host,
                           SyndromeSink sink) {
        sink.add(Syndromes.ANAEMIA, severity);
    }

    @Override
    public void markers(double severity, @Nullable BodyRegion region, Host host, MarkerSink sink) {
        sink.add(Marker.COMPLETE_BLOOD_COUNT, 0.3 * severity);
        sink.add(Marker.BASAL_FLOW, 0.15 * severity);
    }
}
