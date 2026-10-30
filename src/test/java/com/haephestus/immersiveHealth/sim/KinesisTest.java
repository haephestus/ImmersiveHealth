package com.haephestus.immersiveHealth.sim;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The pure two-fuel model. These assertions are about the two properties that make the split worth
 * having at all: the <em>speed readout</em> must distinguish the fuels (or there is only one tank),
 * and the <em>drain rule</em> must have exactly one answer (or the three historical copies drift
 * apart again).
 */
class KinesisTest {

    private static final double EPS = 1.0E-9;

    // ---- which fuel carries the body --------------------------------------------------------

    @Test
    @DisplayName("stamina takes priority while any remains, regardless of endurance")
    void staminaDominatesWhilePresent() {
        assertEquals(Kinesis.Fuel.ANAEROBIC, Kinesis.fuelOf(1.0, 100.0));
        assertEquals(Kinesis.Fuel.ANAEROBIC, Kinesis.fuelOf(100.0, 0.0));
        assertEquals(Kinesis.Fuel.ANAEROBIC, Kinesis.fuelOf(0.001, 0.0));
    }

    @Test
    @DisplayName("with stamina dry, any endurance is aerobic and none is depleted")
    void staminaEmptyFallsToEnduranceThenFloor() {
        assertEquals(Kinesis.Fuel.AEROBIC, Kinesis.fuelOf(0.0, 0.001));
        assertEquals(Kinesis.Fuel.DEPLETED, Kinesis.fuelOf(0.0, 0.0));
    }

    // ---- the speed readout ------------------------------------------------------------------

    @Test
    @DisplayName("anaerobic is full sprint at any conditioning")
    void sprintDoesNotReadConditioning() {
        assertEquals(Kinesis.SPRINT_SPEED, Kinesis.speedMultiplier(Kinesis.Fuel.ANAEROBIC, 0.0), EPS);
        assertEquals(Kinesis.SPRINT_SPEED, Kinesis.speedMultiplier(Kinesis.Fuel.ANAEROBIC, 1.0), EPS);
    }

    @Test
    @DisplayName("the aerobic ceiling ramps from unfit jog to elite jog")
    void aerobicCeilingScalesWithConditioning() {
        assertEquals(Kinesis.UNFIT_JOG_SPEED, Kinesis.speedMultiplier(Kinesis.Fuel.AEROBIC, 0.0), EPS);
        assertEquals(Kinesis.ELITE_JOG_SPEED, Kinesis.speedMultiplier(Kinesis.Fuel.AEROBIC, 1.0), EPS);
        assertEquals((Kinesis.UNFIT_JOG_SPEED + Kinesis.ELITE_JOG_SPEED) / 2.0,
                Kinesis.speedMultiplier(Kinesis.Fuel.AEROBIC, 0.5), EPS);
    }

    @Test
    @DisplayName("conditioning outside 0..1 clamps rather than extrapolating")
    void speedClampsConditioning() {
        assertEquals(Kinesis.UNFIT_JOG_SPEED, Kinesis.speedMultiplier(Kinesis.Fuel.AEROBIC, -5.0), EPS);
        assertEquals(Kinesis.ELITE_JOG_SPEED, Kinesis.speedMultiplier(Kinesis.Fuel.AEROBIC, 5.0), EPS);
    }

    @Test
    @DisplayName("the jog is a jog: the aerobic ceiling never reaches sprint, even at elite")
    void aerobicCeilingStaysBelowSprint() {
        for (double c = 0.0; c <= 1.0; c += 0.05) {
            assertTrue(Kinesis.speedMultiplier(Kinesis.Fuel.AEROBIC, c) < Kinesis.SPRINT_SPEED,
                    "aerobic speed must stay under full sprint at conditioning " + c);
        }
    }

    @Test
    @DisplayName("the speed ladder is ordered: sprint > jog > depleted")
    void speedLadderIsOrdered() {
        double sprint = Kinesis.speedMultiplier(Kinesis.Fuel.ANAEROBIC, 0.0);
        double jog = Kinesis.speedMultiplier(Kinesis.Fuel.AEROBIC, 1.0);
        double floor = Kinesis.speedMultiplier(Kinesis.Fuel.DEPLETED, 1.0);
        assertTrue(sprint > jog, "sprint must beat the best jog");
        assertTrue(jog > floor, "any jog must beat exhaustion");
    }

