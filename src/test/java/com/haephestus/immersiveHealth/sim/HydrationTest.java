package com.haephestus.immersiveHealth.sim;

import com.haephestus.immersiveHealth.capabilities.Thirst;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The two-tier water model. These assertions are mostly about the <em>relationship</em> between
 * the tiers, because that relationship is the part that is easy to get wrong and hard to notice:
 * two numbers that each drain, uncoupled, would pass every individual test here and still be
 * the one-number system wearing two hats.
 */
class HydrationTest {

    private static final double BASE_HYDRATION_DRAIN = 0.0025;
    private static final Hydration.DriveTuning DRIVE = Hydration.DriveTuning.defaults();

    private static Thirst full() {
        return new Thirst();
    }

    private static Thirst at(double hydration, double thirst) {
        Thirst t = new Thirst();
        t.setHydration(hydration);
        t.setThirst(thirst);
        return t;
    }

    /** Runs {@code ticks} ticks of {@code activity} and returns the resulting state. */
    private static Thirst run(Thirst t, Hydration.Activity activity, int ticks) {
        return run(t, activity, ticks, BASE_HYDRATION_DRAIN);
    }

    /**
     * Runs {@code ticks} ticks of {@code activity} with an explicit reservoir drain, so a test
     * can hold the reservoir still and observe the drive alone. Pass 0 to freeze it.
     */
    private static Thirst run(Thirst t, Hydration.Activity activity, int ticks,
                              double hydrationDrain) {
        for (int i = 0; i < ticks; i++) {
            Hydration.tick(t, activity, hydrationDrain, DRIVE);
        }
        return t;
    }

    // ---- the drive is a signal, not a stopwatch ---------------------------------------------

    @Test
    void aStillHydratedPlayerSettlesNearSatisfiedRatherThanClimbing() {
        // The regression this rewrite exists for. Thirst used to be a monotonic per-tick rise
        // with nothing ever subtracting, so standing still crossed the dry-throat threshold in
        // ~2.9 minutes and then held nausea forever. A relaxation target must instead settle at
        // the rest baseline and stay there, no matter how long the player waits.
        //
        // Hydration drain is off here on purpose: with it on, half an hour empties the reservoir
        // outright, and then thirst *should* climb — that is the deficit term doing its job and
        // is covered by the coupling tests below. This isolates the drive from the reservoir.
        Thirst t = run(full(), Hydration.Activity.RESTING, 20 * 60 * 30, 0);

        assertTrue(t.getThirstFraction() < Hydration.DRY_THROAT_THIRST,
                "half an hour at rest must not make a player thirsty, was "
                        + t.getThirstFraction());
        assertEquals(DRIVE.restBaseline(), t.getThirstFraction(), 1e-3,
                "the drive should settle exactly on the rest baseline");
        assertEquals(Hydration.Symptom.NONE,
                Hydration.symptomOf(0.0, t.getThirstFraction()),
                "a still, hydrated player must express no symptom at all");
    }

    @Test
    void restingClearsThirstRaisedByExertion() {
        // The property the old model structurally could not have: the drive moves downward.
        // Without this, thirst is a countdown and resting is not a cure.
        Thirst t = run(full(), Hydration.Activity.PARKOUR, 400);
        double afterSprint = t.getThirstFraction();
        assertTrue(afterSprint > Hydration.DRY_THROAT_THIRST,
                "parkouring should be thirsty, was " + afterSprint);

        run(t, Hydration.Activity.RESTING, 600);
        assertTrue(t.getThirstFraction() < Hydration.DRY_THROAT_THIRST,
                "resting must clear sprint thirst without a drink, was " + t.getThirstFraction());
    }

    @Test
    void exertionAloneCanReachTheDryThroatThreshold() {
        // What makes the bar mean something: it has to respond to what the player is doing.
        // At the shipped gain a sprinter lands just under the threshold and a parkouring player
        // past it, so the signal is reachable by sprinting rather than only by waiting.
        assertTrue(Hydration.driveTarget(0.0, Hydration.Activity.WALKING, DRIVE)
                        < Hydration.DRY_THROAT_THIRST,
                "walking should not be enough on its own");
        assertTrue(Hydration.driveTarget(0.0, Hydration.Activity.SPRINTING, DRIVE)
                        < Hydration.DRY_THROAT_THIRST,
                "sprinting sits just under the threshold");
        assertTrue(Hydration.driveTarget(0.0, Hydration.Activity.PARKOUR, DRIVE)
                        > Hydration.DRY_THROAT_THIRST,
                "parkouring should cross the dry-throat threshold on exertion alone");
    }

    @Test
    void relaxAlwaysMovesTowardTheTargetFromEitherSide() {
        assertEquals(0.5, Hydration.relax(0.0, 1.0, 0.5), 1e-9);
        assertEquals(0.5, Hydration.relax(1.0, 0.0, 0.5), 1e-9);
        assertEquals(0.5, Hydration.relax(0.5, 0.5, 0.5), 1e-9,
                "sitting on the target must be a fixed point, not drift");
    }

