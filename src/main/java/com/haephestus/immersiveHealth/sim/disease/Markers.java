package com.haephestus.immersiveHealth.sim.disease;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

import com.haephestus.immersiveHealth.sim.Biomarkers;

/**
 * A computed set of the twelve {@link Marker} readings for one body, each 0 (normal) to 1 (as
 * deranged as this model can express).
 *
 * <p>This replaces the placeholder {@link Biomarkers}, whose javadoc called every reading a lie.
 * The lying part was never the shape — twelve readouts is the shape the examination table needs —
 * it was that nothing computed them. This class is the thing that computes them: the disease
 * framework accumulates into it and the screen reads it out.
 *
 * <p>Stored as fractions, not the raw integers the panel displays. The fraction is the sim-side
 * truth and the integer is a rendering choice, so the boundary to {@link Biomarkers} does the
 * one conversion ({@link #percent}) rather than every consumer doing its own scaling.
 *
 * <p>Immutable. {@link #builder} is the mutable accumulator used while walking the active
 * diseases and is discarded once built.
 */
public final class Markers {

    private final EnumMap<Marker, Double> values;

    private Markers(EnumMap<Marker, Double> values) {
        this.values = values;
    }

    /** Every marker at zero — a body with no disease contributing anything. */
    public static Markers zeroed() {
        EnumMap<Marker, Double> values = new EnumMap<>(Marker.class);
        for (Marker m : Marker.values()) {
            values.put(m, 0.0);
        }
        return new Markers(values);
    }

    /** The raw fraction for one marker, 0..1. */
    public double get(Marker marker) {
        return this.values.getOrDefault(marker, 0.0);
    }

    /**
     * The panel's integer readout for one marker, 0..100.
     *
     * <p>Rounded, not truncated: a marker at 0.999 must not read 99 as though it were one step
     * short of full when it is at full. The range is deliberate — the H&D screen's own columns
     * are small integers, and 0..100 keeps every marker on the same scale.
     */
    public int percent(Marker marker) {
        return (int) Math.round(get(marker) * 100.0);
    }

    /** The twelve readings in the display order {@link Biomarkers} declares. */
    public Biomarkers toBiomarkers() {
        return new Biomarkers(
                percent(Marker.NEUTROPHILS),
                percent(Marker.LYMPHOCYTES),
                percent(Marker.OSMOTIC_PRESSURE),
                percent(Marker.LIQUIDITY),
                percent(Marker.COMPLETE_BLOOD_COUNT),
                percent(Marker.CARCINOEMBRYONIC_ANTIGEN),
                percent(Marker.BASAL_FLOW),
                percent(Marker.HORMONES),
                percent(Marker.IMMUNOGLOBULIN_G),
                percent(Marker.IMMUNOGLOBULIN_D),
                percent(Marker.FOAM),
                percent(Marker.PARASITES));
    }

    /** An unmodifiable view of all twelve fractions. */
    public Map<Marker, Double> asMap() {
        return Collections.unmodifiableMap(this.values);
    }

    public static Builder builder() {
        return new Builder();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Markers markers && this.values.equals(markers.values);
    }

    @Override
    public int hashCode() {
        return this.values.hashCode();
    }

    @Override
    public String toString() {
        return "Markers" + this.values;
    }

    /**
     * Mutable accumulation of marker contributions.
     *
     * <p>Contributions are summed and saturating-clamped to 1. A marker on this panel is an
     * intensity, not a count, so two diseases both raising inflammation should read worse than
     * either alone but cannot read "more than deranged". Saturation is that promise.
     */
    public static final class Builder {

        private final EnumMap<Marker, Double> values = new EnumMap<>(Marker.class);

        private Builder() {
            for (Marker m : Marker.values()) {
                values.put(m, 0.0);
            }
        }

        /** Adds an amount to a marker, clamping the running total to 0..1. */
        public Builder add(Marker marker, double amount) {
            if (amount <= 0) {
                return this;
            }
            values.put(marker, Math.min(1.0, values.get(marker) + amount));
            return this;
        }

        public Markers build() {
            return new Markers(new EnumMap<>(this.values));
        }
    }
}