    // ---- drain efficiency (conditioning) -----------------------------------------------------

    @Test
    @DisplayName("an untrained body's stride is exactly baseline, not penalised")
    void drainEfficiencyIsBaselineUntrained() {
        assertEquals(1.0, Kinesis.drainEfficiency(0.0, 0.4), EPS);
    }

    @Test
    @DisplayName("a fully trained body spends 1 - gain per stride, and no less")
    void drainEfficiencyReachesTheEliteEndpoint() {
        assertEquals(0.6, Kinesis.drainEfficiency(1.0, 0.4), EPS);
    }

    @Test
    @DisplayName("drain efficiency falls monotonically with conditioning and clamps outside 0..1")
    void drainEfficiencyIsMonotoneAndClamped() {
        assertEquals(1.0, Kinesis.drainEfficiency(-5.0, 0.4), EPS, "below 0 must read as untrained");
        assertEquals(0.6, Kinesis.drainEfficiency(5.0, 0.4), EPS, "above 1 must read as trained");

        double previous = Kinesis.drainEfficiency(0.0, 0.4);
        for (double c = 0.05; c <= 1.0; c += 0.05) {
            double current = Kinesis.drainEfficiency(c, 0.4);
            assertTrue(current <= previous + EPS, "efficiency must never rise with conditioning");
            previous = current;
        }
    }

    @Test
    @DisplayName("a zero or negative gain leaves the stride untouched")
    void drainEfficiencyWithNoGainIsIdentity() {
        assertEquals(1.0, Kinesis.drainEfficiency(1.0, 0.0), EPS);
        assertEquals(1.0, Kinesis.drainEfficiency(1.0, -0.5), EPS);
    }

    // ---- endurance duration -----------------------------------------------------------------

    @Test
    @DisplayName("endurance duration ramps between the unfit and elite endpoints")
    void enduranceDurationRamps() {
        assertEquals(600.0, Kinesis.enduranceSeconds(0.0, 600.0, 24_000.0, 24_000.0), EPS);
        assertEquals(24_000.0, Kinesis.enduranceSeconds(1.0, 600.0, 24_000.0, 24_000.0), EPS);
        assertEquals(12_300.0, Kinesis.enduranceSeconds(0.5, 600.0, 24_000.0, 24_000.0), EPS);
    }

    @Test
    @DisplayName("the hard cap binds even when a caller sets elite above it")
    void enduranceCapIsAbsolute() {
        // The cap is not decorative: it is what stops a badly-tuned elite endpoint from letting a
        // fully trained body jog forever. Fitness moves the body between endpoints, never past it.
        assertEquals(5_000.0, Kinesis.enduranceSeconds(1.0, 600.0, 24_000.0, 5_000.0), EPS);
        assertEquals(5_000.0, Kinesis.enduranceSeconds(0.9, 600.0, 24_000.0, 5_000.0), EPS);
    }

    @Test
    @DisplayName("dominant conditioning still yields to the cap, and the ramp stays monotonic")
    void enduranceIsMonotonicInConditioning() {
        double previous = -1.0;
        for (double c = 0.0; c <= 1.0; c += 0.05) {
            double seconds = Kinesis.enduranceSeconds(c, 600.0, 24_000.0, 24_000.0);
            assertTrue(seconds >= previous, "duration must not fall as conditioning rises");
            previous = seconds;
        }
    }

    @Test
    @DisplayName("negative endurance endpoints are rejected")
    void enduranceRejectsNegativeEndpoints() {
        assertThrows(IllegalArgumentException.class,
                () -> Kinesis.enduranceSeconds(0.5, -1.0, 100.0, 100.0));
        assertThrows(IllegalArgumentException.class,
                () -> Kinesis.enduranceSeconds(0.5, 0.0, -1.0, 100.0));
        assertThrows(IllegalArgumentException.class,
                () -> Kinesis.enduranceSeconds(0.5, 0.0, 100.0, -1.0));
    }

    // ---- the one drain rule -----------------------------------------------------------------

    @Test
    @DisplayName("a cost covered by stamina never touches endurance")
    void spendWithinStaminaLeavesEnduranceAlone() {
        Kinesis.Levels after = Kinesis.spend(new Kinesis.Levels(50.0, 80.0), 20.0, 0.4);
        assertEquals(30.0, after.stamina(), EPS);
        assertEquals(80.0, after.endurance(), EPS);
    }

