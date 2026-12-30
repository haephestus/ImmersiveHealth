package com.haephestus.immersiveHealth.sim.disease.conditions;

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
 * Cholera — the severe, dehydrating water-borne exemplar.
 *
 * <p>Water-borne is a <em>route</em>, not a cause: what makes cholera cholera is that it is a
 * bacterium, and that is what decides the treatment. The route shows up only in
 * {@link #accepts}: this disease will take from {@link Exposure.Kind#CONTAMINATED_DRINK} and will
 * not take from a wound or the air, so the same dirty water offers itself to it and not to
 * {@code WoundInfection} or {@code Influenza}.
 *
 * <p>It is systemic rather than regional — cholera does not live in your leg — so it keeps the
 * exposure's {@code null} region and presents through {@link Syndromes#GASTROINTESTINAL}, with
 * the profound fluid loss surfacing as {@link Syndromes#WEAKNESS} and, when severe, a
 * {@link Syndromes#METABOLIC_DEPRESSION} that reads as collapse. The dehydration is also what
 * gives it a marker signature distinct from a wound infection: a raised
 * {@link Marker#OSMOTIC_PRESSURE} from a concentrated blood volume on top of the ordinary
 * bacterial {@link Marker#NEUTROPHILS} response.
 */
public final class Cholera extends SeededDisease {

    public Cholera() {
        super("cholera", Cause.BACTERIAL);
    }

    @Override
    public String display() {
        return "Cholera";
    }

    @Override
    public boolean accepts(Exposure exposure) {
        return exposure.kind() == Exposure.Kind.CONTAMINATED_DRINK;
    }

    @Override
    public double seedChance(Exposure exposure) {
        // Per-exposure, and linear in how dirty the water was: a half-purified canteen is half as
        // likely to carry enough vibrio to take hold as raw open water. 0.2 at full contamination
        // is a balance number, not a clinical one; the route contract is what matters here, and it
        // lives in accepts(). Capped so even a full glass is a risk rather than a certainty.
        return Math.min(0.5, 0.2 * exposure.contamination() * exposure.magnitude());
    }

    @Override
    public int baseIncubationTicks(Exposure exposure) {
        // Half an in-game minute: the classic "came on overnight" onset compressed to a session.
        return 1200;
    }

    @Override
    public double initialSeverity(Exposure exposure) {
        return Math.min(1.0, 0.4 + 0.5 * exposure.magnitude());
    }

    @Override
    public void contribute(double severity, @Nullable BodyRegion region, Host host,
                           SyndromeSink sink) {
        sink.add(Syndromes.GASTROINTESTINAL, severity);
        sink.add(Syndromes.WEAKNESS, severity * 0.9);
        if (severity >= 0.7) {
            // Only the worst cases collapse; ramps in over the top 30% rather than snapping on.
            sink.add(Syndromes.METABOLIC_DEPRESSION, (severity - 0.7) / 0.3 * 0.5);
        }
    }

    @Override
    public void markers(double severity, @Nullable BodyRegion region, Host host, MarkerSink sink) {
        // Bacterial, so neutrophils lead. The osmotic rise is the dehydration the disease is named
        // for, and is what lets a panel tell cholera from a dirty-wound infection.
        sink.add(Marker.NEUTROPHILS, 0.3 + 0.5 * severity);
        sink.add(Marker.OSMOTIC_PRESSURE, 0.3 + 0.5 * severity);
        sink.add(Marker.COMPLETE_BLOOD_COUNT, 0.2 + 0.4 * severity);
        sink.add(Marker.IMMUNOGLOBULIN_G, 0.2 + 0.3 * severity);
    }

    @Override
    public double oralBlockedSeverity() {
        return 0.75;
    }
}
