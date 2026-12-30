package com.haephestus.immersiveHealth.sim.disease;

import java.util.Set;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import org.jetbrains.annotations.Nullable;

/**
 * The rule for one disease: what it is caused by, how it presents, and what treats it.
 *
 * <p>An immutable, stateless singleton. All per-case state lives on {@link Condition}; all
 * per-body state lives on {@link DiseaseState}. This split is what makes adding a disease a
 * single subclass rather than an edit to a switch — the registry is simply given another
 * instance, and the engine walks the registry without knowing any disease's name.
 *
 * <p>Two base classes specialise this for the two ways a disease can exist in the world:
 * {@link SeededDisease} (caught from an exposure) and {@link DeficiencyDisease} (derived from a
 * missing store). A disease whose behaviour does not fit either is a sign the taxonomy is wrong,
 * not that a third base is needed.
 *
 * <p>The presentation hooks — {@link #contribute} and {@link #markers} — receive a
 * <em>severity</em> and a <em>region</em>, not a {@link Condition}. That is deliberate: a
 * deficiency disease has no condition to hand (it is derived), and forcing it to fabricate one
 * would be a lie in the type system. A seeded disease passes its own condition's severity and
 * region when the engine calls it.
 */
public abstract class Disease {

    private final String id;
    private final Cause cause;

    protected Disease(String id, Cause cause) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("disease id must not be blank");
        }
        this.id = id;
        this.cause = java.util.Objects.requireNonNull(cause, "cause");
    }

    /** Stable identifier, unique in a {@link DiseaseRegistry}. */
    public final String id() {
        return this.id;
    }

    public final Cause cause() {
        return this.cause;
    }

    /** The clinical name shown to a player. Defaults to the id; override for a display name. */
    public String display() {
        return this.id;
    }

    /**
     * The treatment classes that are a real answer to this disease. Inherited from the cause by
     * default; override only when a disease within a cause is treated differently.
     */
    public Set<TreatmentClass> treatableBy() {
        return this.cause.treatments();
    }

    /**
     * True if this disease should survive the player's death.
     *
     * <p>False for everything modelled so far: the body is fresh on respawn and a cold should not
     * follow you through it. A future chronic/carrier disease overrides this.
     */
    public boolean retainedOnDeath() {
        return false;
    }

    /** True for a carrier state — a body that spreads a disease without suffering its full effect. */
    public boolean isCarrierState() {
        return false;
    }

    /** The severity actually presenting for a stored condition. Seeds override with body state. */
    public double severityOf(Condition condition, Host host) {
        return condition.severity();
    }

    /** Whether a stored condition is currently presenting at all (as opposed to incubating). */
    public boolean active(Condition condition, Host host) {
        return true;
    }

    /**
     * Raises the syndromes this disease presents at a given severity.
     *
     * @param severity the presenting severity, 0..1
     * @param region   the affected region, or {@code null} if systemic
     * @param host     the body, for diseases whose presentation reads it
     * @param sink     the accumulator to contribute to
     */
    public abstract void contribute(double severity, @Nullable BodyRegion region, Host host,
                                    SyndromeSink sink);

    /**
     * Raises the blood markers this disease presents at a given severity.
     *
     * <p>Empty by default: a disease with no measured marker is silent, not fake.
     */
    public void markers(double severity, @Nullable BodyRegion region, Host host, MarkerSink sink) {
    }

    /**
     * Advances a stored condition by one tick. May mutate it or ask the context to spawn/cure.
     *
     * <p>Empty by default. Only seeded diseases override; a deficiency disease is recomputed
     * every tick rather than progressed.
     */
    public void progress(Condition condition, Host host, DiseaseContext context) {
    }

    /**
     * Severity at/above which oral medication is unreliable for this disease (shock/vomiting/
     * malabsorption) and injection should be used. {@code Double.POSITIVE_INFINITY} means oral
     * delivery is always allowed.
     */
    public double oralBlockedSeverity() {
        return Double.POSITIVE_INFINITY;
    }

    /**
     * How strongly a treatment of this class acts, by class alone — the phase-blind response.
     *
     * <p>Zero for any class not in {@link #treatableBy()} — the wrong-class no-op is enforced
     * here so no caller has to remember it. This is the primitive a phase-gated disease reuses:
     * it gives the class-gated potency, and the override scales that by phase.
     */
    public double responseTo(Treatment treatment) {
        return treatableBy().contains(treatment.kind()) ? treatment.potency() : 0.0;
    }

    /**
     * How strongly a treatment acts given the case's phase, 0 (no effect) to 1 (cure).
     *
     * <p><b>Default: phase-blind</b> — identical to {@link #responseTo(Treatment)}. The engine
     * calls this form, so a disease that has a treatment window overrides <em>this</em> method and
     * reads the condition: {@link Condition#isIncubating()} for a binary early-only window,
     * {@link Condition#incubationProgress()} for a graded one that fades toward onset. The
     * class-gate is still available as {@code super.responseTo(condition, treatment)}.
     *
     * <p>There is deliberately no flag or subtype marking a disease "phase-gated". A disease that
     * has a window necessarily has the code for it, so a declaration would only restate what the
     * override already says; the engine needs no branch on it, because both the window and the
     * severity curve are already per-disease methods. A disease with no window inherits this and
     * behaves as if treatment were phase-blind, which is the mix the design settled on.
     */
    public double responseTo(Condition condition, Treatment treatment) {
        return responseTo(treatment);
    }
}
