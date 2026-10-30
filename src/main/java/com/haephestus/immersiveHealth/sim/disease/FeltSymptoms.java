package com.haephestus.immersiveHealth.sim.disease;

import java.util.List;
import java.util.Map;

/**
 * The three felt symptoms a body can read as, distilled from a live syndrome map.
 *
 * <p>This is the model half of the symptom HUD: given the syndromes currently presenting on a
 * body and their severities, how strongly does that body feel a fever, pain and fatigue. The
 * mapping is the same one the disease board applies per disease (via {@code Syndromes.FEVER},
 * {@code PAIN}, {@code FATIGUE} and the profile's presentations) — the board answers "would this
 * disease feel X", this answers "is this body feeling X now". Each value is the strongest
 * severity among the bucket's syndromes, so a body with both a musculoskeletal and a
 * haemorrhagic presentation reads the worse of the two, never their sum.
 *
 * <p>Severity is 0..1 with 0 meaning the symptom is not felt. Callers scale a source's severities
 * by that source's symptom-strength config <em>before</em> folding them here — the model does not
 * know which config a caller applied, only what the body is presenting.
 */
public record FeltSymptoms(double fever, double pain, double fatigue) {

    /** A body with nothing felt: no syndromes, or every syndrome below presence. */
    public static final FeltSymptoms NONE = new FeltSymptoms(0.0, 0.0, 0.0);

    /** True when the body feels any of the three symptoms. */
    public boolean any() {
        return fever > 0.0 || pain > 0.0 || fatigue > 0.0;
    }

    /**
     * Reads the felt symptoms off a severity map: per bucket, the strongest severity among the
     * bucket's syndromes, defaulting to 0 when none present. {@code null} values are treated as
     * absent so callers can pass the engine's maps straight in.
     */
    public static FeltSymptoms of(Map<Syndrome, Double> syndromes) {
        return new FeltSymptoms(
                bucket(syndromes, Syndromes.FEVER),
                bucket(syndromes, Syndromes.PAIN),
                bucket(syndromes, Syndromes.FATIGUE));
    }

    private static double bucket(Map<Syndrome, Double> syndromes, List<Syndrome> bucket) {
        double strongest = 0.0;
        for (Syndrome syndrome : bucket) {
            Double severity = syndromes == null ? null : syndromes.get(syndrome);
            if (severity != null && severity > strongest) {
                strongest = severity;
            }
        }
        return strongest;
    }
}