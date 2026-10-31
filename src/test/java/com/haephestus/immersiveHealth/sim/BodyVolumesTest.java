package com.haephestus.immersiveHealth.sim;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The two-compartment water model (D-051). The load-bearing property is the <em>separation</em>
 * between volume and concentration: an isotonic bleed is a volume problem and must leave osmolality
 * untouched, while water-only loss must not be confusable with it. A model that moved both signals
 * together would pass every single-axis test here and still be the single-pool model in disguise.
 */
class BodyVolumesTest {

    private static final BodyVolumes.Tuning TUNING = BodyVolumes.Tuning.defaults();

    private static BodyVolumes.State run(BodyVolumes.State state, double waterLoss, int ticks) {
        for (int i = 0; i < ticks; i++) {
            state = BodyVolumes.tick(state, waterLoss, TUNING);
        }
        return state;
    }

    // ---- the resting body -------------------------------------------------------------------

    @Test
    void aNominalBodyIsIsotonicAndUnstressed() {
        BodyVolumes.Signals s = BodyVolumes.signals(BodyVolumes.nominal());
        assertEquals(1.0, s.osmolality(), 1e-12, "healthy plasma is isotonic");
        assertEquals(0.0, s.hypovolemia(), 1e-12);
        assertEquals(0.0, s.overload(), 1e-12);
        assertEquals(1.0, s.vascularFraction(), 1e-12);
        assertEquals(1.0, s.totalFraction(), 1e-12);
    }

    // ---- haemorrhage is a volume problem, not a concentration problem ------------------------

    @Test
    void isotonicHaemorrhageDrainsTheVascularSpaceFirst() {
        BodyVolumes.State s = BodyVolumes.removeIsotonic(BodyVolumes.nominal(), 1.0);
        assertEquals(4.0, s.vascular(), 1e-12, "the wound is in the intravascular space");
        assertEquals(37.0, s.tissue(), 1e-12, "the reservoir is untouched until the blood is gone");
    }

    @Test
    void isotonicHaemorrhagePreservesOsmolalityExactly() {
        BodyVolumes.State before = BodyVolumes.nominal();
        BodyVolumes.State after = BodyVolumes.removeIsotonic(before, 1.0);
        assertEquals(BodyVolumes.osmolality(before), BodyVolumes.osmolality(after), 1e-12,
                "water and solute leave together, so an isotonic bleed cannot concentrate the body");
    }

    @Test
    void anAcuteBleedRaisesTheVolumeSignalWithoutRaisingConcentration() {
        BodyVolumes.Signals s = BodyVolumes.signals(
                BodyVolumes.removeIsotonic(BodyVolumes.nominal(), 1.0));
        assertTrue(s.hypovolemia() > 0.15, "a litre of blood is a circulating-volume deficit");
        assertEquals(BodyVolumes.NOMINAL_OSMOLALITY, s.osmolality(), 1e-12,
                "and the concentration signal must not move: this is a volume problem");
        assertEquals(0.0, s.overload(), 1e-12);
    }

    @Test
    void haemorrhagePastTheVascularSpaceDrawsOnTissue() {
        BodyVolumes.State s = BodyVolumes.removeIsotonic(BodyVolumes.nominal(), 7.0);
        assertEquals(0.0, s.vascular(), 1e-12, "the entire intravascular space is lost first");
        assertEquals(35.0, s.tissue(), 1e-12, "the remaining 2 L comes from the reservoir");
    }

    @Test
    void theBodyCannotBeDrainedBelowEmpty() {
        BodyVolumes.State s = BodyVolumes.removeIsotonic(BodyVolumes.nominal(), 1000.0);
        assertEquals(0.0, s.vascular(), 1e-12);
        assertEquals(0.0, s.tissue(), 1e-12);
        assertEquals(0.0, s.solute(), 1e-12);
        assertFalse(Double.isNaN(BodyVolumes.osmolality(s)), "an empty body reads 0, not NaN");
    }

    // ---- the body refills the vascular space from the reservoir ------------------------------

    @Test
    void theBodyRefillsTheVascularSpaceFromTissueAfterABleed() {
        BodyVolumes.State bled = BodyVolumes.removeIsotonic(BodyVolumes.nominal(), 1.0);
        BodyVolumes.State healed = run(bled, 0.0, 500);
        assertEquals(5.0, healed.vascular(), 1e-9, "the vascular space is restored to its setpoint");
        assertEquals(36.0, healed.tissue(), 1e-9, "at the reservoir's expense");
        assertEquals(41.0, healed.total(), 1e-9, "refill moves water, it does not create it");
    }

    @Test
    void refillIsRateLimitedSoAnAcuteBleedReadsAsShockFirst() {
        BodyVolumes.State bled = BodyVolumes.removeIsotonic(BodyVolumes.nominal(), 1.0);
        BodyVolumes.State oneTick = BodyVolumes.tick(bled, 0.0, TUNING);
        assertEquals(4.01, oneTick.vascular(), 1e-9,
                "one tick of refill moves only the shift rate, not the whole deficit");
        assertTrue(BodyVolumes.signals(oneTick).hypovolemia() > 0.19,
                "a wound is still an emergency a tick after it opens");
    }

