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
 * A body short of dietary fat and the essential fatty acids: a failing skin barrier and disturbed
 * hormones (D-062 amendment).
 *
 * <p>Essential fatty acids are structural — they build the lipid bilayer and are the substrate for
 * hormone synthesis — so a shortage shows first in the tissues that depend on them: skin that no
 * longer holds water, and an endocrine axis without its raw material. It presents as
 * {@link Syndromes#DERMATOLOGICAL} (dry, inflamed skin and impaired wound healing) and
 * {@link Syndromes#ENDOCRINE} (hormonal and mood disturbance). These were the two presentations
 * with no causing disease; a fat-starved body is their first honest cause.
 *
 * <p><b>The deficiency band sits above terminal starvation, not at it.</b> The fat reserve is the
 * long-term store, so the onset is the lowest of the macro onsets and leaves the reserve at a
 * floor before {@code Starvation} takes over: symptoms appear, then the lethal phase, in that
 * order. This is why fat depletion gets a graded presentation rather than only the terminal path
 * the first pass assumed — the reserve runs low before it runs out.
 *
 * <p>The fat-soluble vitamin knock-on (vitamin A at night, D at the bone, E at the membrane) is not
 * a fourth presentation. A dietary-fat shortage slows the absorption of those vitamins, which then
 * surface through their own existing diseases once D-063's absorption gate is in place — the same
 * "one cause, read by the consumer that already owns it" rule the other macros follow.
 */
public final class FatDeficiency extends DeficiencyDisease {

    public FatDeficiency() {
        super("fat_deficiency");
    }

    @Override
    public String display() {
        return "Fat deficiency";
    }

    @Override
    public double severityFrom(Host host) {
        return host.fatDeficiency();
    }

    @Override
    public void contribute(double severity, @Nullable BodyRegion region, Host host,
                           SyndromeSink sink) {
        sink.add(Syndromes.DERMATOLOGICAL, severity);
        sink.add(Syndromes.ENDOCRINE, severity);
    }

    @Override
    public void markers(double severity, @Nullable BodyRegion region, Host host, MarkerSink sink) {
        // The endocrine half has a real readout; the epidermal half has no blood marker.
        sink.add(Marker.HORMONES, 0.4 * severity);
    }
}
