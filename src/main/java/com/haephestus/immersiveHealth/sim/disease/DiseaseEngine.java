package com.haephestus.immersiveHealth.sim.disease;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import org.jetbrains.annotations.Nullable;

/**
 * Drives the disease model: seeds cases from exposures, ticks them, aggregates their syndromes and
 * markers, and applies treatment.
 *
 * <p>Every method is pure with respect to the game: it takes a {@link DiseaseState} and a
 * {@link Host} and never reaches for a player, a world, or a registry of vanilla objects. That is
 * what lets the whole model be exercised on a build server — the seeding probability is supplied
 * as a {@code roll} rather than drawn internally, so a test can force or forbid a seed and assert
 * on the result.
 *
 * <p><b>Two sources of disease, one output.</b> The engine walks both the stored seeded
 * conditions and the registry's deficiency diseases, and both end up in the same syndrome map and
 * marker set. A caller asking "what syndromes does this body have" does not need to know which
 * kind produced them; that is the entire reason the framework exists.
 */
public final class DiseaseEngine {

    private final DiseaseRegistry registry;
    private final Supplier<SyndromeRegistry> syndromeSource;

    public DiseaseEngine(DiseaseRegistry registry, SyndromeRegistry syndromeRegistry) {
        this(registry, () -> syndromeRegistry);
    }

    /**
     * An engine whose syndrome set can be swapped underneath it.
     *
     * <p>A datapack reload replaces the game's syndrome registry without rebuilding every disease
     * and engine that referenced the old one, so the game constructs its engine over a supplier
     * that always hands back the current registry. Tests and headless callers use the fixed
     * constructor above.
     */
    public DiseaseEngine(DiseaseRegistry registry, Supplier<SyndromeRegistry> syndromeSource) {
        this.registry = registry;
        this.syndromeSource = syndromeSource;
    }

    /** The engine over the first-party disease and syndrome sets. */
    public static DiseaseEngine predefined() {
        return new DiseaseEngine(DiseaseRegistry.predefined(), SyndromeRegistry.predefined());
    }

    public DiseaseRegistry registry() {
        return this.registry;
    }

    public SyndromeRegistry syndromeRegistry() {
        return this.syndromeSource.get();
    }

    /**
     * Attempts to seed every disease the exposure could cause, each on its own roll.
     *
     * <p><b>Independent, not first-wins.</b> One event can genuinely produce more than one
     * disease — a single fall can break skin and dislocate the same limb — so each accepted
     * disease draws separately and the outcomes stack. The previous first-wins rule made the
     * result depend on registry order and quietly forbade co-occurrence; the cost is that a
     * caller must now supply one roll per candidate rather than one per exposure, which is what
     * the {@link DoubleSupplier} is for. A test passes a constant; the game passes the RNG.
     *
     * @param rolls a supplier of values in [0,1) — called once per accepted disease
     * @param host  the body, read for how resistance stretches incubation
     * @return the diseases that actually seeded, in registry order (possibly empty)
     */
    public List<Disease> expose(DiseaseState state, Exposure exposure, DoubleSupplier rolls,
                                Host host) {
        List<Disease> seeded = new ArrayList<>();
        for (SeededDisease disease : this.registry.seededDiseases()) {
            if (state.has(disease) || !disease.accepts(exposure)) {
                continue;
            }
            if (rolls.getAsDouble() < disease.seedChance(exposure)) {
                Condition condition = new Condition(
                        disease, disease.regionOf(exposure).orElse(null),
                        disease.initialSeverity(exposure));
                condition.setIncubationRemaining(disease.incubationTicks(exposure, host));
                state.add(condition);
                seeded.add(disease);
            }
        }
        return seeded;
    }

