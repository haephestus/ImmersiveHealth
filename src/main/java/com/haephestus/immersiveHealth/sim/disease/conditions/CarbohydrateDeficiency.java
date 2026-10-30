package com.haephestus.immersiveHealth.sim.disease.conditions;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.sim.disease.DeficiencyDisease;
import com.haephestus.immersiveHealth.sim.disease.Host;
import com.haephestus.immersiveHealth.sim.disease.Marker;
import com.haephestus.immersiveHealth.sim.disease.MarkerSink;
import com.haephestus.immersiveHealth.sim.disease.SyndromeSink;
import com.haephestus.immersiveHealth.sim.disease.Syndromes;
import org.jetbrains.annotations.Nullable;

/**
 * A body out of glycogen: sluggish and short of energy. The other macro half of malnutrition
 * (D-062), and the migration of the retired {@code Nutrition.isCarbohydrateDepleted} predicate.
 *
 * <p>It presents as {@link Syndromes#METABOLIC_DEPRESSION} — the running-down-of-the-engine reading
 * the framework already uses for beriberi, so a body short of fuel and a body out of thiamin
 * compose through the same syndrome and are summed once by the ledger. The other half of "reduced
 * energy" is <em>not</em> here: it is an input to {@code KinesisModifiers}, which reads the same
 * {@link Host#carbohydrateDepletion} so a depleted body spends more stamina per stride. That is why
 * this disease is not the whole of the "energy" symptom — the kinesis economy is the rest.
 */
public final class CarbohydrateDeficiency extends DeficiencyDisease {

    public CarbohydrateDeficiency() {
        super("carbohydrate_deficiency");
    }

    @Override
    public String display() {
        return "Carbohydrate depletion";
    }

    @Override
    public double severityFrom(Host host) {
        return host.carbohydrateDepletion();
    }

    @Override
    public void contribute(double severity, @Nullable BodyRegion region, Host host,
                           SyndromeSink sink) {
        sink.add(Syndromes.METABOLIC_DEPRESSION, severity);
    }

    @Override
    public void markers(double severity, @Nullable BodyRegion region, Host host, MarkerSink sink) {
        sink.add(Marker.BASAL_FLOW, 0.15 * severity);
    }
}
