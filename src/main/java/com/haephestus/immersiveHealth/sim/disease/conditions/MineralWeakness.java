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
 * Weakness from exhausted mineral salts — the migration of {@code NutritionSyndromes.Syndrome
 * .WEAKNESS}.
 *
 * <p>Magnesium, potassium and phosphorus each sap a body in their own way (cramps, arrhythmia,
 * bone pain), and all read as a body that fights weakly; the fuzzy-OR over the three is kept
 * exactly as the old enum had it. Naming it "mineral weakness" rather than just "weakness" keeps
 * the disease distinct from the {@link Syndromes#WEAKNESS} presentation it feeds, which a
 * bacterial or wasting cause could also feed later.
 */
public final class MineralWeakness extends DeficiencyDisease {

    public MineralWeakness() {
        super("mineral_weakness");
    }

    @Override
    public String display() {
        return "Mineral weakness";
    }

    @Override
    public double severityFrom(Host host) {
        return fuzzyOr(
                host.deficiency(Micronutrient.MAGNESIUM),
                host.deficiency(Micronutrient.POTASSIUM),
                host.deficiency(Micronutrient.PHOSPHORUS));
    }

    @Override
    public void contribute(double severity, @Nullable BodyRegion region, Host host,
                           SyndromeSink sink) {
        sink.add(Syndromes.WEAKNESS, severity);
    }

    @Override
    public void markers(double severity, @Nullable BodyRegion region, Host host, MarkerSink sink) {
        sink.add(Marker.BASAL_FLOW, 0.1 * severity);
    }
}