    /**
     * Advances every stored condition by one tick.
     *
     * <p>Age and incubation are the engine's job; what a disease <em>does</em> as it ages is the
     * disease's. A disease that resolves into a successor asks the context to spawn it, and the
     * spawn lands on the same state with the same no-duplicate rule.
     */
    public void tick(DiseaseState state, Host host) {
        List<Condition> cures = new ArrayList<>();
        DiseaseContext context = new DiseaseContext() {
            @Override
            public void spawn(Disease disease, @Nullable BodyRegion region, double severity) {
                Condition spawned = new Condition(disease, region, severity);
                spawned.setIncubationRemaining(0);
                state.add(spawned);
            }

            @Override
            public void cure(Condition condition) {
                cures.add(condition);
            }
        };
        for (Condition condition : List.copyOf(state.conditions())) {
            condition.tick();
            Disease disease = condition.disease();
            if (disease.active(condition, host)) {
                disease.progress(condition, host, context);
            }
        }
        for (Condition condition : cures) {
            state.remove(condition);
        }
    }

    /**
     * Every syndrome presenting on this body, with its aggregated severity, 0..1.
     *
     * <p>Combination is a fuzzy-OR: two causes at 0.5 read as 0.75, never 1.0 from a sum and
     * never 0.5 from a max. The map is insertion-ordered so the caller sees a stable ordering
     * across ticks.
     */
    public Map<Syndrome, Double> syndromes(DiseaseState state, Host host) {
        Map<Syndrome, Double> aggregated = new LinkedHashMap<>();
        SyndromeSink sink = fuzzySink(aggregated);
        contributeSeeded(state, host, sink);
        contributeDeficiency(host, sink);
        return aggregated;
    }

    /** The syndromes from stored seeded conditions alone. */
    public Map<Syndrome, Double> seededSyndromes(DiseaseState state, Host host) {
        Map<Syndrome, Double> aggregated = new LinkedHashMap<>();
        contributeSeeded(state, host, fuzzySink(aggregated));
        return aggregated;
    }

    /** The syndromes from nutritional deficiency alone — the nutrition pass's narrow view. */
    public Map<Syndrome, Double> deficiencySyndromes(Host host) {
        Map<Syndrome, Double> aggregated = new LinkedHashMap<>();
        contributeDeficiency(host, fuzzySink(aggregated));
        return aggregated;
    }

    /** Every blood marker this body's diseases raise, 0..1. */
    public Markers markers(DiseaseState state, Host host) {
        Markers.Builder builder = Markers.builder();
        MarkerSink sink = builder::add;
        for (Condition condition : state.conditions()) {
            Disease disease = condition.disease();
            if (!disease.active(condition, host)) {
                continue;
            }
            double severity = disease.severityOf(condition, host);
            if (severity > 0) {
                disease.markers(severity, condition.region(), host, sink);
            }
        }
        for (DeficiencyDisease disease : this.registry.deficiencyDiseases()) {
            double severity = disease.severityFrom(host);
            if (severity > 0) {
                disease.markers(severity, null, host, sink);
            }
        }
        return builder.build();
    }

    /**
     * Applies a treatment to every stored condition it answers.
     *
     * <p>A treatment only touches conditions whose disease declares its class; the rest are
     * untouched. Severity is reduced by the response fraction, and a case reduced to zero is
     * removed — a full-strength correct treatment is a cure. The response is asked of the disease
     * with the condition in hand, so a disease with a treatment window can answer zero outside it;
     * a phase-blind disease ignores the condition and behaves as before.
     *
     * <p>Deficiency diseases are not stored, so this cannot cure them; they are treated by
     * refilling the store, which is the nutrition system's job. That is intentional, not a gap.
     *
     * @return true if any condition responded
     */
    public boolean treat(DiseaseState state, Treatment treatment) {
        boolean any = false;
        for (Condition condition : List.copyOf(state.conditions())) {
            double response = condition.disease().responseTo(condition, treatment);
            if (response <= 0.0) {
                continue;
            }
            condition.setSeverity(condition.severity() * (1.0 - response));
            if (condition.severity() <= 1.0E-6) {
                state.remove(condition);
            }
            any = true;
        }
        return any;
    }