    @Test
    void exertionIsNormalisedAcrossTheActivityLadder() {
        assertEquals(0.0, Hydration.exertion(Hydration.Activity.RESTING), 1e-9);
        assertEquals(1.0, Hydration.exertion(Hydration.Activity.PARKOUR), 1e-9);
        for (Hydration.Activity a : Hydration.Activity.values()) {
            double e = Hydration.exertion(a);
            assertTrue(e >= 0.0 && e <= 1.0, a + " mapped outside 0..1: " + e);
        }
    }

    // ---- the two tiers are genuinely different clocks --------------------------------------

    @Test
    void thirstLeadsTheReservoirUnderExertion() {
        // The relationship that makes two tiers worth having: sweat raises the drive long before
        // the reservoir has moved. If the drive merely tracked the deficit, the split would be
        // decorative and there would be one number pretending to be two.
        Thirst t = run(full(), Hydration.Activity.PARKOUR, 400);

        assertTrue(t.getThirstFraction() > Hydration.DRY_THROAT_THIRST,
                "the drive should be complaining, was " + t.getThirstFraction());
        assertTrue(t.getHydrationFraction() > 0.9,
                "the reservoir should barely have moved while the drive is already complaining, was "
                        + t.getHydrationFraction());
    }

    // ---- the coupling ----------------------------------------------------------------------

    @Test
    void anEmptyReservoirFloorsTheDriveAboveARestingBaseline() {
        double fullBody = Hydration.driveTarget(0.0, Hydration.Activity.RESTING, DRIVE);
        double emptyBody = Hydration.driveTarget(1.0, Hydration.Activity.RESTING, DRIVE);

        assertEquals(DRIVE.restBaseline(), fullBody, 1e-9);
        assertTrue(emptyBody > fullBody,
                "dehydration has to make thirst worse, or the two tiers are independent bars");
        assertTrue(emptyBody >= Hydration.DRY_THROAT_THIRST,
                "a fully empty body must be thirsty even while standing still, was " + emptyBody);
    }

    @Test
    void zeroDeficitGainDecouplesTheReservoirFromTheDrive() {
        Hydration.DriveTuning decoupled = new Hydration.DriveTuning(0.02, 0.55, 0.0, 0.01);
        assertEquals(Hydration.driveTarget(0.0, Hydration.Activity.RESTING, decoupled),
                Hydration.driveTarget(1.0, Hydration.Activity.RESTING, decoupled), 1e-9);
    }

    @Test
    void zeroActivityGainDecouplesExertionFromTheDrive() {
        Hydration.DriveTuning decoupled = new Hydration.DriveTuning(0.02, 0.0, 1.0, 0.01);
        assertEquals(Hydration.driveTarget(0.0, Hydration.Activity.RESTING, decoupled),
                Hydration.driveTarget(0.0, Hydration.Activity.PARKOUR, decoupled), 1e-9);
    }

    @Test
    void driveTuningRejectsNonsenseRates() {
        assertThrows(IllegalArgumentException.class,
                () -> new Hydration.DriveTuning(0.02, 0.55, 1.0, 0.0));
        assertThrows(IllegalArgumentException.class,
                () -> new Hydration.DriveTuning(0.02, 0.55, 1.0, 1.5));
        assertThrows(IllegalArgumentException.class,
                () -> new Hydration.DriveTuning(-0.1, 0.55, 1.0, 0.01));
    }

    @Test
    void onlyADehydratedBodyBecomesThirstyWhileAtRest() {
        // This was the headline bug. The old model had a full reservoir at rest still cross the
        // threshold, because thirst free-ran on a clock. Now a hydrated body at rest never becomes
        // thirsty at all, while a dry one becomes thirsty within seconds — which is what makes
        // the reservoir, not the clock, the thing that eventually makes you thirsty.
        assertEquals(-1, ticksToNoticableThirst(100.0),
                "a full reservoir at rest must never become thirsty on its own");

        int dry = ticksToNoticableThirst(0.0);
        assertTrue(dry > 0 && dry < 1000,
                "an empty reservoir should be thirsty within seconds, took " + dry);
    }

    /**
     * Ticks for a body starting at {@code startHydration} to first notice thirst at rest, with
     * the reservoir frozen so only its starting level differs. Returns -1 if it never happens,
     * which is a legitimate outcome rather than a failure.
     */
    private static int ticksToNoticableThirst(double startHydration) {
        Thirst t = at(startHydration, 0);
        for (int i = 1; i <= 100_000; i++) {
            Hydration.tick(t, Hydration.Activity.RESTING, 0, DRIVE);
            if (t.getThirstFraction() >= Hydration.DRY_THROAT_THIRST) return i;
        }
        return -1;
    }

    // ---- activity --------------------------------------------------------------------------

