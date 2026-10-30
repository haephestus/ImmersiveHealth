package com.haephestus.immersiveHealth.sim.disease.conditions;

import java.util.Set;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.WoundType;
import com.haephestus.immersiveHealth.sim.disease.Cause;
import com.haephestus.immersiveHealth.sim.disease.Exposure;
import com.haephestus.immersiveHealth.sim.disease.Host;
import com.haephestus.immersiveHealth.sim.disease.Marker;
import com.haephestus.immersiveHealth.sim.disease.MarkerSink;
import com.haephestus.immersiveHealth.sim.disease.SeededDisease;
import com.haephestus.immersiveHealth.sim.disease.SyndromeSink;
import com.haephestus.immersiveHealth.sim.disease.Syndromes;
import com.haephestus.immersiveHealth.sim.disease.TreatmentClass;
import org.jetbrains.annotations.Nullable;

/**
 * A dislocation or bad sprain — the traumatic exemplar.
 *
 * <p>Traumatic disease is the awkward one for a "disease" model, and that is why it is included
 * first rather than last: it has no incubation, no pathogen and no transmission, yet it must
 * present through the same syndrome machinery and be treated through the same {@code Treatment}
 * path as an infection. A dislocation is seeded by an immediate {@link Exposure} (a fall that
 * produced a {@link WoundType#SPRAIN} or {@link WoundType#BLUNT}) and presents as
 * {@link Syndromes#MUSCULOSKELETAL} injury.
 *
 * <p><b>Reduced by immobilization, not by a treatment class.</b> A bone out of joint is put back
 * and held — the bone-fixation bands (the splint) on the affected region, applied through
 * {@code DiseaseEngine.resolve}. So this disease declares <em>no</em> treatable class
 * ({@link #treatableBy()}), overriding {@link Cause#TRAUMATIC}'s default: the surgical kit is for
 * a foreign body or a growth, not for a bone. The sim's one concession is that the splint reaches
 * the model through the disease layer rather than the engine special-casing a bone — the same move
 * the antiseptic makes through {@code prevent}.
 */
public final class BoneDislocation extends SeededDisease {

    /** The registry id, so callers (the splint) can name this disease without a string literal. */
    public static final String ID = "bone_dislocation";

    public BoneDislocation() {
        super(ID, Cause.TRAUMATIC);
    }

    /**
     * No treatment class fixes a dislocation — see the class comment.
     *
     * <p>Empty on purpose, overriding {@link Cause#TRAUMATIC}'s {@code SURGICAL} default. It makes
     * "an antibiotic for a bad sprain" and "the surgeon's kit for a bone out of joint" both no-ops,
     * the same wrong-class honesty that stops an antibiotic curing influenza.
     */
    @Override
    public Set<TreatmentClass> treatableBy() {
        return Set.of();
    }

    @Override
    public String display() {
        return "Bone dislocation";
    }

    @Override
    public boolean accepts(Exposure exposure) {
        return exposure.kind() == Exposure.Kind.WOUND
                && (exposure.hasWound(WoundType.SPRAIN) || exposure.hasWound(WoundType.BLUNT));
    }

    @Override
    public double seedChance(Exposure exposure) {
        return Math.min(0.9, 0.5 * exposure.magnitude());
    }

    @Override
    public int baseIncubationTicks(Exposure exposure) {
        // Immediate. Mechanical injuries do not incubate.
        return 0;
    }

    @Override
    public double initialSeverity(Exposure exposure) {
        return Math.min(1.0, 0.4 + 0.5 * exposure.magnitude());
    }

    @Override
    public void contribute(double severity, @Nullable BodyRegion region, Host host,
                           SyndromeSink sink) {
        sink.add(Syndromes.MUSCULOSKELETAL, severity);
        sink.add(Syndromes.LOCAL_INFLAMMATION, severity * 0.5);
    }

    @Override
    public void markers(double severity, @Nullable BodyRegion region, Host host, MarkerSink sink) {
        sink.add(Marker.BASAL_FLOW, 0.15 * severity);
        sink.add(Marker.COMPLETE_BLOOD_COUNT, 0.1 * severity);
    }
}