    @Test
    @DisplayName("overflow is charged to endurance by the ratio, matching the shipped intent")
    void spendOverflowAppliesTheRatio() {
        // amount 50 against 20 stamina -> 30 overflow; ratio 0.4 -> 12 endurance.
        Kinesis.Levels after = Kinesis.spend(new Kinesis.Levels(20.0, 80.0), 50.0, 0.4);
        assertEquals(0.0, after.stamina(), EPS);
        assertEquals(68.0, after.endurance(), EPS);
    }

    @Test
    @DisplayName("ratio 1.0 charges the whole overflow")
    void spendFullRatio() {
        Kinesis.Levels after = Kinesis.spend(new Kinesis.Levels(20.0, 80.0), 50.0, 1.0);
        assertEquals(0.0, after.stamina(), EPS);
        assertEquals(50.0, after.endurance(), EPS);
    }

    @Test
    @DisplayName("endurance floors at zero rather than going negative")
    void spendNeverGoesNegative() {
        Kinesis.Levels after = Kinesis.spend(new Kinesis.Levels(0.0, 10.0), 100.0, 1.0);
        assertEquals(0.0, after.stamina(), EPS);
        assertEquals(0.0, after.endurance(), EPS);
    }

    @Test
    @DisplayName("a non-positive cost is a no-op")
    void spendNonPositiveCostIsIdentity() {
        Kinesis.Levels before = new Kinesis.Levels(50.0, 50.0);
        assertEquals(before, Kinesis.spend(before, 0.0, 0.4));
        assertEquals(before, Kinesis.spend(before, -5.0, 0.4));
    }

    @Test
    @DisplayName("draining stamina to exactly zero still pays no overflow")
    void spendExactStaminaLeavesEnduranceAlone() {
        Kinesis.Levels after = Kinesis.spend(new Kinesis.Levels(20.0, 80.0), 20.0, 0.4);
        assertEquals(0.0, after.stamina(), EPS);
        assertEquals(80.0, after.endurance(), EPS);
    }

    // ---- additive recovery ------------------------------------------------------------------

    @Test
    @DisplayName("recovery sums contributions rather than gating on the largest")
    void recoveryIsAdditive() {
        // Stamina recovers from rest + water + glucose; endurance from rest + eating + sleeping.
        // The caller sums; no input is allowed to be a blocker.
        Kinesis.Levels after = Kinesis.recover(new Kinesis.Levels(10.0, 10.0), 3.0 + 2.0 + 1.0,
                4.0 + 2.0 + 1.0, 100.0, 100.0);
        assertEquals(16.0, after.stamina(), EPS);
        assertEquals(17.0, after.endurance(), EPS);
    }

    @Test
    @DisplayName("recovery clamps at the caps")
    void recoveryClampsAtCaps() {
        Kinesis.Levels after = Kinesis.recover(new Kinesis.Levels(99.0, 99.0), 10.0, 10.0, 100.0, 100.0);
        assertEquals(100.0, after.stamina(), EPS);
        assertEquals(100.0, after.endurance(), EPS);
    }

    @Test
    @DisplayName("a negative recovery term cannot spend fuel")
    void recoveryIgnoresNegativeDeltas() {
        Kinesis.Levels after = Kinesis.recover(new Kinesis.Levels(50.0, 50.0), -5.0, -5.0, 100.0, 100.0);
        assertEquals(50.0, after.stamina(), EPS);
        assertEquals(50.0, after.endurance(), EPS);
    }

    // ---- the value object -------------------------------------------------------------------

    @Test
    @DisplayName("levels reject negatives")
    void levelsRejectNegatives() {
        assertThrows(IllegalArgumentException.class, () -> new Kinesis.Levels(-1.0, 0.0));
        assertThrows(IllegalArgumentException.class, () -> new Kinesis.Levels(0.0, -1.0));
    }

    @Test
    @DisplayName("levels report their own fuel")
    void levelsExposeFuel() {
        assertEquals(Kinesis.Fuel.ANAEROBIC, new Kinesis.Levels(1.0, 1.0).fuel());
        assertEquals(Kinesis.Fuel.AEROBIC, new Kinesis.Levels(0.0, 1.0).fuel());
        assertEquals(Kinesis.Fuel.DEPLETED, new Kinesis.Levels(0.0, 0.0).fuel());
    }
}
