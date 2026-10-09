package com.haephestus.immersiveHealth.sim.disease;

import java.util.List;
import java.util.Set;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import org.jetbrains.annotations.Nullable;

/**
 * A disease that <em>is</em> the absence of something: anaemia is low iron, beriberi is low
 * thiamin. It is not caught and does not incubate.
 *
 * <p>This is why nutrition is a cause like any other rather than a separate system. A deficiency
 * disease derives its severity from the body every tick ({@link #severityFrom}), presents through
 * the same {@link #contribute} hook as an infection, and is treated by the same
 * {@link TreatmentClass#NUTRITIONAL} path as any other cause's treatment. The examination table
 * does not need to know which kind it is looking at; it reads aggregated syndromes and markers
 * either way.
 *
 * <p>Severity here is a fuzzy-OR over the contributing stores ({@code 1 - product(1 - s_i)}), the
 * rule {@code NutritionSyndromes} already established: two half-empty causes read as one 0.75
 * presentation, not two 0.5s summed past 1 and not a max that ignores the second cause.
 */
public abstract class DeficiencyDisease extends Disease {

    protected DeficiencyDisease(String id) {
        super(id, Cause.NUTRITIONAL);
    }

    /** This disease's severity on a body, 0 (nothing missing) to 1 (fully depleted). */
    public abstract double severityFrom(Host host);

    @Override
    public Set<TreatmentClass> treatableBy() {
        // Food and supplements, never a pill. Explicit rather than inherited so the intent is
        // readable at this layer too.
        return Set.of(TreatmentClass.NUTRITIONAL);
    }

    @Override
    public boolean active(Condition condition, Host host) {
        return severityFrom(host) > 0.0;
    }

    @Override
    public double severityOf(Condition condition, Host host) {
        return severityFrom(host);
    }

    @Override
    public void progress(Condition condition, Host host, DiseaseContext context) {
        condition.setSeverity(severityFrom(host));
    }

    /** Fuzzy-OR of several severities: {@code 1 - product(1 - s_i)}. */
    protected static double fuzzyOr(double... severities) {
        double combined = 1.0;
        for (double s : severities) {
            combined *= 1.0 - Math.max(0.0, Math.min(1.0, s));
        }
        return 1.0 - combined;
    }

    /** Fuzzy-OR over a list, for a disease driven by many stores. */
    protected static double fuzzyOr(List<Double> severities) {
        double[] array = new double[severities.size()];
        for (int i = 0; i < array.length; i++) {
            array[i] = severities.get(i);
        }
        return fuzzyOr(array);
    }

    /** Convenience: no region — a deficiency is systemic. */
    @Nullable
    protected static BodyRegion noRegion() {
        return null;
    }
}
