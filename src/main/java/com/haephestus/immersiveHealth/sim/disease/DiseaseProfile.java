package com.haephestus.immersiveHealth.sim.disease;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A read-only, derived description of one {@link Disease}: what it presents and which markers it
 * raises.
 *
 * <p><b>Why this is derived and not declared.</b> A disease's presentations and markers live in
 * imperative code — {@link Disease#contribute} and {@link Disease#markers} — gated behind severity
 * ladders. There is no list to read: {@code WoundInfection} raises sepsis only above 0.8, and it
 * does that with an {@code if}. A hand-maintained table on the information board would therefore
 * be a second copy of the same rules, free to drift the first time a threshold moves. So instead
 * of transcribing the rules, this profile asks the disease itself: it calls the real hooks with a
 * capturing sink and reads back what they raised, over a sweep of severities.
 *
 * <p><b>How the ladders are collapsed.</b> The hooks are probed at every severity from 0.05 to
 * 1.00 in steps of 0.05 and the union of what they raise is the profile. Every ladder in the model
 * is monotonic — a step ({@code severity >= t}) or a ramp that only grows — so the union over a
 * fine grid is exactly the set of presentations reachable at <em>some</em> severity. It is
 * deliberately not the set at any one severity: the board describes what the disease can present,
 * which is more than it presents at 0.4.
 *
 * <p>Presentations come back in first-seen order, so a disease reads as its escalation ladder:
 * the always-present syndrome first, then each escalation above it. Markers are a set — the board
 * lists them, it does not rank them.
 *
 * <p>A neutral {@link Host} and a {@code null} region are supplied. No shipped disease reads either
 * in its hooks today; one that later does gets the baseline answer rather than a wrong one.
 *
 * <p>This class is pure: it names only sim types and builds no {@code net.minecraft} object, so it
 * is usable on both sides and testable without bootstrapping the game (D-044).
 */
public record DiseaseProfile(Disease disease, List<Syndrome> presentations, List<Marker> markers) {

    public DiseaseProfile {
        Objects.requireNonNull(disease, "disease");
        presentations = List.copyOf(presentations);
        markers = List.copyOf(markers);
    }

    /** The severities the hooks are probed at: 0.05, 0.10, ... 1.00. */
    private static final double[] PROBE_SEVERITIES = probeSeverities();

    private static double[] probeSeverities() {
        double[] out = new double[20];
        for (int i = 0; i < out.length; i++) {
            out[i] = (i + 1) * 0.05;
        }
        return out;
    }

    /** Derives the profile of a single disease. Cheap: twenty hook calls, no allocation of note. */
    public static DiseaseProfile of(Disease disease) {
        Objects.requireNonNull(disease, "disease");

        // LinkedHashMap keyed on the syndrome just to dedupe while preserving first-seen order.
        Map<Syndrome, Double> syndromes = new LinkedHashMap<>();
        LinkedHashSet<Marker> markers = new LinkedHashSet<>();

        SyndromeSink syndromeSink = (syndrome, severity) -> {
            // A ladder that fires exactly at its threshold contributes a zero ramp (e.g. the
            // sepsis ramp at 0.8 reads (0.8-0.8)/0.2*0.6 = 0). A zero is "not presenting yet",
            // so it must not enroll the syndrome; a later probe on the same ladder does.
            if (severity > 0.0) {
                syndromes.putIfAbsent(syndrome, severity);
            }
        };
        MarkerSink markerSink = (marker, amount) -> {
            if (amount > 0.0) {
                markers.add(marker);
            }
        };

        Host host = Host.neutral();
        for (double severity : PROBE_SEVERITIES) {
            disease.contribute(severity, null, host, syndromeSink);
            disease.markers(severity, null, host, markerSink);
        }

        return new DiseaseProfile(disease, new ArrayList<>(syndromes.keySet()),
                new ArrayList<>(markers));
    }

    /** The profiles of a whole registry, in the registry's own order. */
    public static List<DiseaseProfile> catalogue(Collection<Disease> diseases) {
        List<DiseaseProfile> out = new ArrayList<>(diseases.size());
        for (Disease disease : diseases) {
            out.add(of(disease));
        }
        return List.copyOf(out);
    }
}