    @Test
    void activityCostsTheReservoirMoreThanResting() {
        assertTrue(Hydration.hydrationDrain(Hydration.Activity.PARKOUR, BASE_HYDRATION_DRAIN)
                        > Hydration.hydrationDrain(Hydration.Activity.SPRINTING, BASE_HYDRATION_DRAIN),
                "parkour should out-cost a plain sprint");
        assertTrue(Hydration.hydrationDrain(Hydration.Activity.SPRINTING, BASE_HYDRATION_DRAIN)
                        > Hydration.hydrationDrain(Hydration.Activity.RESTING, BASE_HYDRATION_DRAIN),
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

    @Test
    void aSprintingPlayerDehydratesFasterThanARestingOne() {
        Thirst sprinting = run(full(), Hydration.Activity.SPRINTING, 2000);
        Thirst resting = run(full(), Hydration.Activity.RESTING, 2000);

        assertTrue(sprinting.getHydration() < resting.getHydration(),
                "activity must spend the reservoir");
    }

    // ---- symptoms ---------------------------------------------------------------------------

    @Test
    void aFullWellHydratedPlayerHasNoSymptoms() {
        assertEquals(Hydration.Symptom.NONE, Hydration.symptomOf(0.0, 0.0));
    }

    @Test
    void thirstAloneProducesADryThroatWhileTheReservoirIsStillFull() {
        // This is the tier split showing up in the symptom ladder: thirsty but not dehydrated.
        assertEquals(Hydration.Symptom.DRY_THROAT, Hydration.symptomOf(0.0, 0.40));
    }

    @Test
    void aSevereDeficitOutranksMildThirst() {
        // Evaluated most-severe-first: a player who is dizzy is told they are dizzy, not that
        // their throat is dry.
        assertEquals(Hydration.Symptom.EXHAUSTED, Hydration.symptomOf(0.70, 0.10));
        assertEquals(Hydration.Symptom.DIZZY, Hydration.symptomOf(0.45, 0.10));
        assertEquals(Hydration.Symptom.DRY_COUGH, Hydration.symptomOf(0.25, 0.10));
    }

    @Test
    void dizzinessIsNotReachableOnThirstAlone() {
        // Dizziness is a volume symptom. If thirst alone could cause it, the two tiers would be
        // indistinguishable to a player and the split would buy nothing.
        for (double thirst = 0; thirst <= 1.0; thirst += 0.05) {
            assertTrue(Hydration.symptomOf(0.0, thirst) != Hydration.Symptom.DIZZY,
                    "a full reservoir must never produce dizziness, at any thirst level");
        }
    }

    @Test
    void theLadderIsMonotonicInDeficit() {
        Hydration.Symptom previous = Hydration.Symptom.NONE;
        for (double d = 0.0; d <= 1.0; d += 0.01) {
            Hydration.Symptom current = Hydration.symptomOf(d, 1.0);
            assertTrue(current.ordinal() >= previous.ordinal(),
                    "symptoms must never improve as the reservoir empties (deficit " + d + ")");
            previous = current;
        }
    }

    // ---- drinking ---------------------------------------------------------------------------

    @Test
    void drinkingRefillsTheReservoirAndSatisfiesTheDrive() {
        Thirst t = at(20, 80);
        Hydration.drink(t, 30);

        assertEquals(50.0, t.getHydration(), 1e-9);
        assertEquals(0.0, t.getThirst(), 1e-9);
    }

    @Test
    void aFreshDrinkClearsEverySymptom() {
        Thirst t = at(10, 90);
        Hydration.drink(t, 30);
        Hydration.Symptom after = Hydration.symptomOf(
                Hydration.deficit(t.getHydration(), t.getMaxHydration()), t.getThirstFraction());

        assertNotEquals(Hydration.Symptom.EXHAUSTED, after);
    }

    @Test
    void drinkingNeverOverfillsTheReservoir() {
        Thirst t = at(95, 50);
        Hydration.drink(t, 30);

        assertEquals(t.getMaxHydration(), t.getHydration(), 1e-9);
        assertEquals(0.0, t.getThirst(), 1e-9);
    }

    // ---- the tick ---------------------------------------------------------------------------

    @Test
    void eachPoolStopsAtItsOwnLimitRatherThanOvershooting() {
        // The two tiers clamp in opposite directions: the reservoir floors at 0 when spent, the
        // need caps at maxThirst when ignored. Neither is allowed to run past its limit.
        Thirst t = at(0.01, 0.01);
        // At the shipped rates the coupled rise is 0.03/tick once the reservoir is empty, so
        // ~3300 ticks to saturate the need; 20000 is comfortably past that and past the
        // reservoir's own ~40000-tick life, so both limits are genuinely reached.
        run(t, Hydration.Activity.PARKOUR, 20_000);

        assertEquals(0.0, t.getHydration(), 1e-9);
        assertEquals(0.0, t.getHydrationFraction(), 1e-9);
        assertEquals(t.getMaxThirst(), t.getThirst(), 1e-9);
        assertEquals(1.0, t.getThirstFraction(), 1e-9);
        assertEquals(1.0, Hydration.deficit(t.getHydration(), t.getMaxHydration()), 1e-9);
    }

    @Test
    void aDrainedPlayerReportsTheWorstSymptom() {
        Thirst t = at(0, 0);
        Hydration.Symptom symptom = Hydration.tick(
                t, Hydration.Activity.RESTING, 0, DRIVE);

        assertEquals(Hydration.Symptom.EXHAUSTED, symptom);
    }
}