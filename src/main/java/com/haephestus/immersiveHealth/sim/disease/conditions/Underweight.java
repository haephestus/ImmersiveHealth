package com.haephestus.immersiveHealth.sim.disease.conditions;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.sim.disease.DeficiencyDisease;
import com.haephestus.immersiveHealth.sim.disease.Host;
import com.haephestus.immersiveHealth.sim.disease.Marker;
import com.haephestus.immersiveHealth.sim.disease.MarkerSink;
import com.haephestus.immersiveHealth.sim.disease.SyndromeSink;
import com.haephestus.immersiveHealth.sim.disease.Syndromes;
import org.jetbrains.annotations.Nullable;

/**
 * A body carrying too little mass: the "underweight" half of the composition consequences
 * (D-065).
 *
 * <p>This is a {@link DeficiencyDisease} in the mechanical sense that matters — it is not caught,
 * it derives its severity from the body every tick, and diet is its answer. Thinness is the
 * absence of mass, so it also fits the class's plain description.
 *
 * <p>A body below {@link com.haephestus.immersiveHealth.capabilities.BodyComposition#BMI_UNDERWEIGHT}
 * presents {@link Syndromes#WEAKNESS}: the same impaired strength and healing that a whole-body
 * shortfall produces, because a frame without reserves cannot mount one. The hormonal knock-on
 * (the hypothalamic axis shutting down under sustained energy deficit) is the {@code HORMONES}
 * marker.
 */
public final class Underweight extends DeficiencyDisease {

    public Underweight() {
        super("underweight");
    }

    @Override
    public String display() {
        return "Underweight";
    }

    @Override
    public double severityFrom(Host host) {
        return host.underweightSeverity();
    }

    @Override
    public void contribute(double severity, @Nullable BodyRegion region, Host host,
                           SyndromeSink sink) {
        sink.add(Syndromes.WEAKNESS, severity);
    }

    @Override
    public void markers(double severity, @Nullable BodyRegion region, Host host, MarkerSink sink) {
        sink.add(Marker.HORMONES, 0.3 * severity);
    }
}
