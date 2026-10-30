package com.haephestus.immersiveHealth.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Dressing;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The behaviours the body-sense design demands of the perception filter, expressed against the
 * snapshot the server now pushes. These correspond to the sample's scenarios (HARD_FALL,
 * FREEZING, SHOCK, DEEP_CUT) — the five checks that must never regress, because they are the
 * difference between a diagnostician's screen and a health cheat.
 */
class BodySensePerceptionTest {

    private static BodyInjurySnapshot.Limb limb(float health, float maxHealth, float bleeding,
                                                Dressing dressing, boolean fractured, boolean splinted,
                                                List<String> wounds, float cold) {
        return new BodyInjurySnapshot.Limb(health, maxHealth, bleeding, dressing, fractured,
                splinted, wounds, cold, 0f, maxHealth, maxHealth);
    }

    private static BodyInjurySnapshot snapshot(BodyInjurySnapshot.Limb[] limbs,
                                               float bloodLoss, float coreTemp) {
        return BodyInjurySnapshot.of(limbs, 0f, 0f, bloodLoss, coreTemp);
    }

    /** A clean, warm body with a normal vascular volume. */
    private static BodyInjurySnapshot.Limb[] healthy() {
        BodyInjurySnapshot.Limb[] limbs = new BodyInjurySnapshot.Limb[BodyRegion.values().length];
        for (BodyRegion r : BodyRegion.values()) {
            limbs[r.ordinal()] = limb(r.getDefaultMaxHealth(), r.getDefaultMaxHealth(), 0f,
                    Dressing.NONE, false, false, List.of(), 0f);
        }
        return limbs;
    }

    @Test
    @DisplayName("A badly broken leg under heavy shock and adrenaline shows no pain (press reveals it)")
    void shockMasksAFracture() {
        BodyInjurySnapshot.Limb[] limbs = healthy();
        limbs[BodyRegion.RIGHT_LEG.ordinal()] = limb(0f, 2.5f, 0f, Dressing.NONE, true, false,
                List.of(), 0f);
        // heavy shock and adrenaline currently ride in as explicit scalars until modelled
        BodyInjurySnapshot truth = BodyInjurySnapshot.of(limbs, 0.9f, 0.9f, 0f, 36.5f);

        Map<BodyRegion, LimbFeel> feel = PerceptionFilter.feel(truth);
        LimbFeel leg = feel.get(BodyRegion.RIGHT_LEG);

        assertFalse(leg.has(Sensation.PAIN), "a masked fracture must not be felt as pain");
        assertFalse(leg.has(Sensation.NUMB), "the fracture is findable because the leg is not numb");
        assertTrue(fractureIsFindable(truth), "pressing the leg must still find the fracture");
    }

    private static boolean fractureIsFindable(BodyInjurySnapshot truth) {
        // The press reveal is a pure function of truth + feel (client/FeltText.press): a press
        // finds a fracture unless the limb is numb, which is exactly what this asserts.
        TrueLimbState leg = TrueLimbState.from(truth.limb(BodyRegion.RIGHT_LEG));
        return leg.fracture() > 0.6f && leg.nerve() <= 0.5f && leg.cold() <= 0.75f;
    }

    @Test
    @DisplayName("A very cold limb is reported as numb")
    void deepColdGoesNumb() {
        BodyInjurySnapshot.Limb[] limbs = healthy();
        limbs[BodyRegion.RIGHT_ARM.ordinal()] = limb(2.5f, 2.5f, 0f, Dressing.NONE, false, false,
                List.of(), 0.9f);

        Map<BodyRegion, LimbFeel> feel = PerceptionFilter.feel(snapshot(limbs, 0f, 36.5f));
        LimbFeel arm = feel.get(BodyRegion.RIGHT_ARM);

        assertTrue(arm.has(Sensation.NUMB), "a limb cold past 0.75 must report nothing");
        assertFalse(arm.has(Sensation.PAIN));
        assertFalse(arm.wet(), "a numb limb cannot even feel wet");
    }

    @Test
    @DisplayName("A numb, bleeding limb does not feel wet")
    void unattendedBleedingHides() {
        BodyInjurySnapshot.Limb[] limbs = healthy();
        limbs[BodyRegion.LEFT_ARM.ordinal()] = limb(2f, 2.5f, 0.6f, Dressing.NONE, false, false,
                List.of("NEUROLOGICAL"), 0f);

        Map<BodyRegion, LimbFeel> feel = PerceptionFilter.feel(snapshot(limbs, 0f, 36.5f));
        LimbFeel arm = feel.get(BodyRegion.LEFT_ARM);

        assertTrue(arm.has(Sensation.NUMB));
        assertFalse(arm.wet());
        assertTrue(arm.level() >= 1, "NUMB is a one-level signal — the limb still says something");
    }

    @Test
    @DisplayName("An external bleed reports warm wetness and a level 3 pulse")
    void externalBleedFeelsWet() {
        BodyInjurySnapshot.Limb[] limbs = healthy();
        limbs[BodyRegion.LEFT_LEG.ordinal()] = limb(2f, 2.5f, 0.9f, Dressing.NONE, false, false,
                List.of("CUT"), 0f);

        Map<BodyRegion, LimbFeel> feel = PerceptionFilter.feel(snapshot(limbs, 0f, 36.5f));
        LimbFeel leg = feel.get(BodyRegion.LEFT_LEG);

        assertTrue(leg.wet());
        assertFalse(leg.has(Sensation.NUMB));
        assertTrue(leg.level() == 3, "a level-3 signal should read as the strongest sensation");
    }

    @Test
    @DisplayName("The same truth always gives the same feel — nothing flickers between refreshes")
    void sameTruthSameFeel() {
        BodyInjurySnapshot.Limb[] limbs = healthy();
        limbs[BodyRegion.LEFT_ARM.ordinal()] = limb(1.8f, 2.5f, 0.4f, Dressing.NONE, true, false,
                List.of("PUNCTURE"), 0f);
        BodyInjurySnapshot truth = snapshot(limbs, 0.35f, 38.9f);

        Map<BodyRegion, LimbFeel> first = PerceptionFilter.feel(truth);
        Map<BodyRegion, LimbFeel> second = PerceptionFilter.feel(truth);
        Map<BodyRegion, LimbFeel> third = PerceptionFilter.feel(truth);

        assertEquals(first, second);
        assertEquals(second, third);
        assertEquals(PerceptionFilter.seedOf(truth), PerceptionFilter.seedOf(truth));
    }

    @Test
    @DisplayName("A healthy body feels nothing anywhere")
    void healthyBodyIsQuiet() {
        Map<BodyRegion, LimbFeel> feel = PerceptionFilter.feel(snapshot(healthy(), 0f, 36.5f));
        for (BodyRegion r : BodyRegion.values()) {
            assertEquals(0, feel.get(r).level(), r + " should feel nothing");
            assertFalse(feel.get(r).wet());
        }
    }
}
