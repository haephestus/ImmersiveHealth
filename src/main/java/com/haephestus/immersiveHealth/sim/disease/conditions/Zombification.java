package com.haephestus.immersiveHealth.sim.disease.conditions;

import java.util.Optional;
import java.util.Set;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.sim.disease.Cause;
import com.haephestus.immersiveHealth.sim.disease.Condition;
import com.haephestus.immersiveHealth.sim.disease.DiseaseContext;
import com.haephestus.immersiveHealth.sim.disease.Exposure;
import com.haephestus.immersiveHealth.sim.disease.Host;
import com.haephestus.immersiveHealth.sim.disease.Marker;
import com.haephestus.immersiveHealth.sim.disease.MarkerSink;
import com.haephestus.immersiveHealth.sim.disease.SeededDisease;
import com.haephestus.immersiveHealth.sim.disease.SyndromeSink;
import com.haephestus.immersiveHealth.sim.disease.Syndromes;
import com.haephestus.immersiveHealth.sim.disease.Treatment;
import com.haephestus.immersiveHealth.sim.disease.TreatmentClass;
import org.jetbrains.annotations.Nullable;

/**
 * Zombification — the infection committed by the ImmersiveZombies bite packet, carried through
 * Core's {@code PlayerInfectedEvent}.
 *
 * <p><b>The incubation IS the disease.</b> Where influenza incubates silently and then
 * presents, this case presents from the first tick: the severity ramp is the clinical course of
 * the three days. {@link #progress} derives the presenting severity from
 * {@link Condition#incubationProgress()} every tick, so severity is the clock — there is no
 * severity to grind down with painkillers and no treatment that arrests it short of removal.
 * The terminal stage (full incubation) is the transformation handover: ImmersiveZombies owns
 * the zombify itself; this case only gets each body to the door.
 *
 * <p><b>The cure is pathogen-derived, because the pathogen is novel.</b> An uncharacterised
 * agent resists every synthetic in the pharmacy, so {@link #treatableBy()} declares only
 * {@link TreatmentClass#ANTIDOTE} — the antiserum ground from zombified flesh. The class-gate
 * in {@link Disease#responseTo} then enforces the honest no-ops for free: an antibiotic does
 * nothing (this is viral), an antiviral does nothing (synthetics were not built for this
 * agent), and the framework's mis-match rule means those silences need no code of their own.
 *
 * <p><b>Incubation is the packet's, not the host's.</b> {@link #incubationTicks} returns the
 * base without vitality stretching. Two clocks must agree to the tick — this case's
 * {@code incubationRemaining} and Core's {@code incubationTicks} in the same packet — or the
 * day the player turns and the day the fever peaks could drift apart. Resistance through
 * nutrition already lives in {@code DiseaseEvents}' host, not here.
 */
public final class Zombification extends SeededDisease {

    /** Three game days in ticks: the transmission -> transformation window. */
    public static final int INCUBATION_TICKS = 3 * 24000;

    public Zombification() {
        super("zombification", Cause.VIRAL);
    }

    @Override
    public String display() {
        return "Zombification";
    }

    @Override
    public boolean accepts(Exposure exposure) {
        // Strictly the committed packet. Ordinary pathogen contact must NOT reach this:
        // sharing a room with a zombie bites nobody, and a mob-bite wound exposure is IZ's
        // roll, already spoken for.
        return exposure.kind() == Exposure.Kind.PATHOGEN_SEED;
    }

    @Override
    public double seedChance(Exposure exposure) {
        return 1.0;
    }

    @Override
    public int baseIncubationTicks(Exposure exposure) {
        return INCUBATION_TICKS;
    }

    @Override
    public int incubationTicks(Exposure exposure, Host host) {
        return baseIncubationTicks(exposure);
    }

    @Override
    public double initialSeverity(Exposure exposure) {
        return 0.0;
    }

    @Override
    public Set<TreatmentClass> treatableBy() {
        return Set.of(TreatmentClass.ANTIDOTE);
    }

    @Override
    public boolean active(Condition condition, Host host) {
        // Presents straight through incubation: the whole arc is the presentation.
        return true;
    }

    @Override
    public Optional<BodyRegion> regionOf(Exposure exposure) {
        return Optional.empty();
    }

    /**
     * The presenting severity is the incubation clock: {@code p (0.35 + 0.65 p)}.
     *
     * <p>Slow first day, steep last one — day 1 of 3 reads ~0.19 (a flu-like malaise), day 2
     * ~0.52 (clear collapse), day 3 full 1.0 (transformation door). Overwritten every tick,
     * which is what makes prescriptions of other classes provably pointless: whatever
     * {@code DiseaseEngine.treat} might scratch off, the next tick re-derives it from the
     * clock. Only the full ANTIDOTE removal ends the case.
     */
    @Override
    public void progress(Condition condition, Host host, DiseaseContext context) {
        double p = condition.incubationProgress();
        condition.setSeverity(p * (0.35 + 0.65 * p));
    }

    @Override
    public void contribute(double severity, @Nullable BodyRegion region, Host host,
                           SyndromeSink sink) {
        // The three-day course, keyed off presenting severity:
        //  day 1 (s ~ 0.2)  — a flu shell: low fever, gastric nausea, weakness
        //  day 2 (s ~ 0.5)  — collapse: weakness dominates, inflammation climbs
        //  day 3 (s -> 1.0) — neuro-erosion: aggression, confusion — the closing hour
        if (severity <= 0) {
            return;
        }
        sink.add(Syndromes.WEAKNESS, severity);
        sink.add(Syndromes.SYSTEMIC_INFLAMMATION, 0.4 * severity);
        if (severity >= 0.2) {
            sink.add(Syndromes.GASTROINTESTINAL, 0.5 * severity);
        }
        if (severity >= 0.55) {
            sink.add(Syndromes.NEUROLOGICAL, Math.min(1.0, (severity - 0.4) / 0.6));
        }
    }

    @Override
    public void markers(double severity, @Nullable BodyRegion region, Host host, MarkerSink sink) {
        if (severity <= 0) {
            return;
        }
        sink.add(Marker.LYMPHOCYTES, 0.4 + 0.5 * severity);
        sink.add(Marker.IMMUNOGLOBULIN_G, 0.3 + 0.5 * severity);
        sink.add(Marker.COMPLETE_BLOOD_COUNT, 0.2 + 0.4 * severity);
        sink.add(Marker.BASAL_FLOW, 0.3 * severity);
    }

    @Override
    public double oralBlockedSeverity() {
        return 0.85;
    }
}
