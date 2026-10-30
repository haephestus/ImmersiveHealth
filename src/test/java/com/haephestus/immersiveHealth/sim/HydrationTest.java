package com.haephestus.immersiveHealth.sim;

import com.haephestus.immersiveHealth.capabilities.Thirst;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The thirst drive and symptom ladder over the compartment model (D-051).
 *
 * <p>These assertions are about the <em>drive</em>, not the compartments themselves — the
 * compartment maths lives in {@link BodyVolumesTest}. The load-bearing property here is that the
 * drive reads two independent things: total-body-water deficit (slow, osmotic) and hypovolemia
 * (fast, mechanical). The old two-pool model could only see the first, so a wound could not make a
 * well-hydrated body thirsty. Rest still moves nothing; only drinking refills the body.
 */
class HydrationTest {

    private static final double BASE_DRAIN = 0.0025;
    private static final BodyVolumes.Tuning TUNING = BodyVolumes.Tuning.defaults();

    private static Thirst full() {
        return new Thirst(); // nominal: vascular 5, tissue 37, solute 42
    }

    /** A body at explicit compartment volumes. */
    private static Thirst at(double vascular, double tissue, double solute) {
        Thirst t = new Thirst();
        t.setState(new BodyVolumes.State(vascular, tissue, solute));
        return t;
    }

    private static Thirst run(Thirst t, Hydration.Activity activity, int ticks) {
        return run(t, activity, ticks, BASE_DRAIN);
    }

    /** Runs {@code ticks} ticks with an explicit drain. Pass 0 to freeze the body's water. */
    private static Thirst run(Thirst t, Hydration.Activity activity, int ticks,
                              double drainPerTick) {
        for (int i = 0; i < ticks; i++) {
            Hydration.tick(t, activity, drainPerTick, TUNING);
        }
        return t;
    }

    /** The drive a body at these volumes would express. */
    private static double drive(double vascular, double tissue, double solute) {
        return Hydration.driveFraction(
                BodyVolumes.signals(new BodyVolumes.State(vascular, tissue, solute)));
    }

    // ---- rest moves nothing -----------------------------------------------------------------

    @Test
    void restNeverRefillsTheBody() {
        // The D-050 headline, carried forward: the old model's drive relaxed downward at rest, so
        // standing still cured thirst without drinking. Water is a physical store; only drinking
        // fills it. Redistribution may move water between compartments at rest, but the total is
        // conserved.
        Thirst t = at(5.0, 16.0, 21.0);
        run(t, Hydration.Activity.RESTING, 20 * 60 * 20, 0);
        assertEquals(21.0, t.getTotalWater(), 1e-9,
                "rest must not create body water; only drinking does");
    }

    // ---- homeostatic loss -------------------------------------------------------------------

    @Test
    void theBodyDefendsItselfAsItEmpties() {
        double drainFull = Hydration.hydrationDrain(1.0, Hydration.Activity.SPRINTING, BASE_DRAIN);
        double drainHalf = Hydration.hydrationDrain(0.5, Hydration.Activity.SPRINTING, BASE_DRAIN);
        double drainEmpty = Hydration.hydrationDrain(0.0, Hydration.Activity.SPRINTING, BASE_DRAIN);
        assertTrue(drainHalf < drainFull,
                "a drier body loses less (ADH), so drain must fall with the fraction");
        assertTrue(drainEmpty < drainHalf, "the loss must keep slowing as the body empties");
        // NOT zero: the slowdown is floored, so an empty body still loses water. Zero here is the
        // defect that made the deficit asymptotic and stalled the bar.
        assertEquals(Hydration.HOMEOSTASIS_FLOOR * Hydration.Activity.SPRINTING.multiplier * BASE_DRAIN,
                drainEmpty, 1e-12,
                "an empty body drains at the floor, not at zero");
    }

    @Test
    void theBodyEmptiesInFiniteTimeDespiteHomeostasis() {
        // The regression guard for the asymptote. With an un-floored homeostatic term the deficit
        // approaches 1.0 and never arrives, so the worst tiers and an empty bar were unreachable.
        // The run length crosses empty with margin at the shipped floor (~69k ticks at rest).
        Thirst t = full();
        run(t, Hydration.Activity.RESTING, 120_000, BASE_DRAIN);
        assertEquals(0.0, t.getHydrationFraction(), 1e-6,
                "the body must actually reach empty, not asymptote toward it");
    }

    @Test
    void activityCostsMoreThanResting() {
        assertTrue(Hydration.hydrationDrain(1.0, Hydration.Activity.PARKOUR, BASE_DRAIN)
                        > Hydration.hydrationDrain(1.0, Hydration.Activity.SPRINTING, BASE_DRAIN),
                "parkour should out-cost a plain sprint");
        assertTrue(Hydration.hydrationDrain(1.0, Hydration.Activity.SPRINTING, BASE_DRAIN)
                        > Hydration.hydrationDrain(1.0, Hydration.Activity.RESTING, BASE_DRAIN),
                "moving should cost more than standing still");
    }

    @Test
    void theDesignsNamedActivitiesAreAllMoreExpensiveThanWalking() {
        for (Hydration.Activity a : new Hydration.Activity[]{
                Hydration.Activity.JUMPING, Hydration.Activity.SPRINTING,
                Hydration.Activity.FIGHTING, Hydration.Activity.PARKOUR}) {
            assertTrue(a.multiplier > Hydration.Activity.WALKING.multiplier,
                    a + " should cost more than a walk");
        }
    }