    // ---- the refill is priced by the body's water status (the resuscitation rule) ------------

    @Test
    void aShortBodyRefillsPlasmaSlowly() {
        // A deep hemorrhage burn: 14 L of body water gone, tissue paid out defending.
        // That body is below the full-rate fraction, so redistribution slows with what is
        // left — resuscitation is a volume you deliver, not a switch you flip.
        BodyVolumes.State burnt = BodyVolumes.removeIsotonic(BodyVolumes.nominal(), 14.0);
        assertEquals(28.0, burnt.total(), 1e-9, "the burn this test simulates");
        BodyVolumes.State oneTick = BodyVolumes.redistribute(burnt, TUNING);
        double expected = TUNING.shiftRatePerTick() * (28.0 / BodyVolumes.NOMINAL_TOTAL
                / BodyVolumes.REFILL_FULL_RATE_FRACTION);
        assertEquals(burnt.vascular() + expected, oneTick.vascular(), 1e-9,
                "the deficit refills at the throttled rate");
        assertTrue(oneTick.vascular() - burnt.vascular() < TUNING.shiftRatePerTick(),
                "throttled refill is strictly slower than the maintained-regime refill");
    }

    @Test
    void aShortBodyStillClimbsOutOfShockEventually() {
        // Slower, never stuck: the throttle prices the speed, it does not refuse the move.
        // The body never reaches its former tissue setpoint — the water that bled out is
        // gone — but the vascular space returns to its own setpoint (if slowly), so the
        // shock ladder retreats as the player drinks, at the pace the body can afford.
        BodyVolumes.State burnt = BodyVolumes.removeIsotonic(BodyVolumes.nominal(), 14.0);
        BodyVolumes.State recovered = run(burnt, 0.0, 1500);
        assertEquals(5.0, recovered.vascular(), 1e-9, "the plasma volume is re-armed");
        assertEquals(23.0, recovered.tissue(), 1e-9, "at the reservoir's expense — it stays paid out");
        assertEquals(28.0, recovered.total(), 1e-9, "redistribution creates nothing");
    }

    @Test
    void theKneeLeavesTheMaintainedRegimeUntouched() {
        // A body sitting exactly at the fraction boundary still refills at full rate: the
        // throttle is water the body is SHORT of, not a tax on having any. The existing
        // rate-limit test (total 41) pins the same property one litre in.
        BodyVolumes.State atTheKnee = BodyVolumes.removeIsotonic(BodyVolumes.nominal(),
                BodyVolumes.NOMINAL_TOTAL * (1.0 - BodyVolumes.REFILL_FULL_RATE_FRACTION));
        BodyVolumes.State oneTick = BodyVolumes.redistribute(atTheKnee, TUNING);
        assertEquals(atTheKnee.vascular() + TUNING.shiftRatePerTick(), oneTick.vascular(), 1e-9,
                "full rate at the knee: ordinary play is not throttled");
    }

    @Test
    void redistributionConservesWaterAndSolute() {
        BodyVolumes.State before = BodyVolumes.removeIsotonic(BodyVolumes.nominal(), 1.0);
        BodyVolumes.State after = BodyVolumes.redistribute(before, TUNING);
        assertEquals(before.total(), after.total(), 1e-12, "internal shift conserves water");
        assertEquals(before.solute(), after.solute(), 1e-12, "and conserves solute");
        assertEquals(BodyVolumes.osmolality(before), BodyVolumes.osmolality(after), 1e-12,
                "so it cannot change concentration either");
    }

    @Test
    void theRecoveryDrawIsTheWaterTheReservoirGaveUp() {
        BodyVolumes.State start = BodyVolumes.nominal();
        BodyVolumes.State healed = run(BodyVolumes.removeIsotonic(start, 1.0), 0.0, 500);
        assertEquals(1.0, BodyVolumes.tissueDraw(start, healed), 1e-9,
                "the integration layer charges this draw against water, sodium and protein");
    }

    // ---- water-only loss concentrates; water-only intake dilutes -----------------------------

    @Test
    void insensibleLossWithoutSoluteConcentratesTheBody() {
        BodyVolumes.State s = BodyVolumes.loseWater(BodyVolumes.nominal(), 1.0);
        assertTrue(BodyVolumes.osmolality(s) > BodyVolumes.NOMINAL_OSMOLALITY,
                "losing water alone must raise osmolality");
        assertEquals(42.0 / 41.0, BodyVolumes.osmolality(s), 1e-12);
    }

    @Test
    void drinkingPureWaterDilutesTheBody() {
        BodyVolumes.State s = BodyVolumes.drink(BodyVolumes.nominal(), 1.0, 0.0);
        assertTrue(BodyVolumes.osmolality(s) < BodyVolumes.NOMINAL_OSMOLALITY,
                "a litre of water with no electrolytes dilutes the plasma");
    }

    @Test
    void drinkingFluidWithItsOwnElectrolytesPreservesOsmolality() {
        BodyVolumes.State s = BodyVolumes.drink(BodyVolumes.nominal(), 1.0, 1.0);
        assertEquals(BodyVolumes.NOMINAL_OSMOLALITY, BodyVolumes.osmolality(s), 1e-12,
                "an isotonic drink keeps osmolality where it was; that is the whole point of an ORS");
    }

