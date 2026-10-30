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
 * A protein-starved body: weak and slow to heal. The macro half of malnutrition (D-062), and the
 * migration of the retired {@code Nutrition.isProteinDeficient} predicate into an acting disease.
 *
 * <p>It presents as {@link Syndromes#WEAKNESS} — a body without the protein to maintain tissue
 * fights and lifts weakly. The impaired healing the predicate also stood for is <em>not</em> a
 * second presentation: it is the existing protein gate on {@code TissueRepair}, which spends the
 * same pool to rebuild tissue. One cause, one action, read by two consumers, exactly as D-062
 * requires — a debuff for the felt weakness and a resource gate for the repair.
 *
 * <p>Severity comes from the protein store every tick ({@link Host#proteinDeficiency}), so this is
 * a {@link DeficiencyDisease} like anaemia and beriberi, not a caught disease: it joins the one
 * applier and the one ledger, and a full store grades it to zero with no state to clear.
 */
public final class ProteinDeficiency extends DeficiencyDisease {

    public ProteinDeficiency() {
        super("protein_deficiency");
    }

    @Override
    public String display() {
        return "Protein deficiency";
    }

    @Override
    public double severityFrom(Host host) {
        return host.proteinDeficiency();
    }

    @Override
    public void contribute(double severity, @Nullable BodyRegion region, Host host,
                           SyndromeSink sink) {
        sink.add(Syndromes.WEAKNESS, severity);
    }

    @Override
    public void markers(double severity, @Nullable BodyRegion region, Host host, MarkerSink sink) {
        // A wasting body's non-specific index; there is no albumin marker to raise honestly.
        sink.add(Marker.COMPLETE_BLOOD_COUNT, 0.3 * severity);
    }
}
