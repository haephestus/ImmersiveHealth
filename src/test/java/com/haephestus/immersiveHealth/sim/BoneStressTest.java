package com.haephestus.immersiveHealth.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Injury;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Bones worsen with use, tested without Minecraft.
 *
 * <p>The contract under test: a healthy bone never worsens no matter the roll; a cracked
 * bone deepens on a bad roll and the deepening is a fixed fraction of the pool; a fracture
 * compounds on a worse roll — reopening the bleed and tearing out half the callus — and the
 * decision is separated from the effect so the wiring owns the randomness and the cadence.
 */
class BoneStressTest {

    private static final float EPS = 1.0E-4f;

    @Test
    @DisplayName("a healthy bone never worsens, whatever the roll")
    void healthyBoneIsImmune() {
        Injury injury = new Injury();
        Injury.RegionState arm = injury.get(BodyRegion.LEFT_ARM);

        assertEquals(BoneStress.Outcome.NONE,
                BoneStress.roll(arm, 1.0, 1.0, 0.0),
                "every chance at 1 and a roll of 0 — the worst case — still does nothing");
        BoneStress.worsen(arm, BoneStress.Outcome.NONE);
        assertEquals(arm.getBoneMaxHealth(), arm.getBoneHealth(), EPS);
    }

    @Test
    @DisplayName("a cracked bone deepens on a bad roll, by a fifth of the pool")
    void crackDeepens() {
        Injury injury = new Injury();
        Injury.RegionState arm = injury.get(BodyRegion.LEFT_ARM);
        float boneMax = arm.getBoneMaxHealth();
        arm.addBoneDamage(boneMax * 0.25f); // cracked, not fractured
        assertTrue(arm.isCracked());
        assertFalse(arm.isFractured());

        assertEquals(BoneStress.Outcome.DEEPENED,
                BoneStress.roll(arm, 0.02, 0.05, 0.01),
                "roll below the crack chance deepens the crack");
        assertEquals(BoneStress.Outcome.NONE,
                BoneStress.roll(arm, 0.02, 0.05, 0.02),
                "roll at the chance is a miss — [0,1) semantics, half-open");

        BoneStress.worsen(arm, BoneStress.Outcome.DEEPENED);
        assertEquals(boneMax * (1f - 0.25f - BoneStress.DEEPEN_FRACTION),
                arm.getBoneHealth(), EPS,
                "the deepening takes a fixed fraction of the POOL, not of what is left");
        assertFalse(arm.isFractured(), "one deepening does not break the bone outright");
    }

    @Test
    @DisplayName("enough deepenings become the fracture they were threatening")
    void deepeningConvergesToFracture() {
        Injury injury = new Injury();
        Injury.RegionState leg = injury.get(BodyRegion.LEFT_LEG);
        float boneMax = leg.getBoneMaxHealth();
        leg.addBoneDamage(boneMax * 0.25f);

        for (int i = 0; i < 4; i++) {
            BoneStress.worsen(leg, BoneStress.Outcome.DEEPENED);
        }

        assertTrue(leg.isFractured(),
                "0.25 + 4 x 0.2 of the pool is past 1.0 — the crack became the break");
    }

    @Test
    @DisplayName("a fracture compounds on a bad roll: it reopens, bleeds and loses callus")
    void fractureCompounds() {
        Injury injury = new Injury();
        Injury.RegionState leg = injury.get(BodyRegion.LEFT_LEG);
        leg.setFractured(true);
        leg.setFractureHealing(0.5f); // half-way to union
        assertFalse(leg.isBleeding());

        assertEquals(BoneStress.Outcome.COMPOUNDED,
                BoneStress.roll(leg, 0.02, 0.05, 0.04),
                "roll below the compound chance compounds the fracture");
        assertEquals(BoneStress.Outcome.NONE,
                BoneStress.roll(leg, 0.02, 0.05, 0.05),
                "roll at the chance is a miss — and the crack chance is not consulted, "
                        + "a fracture is past cracking");

        BoneStress.worsen(leg, BoneStress.Outcome.COMPOUNDED);
        assertEquals(0f, leg.getBleeding(), EPS,
                "the compound roll tears loose callus — the bleed is not on the gamble");
        assertEquals(0.25f, leg.getFractureHealing(), EPS,
                "the callus the use tore loose — half the union progress is gone");
    }

    @Test
    @DisplayName("every use of a fractured limb leaks a little bleed, roll or no roll")
    void fracturedLimbAccruesBloodPerUse() {
        Injury injury = new Injury();
        Injury.RegionState leg = injury.get(BodyRegion.LEFT_LEG);
        leg.setFractured(true);

        BoneStress.accrueStressBleed(leg);
        BoneStress.accrueStressBleed(leg);
        BoneStress.accrueStressBleed(leg);

        assertEquals(3 * BoneStress.COMPOUND_BLEED_PER_USE, leg.getBleeding(), EPS,
                "the bleed accumulates at 0.003 per use — a long fight earns real blood loss, not a 0.3 burst");
    }

    @Test
    @DisplayName("a cracked bone leaks nothing — the tear is the fracture's gift")
    void crackedBoneAccruesNoBlood() {
        Injury injury = new Injury();
        Injury.RegionState arm = injury.get(BodyRegion.LEFT_ARM);
        arm.addBoneDamage(arm.getBoneMaxHealth() * 0.5f); // cracked, not fractured
        assertTrue(arm.isCracked());

        BoneStress.accrueStressBleed(arm);

        assertEquals(0f, arm.getBleeding(), EPS,
                "a crack has no torn vessels yet — no per-use tear either");
    }

    @Test
    @DisplayName("a fracture already bleeding accrues on top of it")
    void accrualStacksOnWhatIsThere() {
        Injury injury = new Injury();
        Injury.RegionState leg = injury.get(BodyRegion.LEFT_LEG);
        leg.setFractured(true);
        leg.setBleeding(0.4f);

        BoneStress.accrueStressBleed(leg);
        BoneStress.accrueStressBleed(leg);

        assertEquals(0.4f + 2 * BoneStress.COMPOUND_BLEED_PER_USE, leg.getBleeding(), EPS,
                "the accumulator stacks on whatever was already bleeding");
    }

    @Test
    @DisplayName("the chances come from the caller — the sim owns the shape, the config the rate")
    void chancesAreArguments() {
        Injury injury = new Injury();
        Injury.RegionState arm = injury.get(BodyRegion.LEFT_ARM);
        arm.addBoneDamage(arm.getBoneMaxHealth() * 0.5f); // cracked

        assertEquals(BoneStress.Outcome.NONE,
                BoneStress.roll(arm, 0.0, 0.0, 0.0),
                "a zero chance never worsens, even on the worst roll — the config dial at 0 disables");
        assertEquals(BoneStress.Outcome.DEEPENED,
                BoneStress.roll(arm, 1.0, 1.0, 0.999),
                "a chance of 1 worsens on almost any roll");
    }
}