    /**
     * Prevents one disease on a body region before it presents — removes incubating cases only.
     *
     * <p><b>Not {@link #treat}, and deliberately so.</b> {@code treat} is the systemic cure:
     * class-gated, it reduces severity and can empty a case outright. This is the topical
     * antiseptic: aimed at a single named disease, scoped to the region it was applied to, and
     * effective only while the case is still incubating. A presenting infection has taken, and a
     * lotion on the skin does not reach it — that is why an established wound infection needs an
     * antibiotic and not a wipe. Cleaning a wound stops it getting infected; it does not un-infect
     * it.
     *
     * <p>Region is identity, not proximity: a case on another region is out of a topical agent's
     * reach, and a case that has spread body-wide (a {@code null} region) is never caught by a
     * {@code null}-region call here, because only the exact region matches.
     *
     * @param disease the disease to prevent (by identity — one disease, not its whole cause)
     * @param region  the region cleaned; matched exactly
     * @return true if at least one incubating case was prevented
     */
    public boolean prevent(DiseaseState state, Disease disease, @Nullable BodyRegion region) {
        boolean any = false;
        for (Condition condition : List.copyOf(state.conditions())) {
            if (condition.disease() != disease
                    || !condition.isIncubating()
                    || condition.region() != region) {
                continue;
            }
            state.remove(condition);
            any = true;
        }
        return any;
    }

    /**
     * Resolves a named condition on one region outright — a mechanical reduction, not a cure by
     * class.
     *
     * <p><b>Not {@link #treat}, and not {@link #prevent}.</b> {@code treat} is class-gated and
     * body-wide: an antibiotic acts on every bacterial case at once. {@code prevent} is topical and
     * reaches only an incubating case. This is neither — it targets one disease by identity on one
     * region and removes it whatever its phase, because a dislocation has no incubation and no class
     * that fixes it: a bone is put back in place, once, on the limb it is on. The splint reaches the
     * model through here, exactly as the antiseptic reaches it through {@code prevent}.
     *
     * <p>Region is identity, not proximity: only the exact region is reduced, so splinting the left
     * leg does nothing for a shoulder.
     *
     * @param disease the disease to resolve (by identity — one disease, not its whole cause)
     * @param region  the region treated; matched exactly
     * @return true if a case was resolved
     */
    public boolean resolve(DiseaseState state, Disease disease, @Nullable BodyRegion region) {
        boolean any = false;
        for (Condition condition : List.copyOf(state.conditions())) {
            if (condition.disease() != disease || condition.region() != region) {
                continue;
            }
            state.remove(condition);
            any = true;
        }
        return any;
    }

    private void contributeSeeded(DiseaseState state, Host host, SyndromeSink sink) {
        for (Condition condition : state.conditions()) {
            Disease disease = condition.disease();
            if (!disease.active(condition, host)) {
                continue;
            }
            double severity = disease.severityOf(condition, host);
            if (severity > 0) {
                disease.contribute(severity, condition.region(), host, sink);
            }
        }
    }

    private void contributeDeficiency(Host host, SyndromeSink sink) {
        for (DeficiencyDisease disease : this.registry.deficiencyDiseases()) {
            double severity = disease.severityFrom(host);
            if (severity > 0) {
                disease.contribute(severity, null, host, sink);
            }
        }
    }

    /** A sink that fuzzy-ORs into a map: {@code 1 - (1-a)(1-b)}. */
    private static SyndromeSink fuzzySink(Map<Syndrome, Double> aggregated) {
        return (syndrome, severity) -> {
            if (severity <= 0) {
                return;
            }
            aggregated.merge(syndrome, Math.min(1.0, severity),
                    (a, b) -> 1.0 - (1.0 - a) * (1.0 - b));
        };
    }
}
