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
 * A body carrying too much mass: the "obese" half of the composition consequences (D-065).
 *
 * <p><b>Why this is a {@code DeficiencyDisease} despite not being a deficiency.</b> The taxonomy's
 * real split is <em>seeded</em> vs <em>derived</em>: a disease is either caught from an exposure or
 * recomputed from the body each tick. Obesity is derived — from body composition — and its answer
 * is diet, so it takes the same machinery and the same one applier/one ledger route as
 * {@link Underweight}. Only the word "deficiency" is a poor fit, and the mechanism is not.
 *
 * <p>A body above {@link com.haephestus.immersiveHealth.capabilities.BodyComposition#BMI_OVERWEIGHT}
 * presents {@link Syndromes#ENDOCRINE} (the metabolic and hormonal disturbance of excess adiposity)
 * and {@link Syndromes#METABOLIC_DEPRESSION} (the fatigue that comes with it). The endocrinological
 * readout is the {@code HORMONES} marker. This is the coarse vocabulary the syndrome set offers for
 * "cardiometabolic"; there is no dedicated cardiac syndrome, and inventing one for a single cause
 * would be a syndrome with one disease behind it.
 */
public final class Obesity extends DeficiencyDisease {

    public Obesity() {
        super("obesity");
    }

    @Override
    public String display() {
        return "Obesity";
    }

    @Override
    public double severityFrom(Host host) {
        return host.obesitySeverity();
    }

    @Override
    public void contribute(double severity, @Nullable BodyRegion region, Host host,
                           SyndromeSink sink) {
        sink.add(Syndromes.ENDOCRINE, severity);
        sink.add(Syndromes.METABOLIC_DEPRESSION, severity);
    }

    @Override
    public void markers(double severity, @Nullable BodyRegion region, Host host, MarkerSink sink) {
        sink.add(Marker.HORMONES, 0.4 * severity);
    }
}
