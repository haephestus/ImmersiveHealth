package com.haephestus.immersiveHealth.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Injury;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The radiation gauge tier (D-033): how absorbed dose and committed damage light the four-segment
 * alienation bar.
 *
 * <p>The properties that matter are the anchors: a dose inside the tolerance lights nothing, the
 * gauge lights one segment per threshold of burden, pending dose counts before it has committed,
 * and the reading never exceeds the four lights the instrument has.
 */
class RadiationExposureTest {

    private static final double T = RadiationExposure.EFFECT_THRESHOLD;

    /** gaugeTierFor is pure arithmetic — tested directly without needing an Injury fixture. */
    @Test
    @DisplayName("a dose inside the tolerance has no deterministic effect and lights nothing")
    void subThresholdIsInvisible() {
        assertEquals(0, RadiationExposure.gaugeTierFor(0));
        assertEquals(0, RadiationExposure.gaugeTierFor(T - 0.01));
        assertEquals(0, RadiationExposure.gaugeTierFor(-5));
    }

    @Test
    @DisplayName("one threshold's worth of burden lights one segment")
    void tiersAreMultiplesOfTheThreshold() {
        assertEquals(1, RadiationExposure.gaugeTierFor(T));
        assertEquals(1, RadiationExposure.gaugeTierFor(T * 1.99));
        assertEquals(2, RadiationExposure.gaugeTierFor(T * 2));
        assertEquals(3, RadiationExposure.gaugeTierFor(T * 3.5));
    }

    @Test
    @DisplayName("the tier is capped at the gauge's four segments, however irradiated the body")
    void tierIsCapped() {
        assertEquals(4, RadiationExposure.MAX_GAUGE_TIER);
        assertEquals(RadiationExposure.MAX_GAUGE_TIER, RadiationExposure.gaugeTierFor(1000.0));
    }

    /** gaugeTier with an Injury fixture. */
    @Test
    @DisplayName("a body with dose exactly at the threshold lights nothing (by design)")
    void thresholdDoseIsInvisible() {
        // Dose at the threshold is excluded via effectiveDose; a body that has absorbed exactly
        // one threshold shows no alienation until the dose exceeds it.
        Injury injury = new Injury();
        // The body starts at full health; dose accumulates but does not light the gauge until
        // it exceeds the threshold.
        injury.addAbsorbedDose(T);
        assertEquals(0, RadiationExposure.gaugeTier(injury),
                "dose at the threshold has no deterministic effect");
    }

    @Test
    @DisplayName("pending dose above the threshold lights the gauge before any damage commits")
    void pendingDoseLightsGauge() {
        Injury injury = new Injury();
        // Set health to 0 so addRadiationDamage can add committed damage, then add pending dose.
        // Without setting health first, addRadiationDamage with full health has room=0 and adds nothing.
        injury.get(BodyRegion.CHEST).setHealth(0f);
        injury.addAbsorbedDose(T * 2);
        // effectiveDose(2T) = 2T - T = T -> one segment. There's no committed damage yet.
        assertEquals(1, RadiationExposure.gaugeTier(injury),
                "pending dose above the threshold lights one segment");
    }

    @Test
    @DisplayName("committed damage and pending dose both count toward the burden")
    void burdenIsDamagePlusDose() {
        Injury injury = new Injury();
        // Body starts at full health; set health to 0 so radiation damage can accumulate.
        injury.get(BodyRegion.CHEST).setHealth(0f);
        injury.get(BodyRegion.CHEST).addRadiationDamage((float) T);
        // totalRadiationDamage() = 4.0; effectiveDose(0) = 0; burden = 4 → one segment.
        assertEquals(1, RadiationExposure.gaugeTier(injury),
                "committed damage alone lights one segment");
        // Now add pending dose.
        injury.addAbsorbedDose(T * 2);
        // effectiveDose(2T) = T; burden = 4 + T = one full segment + one partial → should still be one
        // if T = 4.0: 4 + (8-4) = 8 → floor(8/4) = 2? Wait, 4 (damage) + effectiveDose(8) = 4 + 4 = 8 → tier 2.
        // So after adding 2T absorbed dose, tier should become 2.
        assertEquals(2, RadiationExposure.gaugeTier(injury),
                "pending effective dose adds a segment");
    }
}