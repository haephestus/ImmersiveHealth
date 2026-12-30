package com.haephestus.immersiveHealth.sim.disease.conditions;

import java.util.Set;
import com.haephestus.immersiveHealth.sim.disease.TreatmentClass;
import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.sim.disease.Cause;
import com.haephestus.immersiveHealth.sim.disease.Exposure;
import com.haephestus.immersiveHealth.sim.disease.Host;
import com.haephestus.immersiveHealth.sim.disease.Marker;
import com.haephestus.immersiveHealth.sim.disease.MarkerSink;
import com.haephestus.immersiveHealth.sim.disease.SeededDisease;
import com.haephestus.immersiveHealth.sim.disease.SyndromeSink;
import com.haephestus.immersiveHealth.sim.disease.Syndromes;
import org.jetbrains.annotations.Nullable;

/**
 * Bacillary dysentery — the bloody water-borne exemplar, and the contrast case to {@link Cholera}.
 *
 * <p>Same route (a {@link Exposure.Kind#CONTAMINATED_DRINK}) and same cause
 * ({@link Cause#BACTERIAL}, so the same antibiotic answer), but a different presentation: where
 * cholera drains fluid, dysentery invades the gut wall and produces
 * {@link Syndromes#HAEMORRHAGIC} bleeding alongside the shared {@link Syndromes#GASTROINTESTINAL}
 * upset. That is the point of having two water-borne diseases rather than one: the route is
 * identical and the syndrome signature is not, so a panel that reports syndromes can tell them
 * apart without the framework growing a special case.
 *
 * <p>Modelled as bacillary (bacterial) rather than amoebic (parasitic). The amoebic form belongs to
 * {@link Cause#PARASITIC} and would need a distinct subclass and treatment class; adding it now
 * would be a taxonomy shortcut that makes "dysentery" answer to two causes at once. When
 * {@code PARASITIC} gets an exemplar, an amoebic variant is the natural one.
 */
public final class Dysentery extends SeededDisease {

    public Dysentery() {
        super("dysentery", Cause.BACTERIAL);
    }

    @Override
    public String display() {
        return "Dysentery";
    }

    @Override
    public Set<TreatmentClass> treatableBy() {
        // Dysentery is bacterial, but the amoebic form (Entamoeba) is treated with metronidazole.
        // Include both ANTIBIOTIC and ANTIPARASITIC to cover both forms.
        return Set.of(TreatmentClass.ANTIBIOTIC, TreatmentClass.ANTIPARASITIC);
    }

    @Override
    public boolean accepts(Exposure exposure) {
        return exposure.kind() == Exposure.Kind.CONTAMINATED_DRINK;
    }

    @Override
    public double seedChance(Exposure exposure) {
        // Slightly more catchable than cholera: shigella needs a very small dose to take hold.
        // Per-exposure and linear in contamination, like cholera; capped below certainty.
        return Math.min(0.55, 0.25 * exposure.contamination() * exposure.magnitude());
    }

    @Override
    public int baseIncubationTicks(Exposure exposure) {
        // Shorter onset than cholera — a day or two in life, roughly a minute here.
        return 900;
    }

    @Override
    public double initialSeverity(Exposure exposure) {
        return Math.min(1.0, 0.4 + 0.5 * exposure.magnitude());
    }

    @Override
    public void contribute(double severity, @Nullable BodyRegion region, Host host,
                           SyndromeSink sink) {
        sink.add(Syndromes.GASTROINTESTINAL, severity);
        // Bloody stools appear once the infection is established, not at first onset.
        if (severity >= 0.4) {
            sink.add(Syndromes.HAEMORRHAGIC, severity * 0.6);
        }
        if (severity >= 0.5) {
            sink.add(Syndromes.WEAKNESS, severity * 0.7);
        }
    }

    @Override
    public void markers(double severity, @Nullable BodyRegion region, Host host, MarkerSink sink) {
        // Bacterial, so neutrophils lead; the blood loss shows up in the count and basal flow
        // rather than in the osmotic pressure that marks cholera's dehydration.
        sink.add(Marker.NEUTROPHILS, 0.3 + 0.6 * severity);
        sink.add(Marker.COMPLETE_BLOOD_COUNT, 0.25 + 0.5 * severity);
        sink.add(Marker.BASAL_FLOW, 0.2 * severity);
        sink.add(Marker.IMMUNOGLOBULIN_G, 0.2 + 0.4 * severity);
    }

    @Override
    public double oralBlockedSeverity() {
        return 0.75;
    }
}