    @Test
    void concentrationHitsHarderWhenTheReservoirIsAlreadyDepleted() {
        double onFullBody = BodyVolumes.osmolality(
                BodyVolumes.loseWater(BodyVolumes.nominal(), 1.0));
        BodyVolumes.State depleted = BodyVolumes.removeIsotonic(BodyVolumes.nominal(), 20.0);
        double onEmptyBody = BodyVolumes.osmolality(BodyVolumes.loseWater(depleted, 1.0));
        assertTrue(onEmptyBody > onFullBody,
                "the same water loss concentrates a depleted body more — there is less water to lose");
    }

    // ---- drinking: immediate relief vs a load -------------------------------------------------

    @Test
    void aFluidBolusOverloadsTheVascularSpaceBeforeItRedistributes() {
        BodyVolumes.Signals s = BodyVolumes.signals(
                BodyVolumes.drink(BodyVolumes.nominal(), 1.0, 0.0));
        assertTrue(s.overload() > 0.0, "a bolus hits the vascular space before the tissues absorb it");
        assertEquals(0.0, s.hypovolemia(), 1e-12, "overload is not shock; the signals are opposite");
    }

    @Test
    void overloadClearsAsTheExcessLeavesTheVascularSpace() {
        BodyVolumes.State loaded = BodyVolumes.drink(BodyVolumes.nominal(), 1.0, 0.0);
        BodyVolumes.State later = run(loaded, 0.0, 200);
        assertTrue(BodyVolumes.signals(later).overload() == 0.0,
                "redistribution and diuresis must return the vascular space to normal");
        assertTrue(later.vascular() <= BodyVolumes.VASCULAR_CAPACITY + 1e-9);
    }

    @Test
    void diluteDiuresisReturnsAWaterLoadToIsotonic() {
        BodyVolumes.State loaded = BodyVolumes.drink(BodyVolumes.nominal(), 2.0, 0.0);
        assertTrue(BodyVolumes.osmolality(loaded) < BodyVolumes.NOMINAL_OSMOLALITY);
        BodyVolumes.State settled = run(loaded, 0.0, 5000);
        assertEquals(BodyVolumes.NOMINAL_OSMOLALITY, BodyVolumes.osmolality(settled), 1e-3,
                "the kidney excretes the surplus water until the body is isotonic again");
        assertEquals(1.0, BodyVolumes.signals(settled).totalFraction(), 0.01,
                "and the water load does not become permanent volume");
    }

    // ---- the reservoir drains first, plasma is defended --------------------------------------

    @Test
    void chronicWaterLossDrainsTheReservoirWhileTheVascularSpaceHolds() {
        // Over a modest loss rate the body compensates: vascular volume is defended at its setpoint
        // and the tissue reservoir pays. This is the "reservoir drains first" behaviour the design
        // asks for, and it is why dehydration and haemorrhage read differently.
        BodyVolumes.State s = run(BodyVolumes.nominal(), 0.005, 300);
        assertEquals(5.0, s.vascular(), 1e-6, "the vascular space is defended while water remains");
        assertTrue(s.tissue() < BodyVolumes.TISSUE_SETPOINT, "the reservoir is what drains");
        assertTrue(BodyVolumes.osmolality(s) > BodyVolumes.NOMINAL_OSMOLALITY,
                "and the concentration signal rises as the reservoir empties");
    }

    // ---- guards -------------------------------------------------------------------------------

    @Test
    void noOperationEverProducesANegativeOrNaNCompartment() {
        BodyVolumes.State s = BodyVolumes.removeIsotonic(BodyVolumes.nominal(), 1000.0);
        s = BodyVolumes.loseWater(s, 1000.0);
        s = BodyVolumes.drink(s, 1000.0, 0.0);
        s = run(s, 0.005, 1000);
        assertTrue(s.vascular() >= 0.0 && s.tissue() >= 0.0 && s.solute() >= 0.0);
        assertFalse(Double.isNaN(BodyVolumes.osmolality(s)));
    }

    @Test
    void stateRejectsNegativeCompartments() {
        assertThrows(IllegalArgumentException.class, () -> new BodyVolumes.State(-1.0, 37.0, 42.0));
        assertThrows(IllegalArgumentException.class, () -> new BodyVolumes.State(5.0, -1.0, 42.0));
        assertThrows(IllegalArgumentException.class, () -> new BodyVolumes.State(5.0, 37.0, -1.0));
    }

    @Test
    void tuningRejectsNonsenseRates() {
        assertThrows(IllegalArgumentException.class, () -> new BodyVolumes.Tuning(0.0, 0.003));
        assertThrows(IllegalArgumentException.class, () -> new BodyVolumes.Tuning(0.01, 0.0));
        assertThrows(IllegalArgumentException.class, () -> new BodyVolumes.Tuning(-0.01, 0.003));
        assertThrows(IllegalArgumentException.class, () -> new BodyVolumes.Tuning(0.01, -0.003));
    }
}