    @Test
    void activityClassificationPrefersTheMostSpecificReading() {
        assertEquals(Hydration.Activity.FIGHTING,
                Hydration.Activity.of(true, true, true, true));
        assertEquals(Hydration.Activity.PARKOUR,
                Hydration.Activity.of(false, true, true, true));
        assertEquals(Hydration.Activity.SPRINTING,
                Hydration.Activity.of(false, false, true, true));
        assertEquals(Hydration.Activity.WALKING,
                Hydration.Activity.of(false, false, false, true));
        assertEquals(Hydration.Activity.RESTING,
                Hydration.Activity.of(false, false, false, false));
    }

    // ---- units ------------------------------------------------------------------------------

    @Test
    void aFullLegacyBarIsTheNominalBodyInLitres() {
        assertEquals(BodyVolumes.NOMINAL_TOTAL, Hydration.unitsToLitres(100.0), 1e-9,
                "100 legacy units must map to the nominal 42 L, not to 100 of anything");
        assertEquals(3.36, Hydration.unitsToLitres(8.0), 1e-9);
    }

    // ---- the drive and symptoms -------------------------------------------------------------

    @Test
    void theDriveRisesWithTheDeficit() {
        assertTrue(drive(5.0, 37.0, 42.0) < drive(2.5, 18.5, 21.0));
        assertTrue(drive(2.5, 18.5, 21.0) < drive(0.0, 0.0, 0.0));
    }

    @Test
    void aWellHydratedBodyHasNoDrive() {
        assertEquals(0.0, drive(5.0, 37.0, 42.0), 1e-9);
        assertEquals(Hydration.Symptom.NONE, Hydration.symptomOf(drive(5.0, 37.0, 42.0)));
    }

    @Test
    void hypovolemiaDrivesTheSymptomAtNormalTotalWater() {
        // The property the two-pool model could not express: total body water is exactly nominal,
        // but the vascular space is half empty. A wound must read as thirst even though the body is
        // not "dehydrated".
        BodyVolumes.State wounded = new BodyVolumes.State(2.5, 39.5, 42.0);
        assertEquals(42.0, wounded.total(), 1e-9, "total water is nominal");
        assertEquals(0.5, Hydration.driveFraction(BodyVolumes.signals(wounded)), 1e-9);
    }

    @Test
    void anIsotonicBleedRaisesTheDriveWithoutChangingOsmolality() {
        BodyVolumes.State before = BodyVolumes.nominal();
        BodyVolumes.State after = BodyVolumes.removeIsotonic(before, 2.0);
        assertTrue(Hydration.driveFraction(BodyVolumes.signals(after)) > 0.0,
                "an acute bleed must be felt immediately");
        assertEquals(BodyVolumes.NOMINAL_OSMOLALITY, BodyVolumes.osmolality(after), 1e-9,
                "an isotonic bleed is a pure volume problem: concentration is untouched");
    }

    @Test
    void drinkingEasesTheDriveAndRaisesTotalWater() {
        Thirst t = at(4.0, 20.0, 24.0);
        double before = Hydration.driveFraction(t.signals());
        double waterBefore = t.getTotalWater();
        Hydration.drink(t, 20.0); // legacy units; ~8.4 L
        assertTrue(t.getTotalWater() > waterBefore, "a drink adds water to the body");
        assertTrue(Hydration.driveFraction(t.signals()) < before,
                "and eases the drive, because intake lands in the vascular space first");
    }

    @Test
    void overloadDoesNotProduceANegativeDrive() {
        // Drinking past nominal cannot make the body "less than not thirsty": the surplus is
        // reported as a separate overload signal, not as a negative drive.
        assertEquals(0.0, drive(6.0, 39.0, 45.0), 1e-9);
    }

    @Test
    void theLadderIsMonotonicInTheDrive() {
        Hydration.Symptom previous = Hydration.Symptom.NONE;
        for (double d = 0.0; d <= 1.0; d += 0.01) {
            Hydration.Symptom current = Hydration.symptomOf(d);
            assertTrue(current.ordinal() >= previous.ordinal(),
                    "symptoms must never improve as the drive rises (drive " + d + ")");
            previous = current;
        }
    }

    @Test
    void theLadderKeepsEveryTierReachableOnItsOwnBand() {
        // Regression guard for a real collision: symptomOf evaluates most-severe-first, so a tier
        // whose threshold sits at or below a milder one is unreachable dead code. Each tier must own
        // a distinct, ordered band of the drive. The bar is 1 - drive, so DIZZY at drive 0.85 is the
        // bar at 15% remaining.
        assertEquals(Hydration.Symptom.NONE, Hydration.symptomOf(0.149));
        assertEquals(Hydration.Symptom.DRY_THROAT, Hydration.symptomOf(0.15));
        assertEquals(Hydration.Symptom.DRY_THROAT, Hydration.symptomOf(0.299));
        assertEquals(Hydration.Symptom.DRY_THROAT, Hydration.symptomOf(0.849));
        assertEquals(Hydration.Symptom.DIZZY, Hydration.symptomOf(0.85));
        assertEquals(Hydration.Symptom.DIZZY, Hydration.symptomOf(0.949));
        assertEquals(Hydration.Symptom.EXHAUSTED, Hydration.symptomOf(0.95));
    }

    // ---- the tick ---------------------------------------------------------------------------

    @Test
    void aDrainedPlayerReportsTheWorstSymptom() {
        Thirst t = at(0.0, 0.0, 0.0);
        assertEquals(Hydration.Symptom.EXHAUSTED,
                Hydration.tick(t, Hydration.Activity.RESTING, 0, TUNING));
    }

    @Test
    void compartmentsRespectTheirBoundsAcrossALongRun() {
        Thirst t = at(0.01, 0.01, 0.01);
        run(t, Hydration.Activity.PARKOUR, 60_000);
        assertTrue(t.getVascular() >= 0.0 && t.getTissue() >= 0.0 && t.getSolute() >= 0.0,
                "no compartment may go negative");
    }
}
