package com.haephestus.immersiveHealth.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.Micronutrients.Micronutrient;
import com.haephestus.immersiveHealth.capabilities.Nutrition;
import com.haephestus.immersiveHealth.capabilities.WoundType;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Fracture repair, tested without Minecraft.
 *
 * <p>The load-bearing property is that a fracture is not a timer: nothing heals without
 * immobilization <em>and</em> calcium and vitamin D, so the same broken bone mends at very
 * different rates depending on whether the limb is held and what materials the body is short
 * of. Bone runs on different material than soft tissue, which is the whole reason it is a
 * second pass.
 */
class BoneHealingTest {

    private static final float EPS = 1.0E-4f;

    /** The shipped config defaults, restated so a config change shows up as a test change. */
    private static final double PROGRESS_PER_PASS = 0.001;
    private static final double CALCIUM_PER_PROGRESS = 200.0;
    private static final double VITAMIN_D_PER_PROGRESS = 0.005;

    /**
     * A body with plenty of both materials. Both maxima are raised first, because
     * {@link Micronutrients#set} clamps to the pool — setting a large value against the
     * default maximum silently truncates it and the test asserts against a number it never
     * asked for.
     */
    private static Micronutrients materialsWith(double calcium, double vitaminD) {
        Micronutrients micro = new Micronutrients();
        micro.setMax(Micronutrient.CALCIUM, Math.max(1_000.0, calcium));
        micro.setMax(Micronutrient.VITAMIN_D, Math.max(0.015, vitaminD));
        micro.set(Micronutrient.CALCIUM, calcium);
        micro.set(Micronutrient.VITAMIN_D, vitaminD);
        return micro;
    }

    private static void healUntilUnion(Injury injury, Micronutrients micro) {
        // Loop on the fracture flag, not on healPass's return: since D-081 union restores
        // the BONE, not the flesh, so a union on a flesh-drained limb reports zero restored
        // (no bar change) while the flag still clears. The return is a mirror-sync signal,
        // not a union signal — this loop learned that the hard way, as an infinite one.
        int passes = 0;
        while (injury.get(BodyRegion.LEFT_LEG).isFractured()) {
            BoneHealing.healPass(injury, micro,
                    PROGRESS_PER_PASS, CALCIUM_PER_PROGRESS, VITAMIN_D_PER_PROGRESS);
            assertTrue(++passes < 100_000, "a splinted union must converge");
        }
    }

    private static int passesToHalfUnion(Injury injury, Micronutrients micro) {
        int passes = 0;
        while (injury.get(BodyRegion.LEFT_LEG).getFractureHealing() < 0.5f) {
            BoneHealing.healPass(injury, micro,
                    PROGRESS_PER_PASS, CALCIUM_PER_PROGRESS, VITAMIN_D_PER_PROGRESS);
            passes++;
            assertTrue(passes < 100_000, "the callus half must converge");
        }
        return passes;
    }

    /** A broken, splinted limb at zero HP — the state bone healing advances. */
    private static Injury brokenAndSplinted(BodyRegion region) {
        Injury injury = new Injury();
        Injury.RegionState state = injury.get(region);
        state.setHealth(0f);
        state.setFractured(true);
        state.setSplinted(true);
        return injury;
    }

    /**
     * Tolerance for the nutrient-scale assertions. The union accumulator is a float, so the
     * progress awarded on any single pass carries float32 resolution — ~1e-7 relative, which
     * is ~1e-8 of the 1000 mg calcium pool. The union-level tolerance is tighter (see
     * {@link #aUnionCostsItsConfiguredMaterials}), because there the awarded progress
     * telescopes to exactly 1.0 and the old "charge the aimed amount" bug showed up as a
     * systematic 4e-4 g. A per-pass value is noise; a per-union total is not.
     */
    private static final float MFEPS = 1.0E-4f;

    @Test
    @DisplayName("a splinted, nourished fracture accrues union progress and spends the materials for it")
    void aSplintedFractureAccruesProgress() {
        Injury injury = brokenAndSplinted(BodyRegion.LEFT_LEG);
        Micronutrients micro = materialsWith(1000.0, 0.015);

        float restored = BoneHealing.healPass(injury, micro,
                PROGRESS_PER_PASS, CALCIUM_PER_PROGRESS, VITAMIN_D_PER_PROGRESS);

        assertEquals(PROGRESS_PER_PASS, injury.get(BodyRegion.LEFT_LEG).getFractureHealing(),
                1.0E-9f, "progress is the callus-phase rate while under half");
        assertEquals(1000.0 - PROGRESS_PER_PASS * CALCIUM_PER_PROGRESS,
                micro.get(Micronutrient.CALCIUM), MFEPS, "calcium is spent for the progress awarded");
        assertEquals(0.015 - PROGRESS_PER_PASS * VITAMIN_D_PER_PROGRESS,
                micro.get(Micronutrient.VITAMIN_D), MFEPS,
                "so is the vitamin D, the cofactor that delivers it");
        assertEquals(0f, restored, EPS, "nothing has united yet, so nothing reports");
    }

    @Test
    @DisplayName("bone repair does not touch protein — that is the tissue repair's currency")
    void boneRepairDoesNotSpendProtein() {
        // The whole reason this is a second pass rather than a branch in the first: a fracture
        // can sit unfilled beside a well-fed, fully-healed-elsewhere body because it is short
        // of calcium rather than of protein.
        Injury injury = brokenAndSplinted(BodyRegion.LEFT_LEG);
        Injury tissue = new Injury();
        tissue.get(BodyRegion.HEAD).setHealth(1f);
        Micronutrients micro = materialsWith(1000.0, 0.015);
        Nutrition nutrition = proteinWith(1000);

        // Soft first, so the protein pool already reflects the only repair that may charge it.
        assertEquals(0.05f,
                TissueRepair.healPass(tissue, nutrition, 0.05, 0.8), EPS);
        double proteinAfterTissue = nutrition.getProtein();

        float bone = BoneHealing.healPass(injury, micro,
                PROGRESS_PER_PASS, CALCIUM_PER_PROGRESS, VITAMIN_D_PER_PROGRESS);

        assertEquals(0f, bone, EPS, "the first bone pass has not united, so it reports nothing");
        assertEquals(proteinAfterTissue, nutrition.getProtein(), 1.0E-9,
                "mending a bone must not draw on the protein pool at all");
    }

    private static Nutrition proteinWith(double protein) {
        // Same reason as TissueRepairTest: setProtein clamps to the pool.
        Nutrition n = new Nutrition();
        n.setMaxProtein(Math.max(Nutrition.DEFAULT_MAX_PROTEIN, protein));
        n.setProtein(protein);
        return n;
    }

    @Test
    @DisplayName("a fracture that is not splinted does not mend at all")
    void anUnsplintedFractureDoesNotHeal() {
        // The load-bearing gate. A broken limb that is not held makes no progress and costs
        // nothing, which is what makes the splint a tool rather than a formality and what
        // makes this healing something other than a timer.
        Injury injury = new Injury();
        injury.get(BodyRegion.LEFT_LEG).setHealth(0f);
        injury.get(BodyRegion.LEFT_LEG).setFractured(true);
        Micronutrients micro = materialsWith(1000.0, 0.015);

        for (int i = 0; i < 50; i++) {
            BoneHealing.healPass(injury, micro,
                    PROGRESS_PER_PASS, CALCIUM_PER_PROGRESS, VITAMIN_D_PER_PROGRESS);
        }

        assertEquals(0f, injury.get(BodyRegion.LEFT_LEG).getFractureHealing(), EPS,
                "an unheld fracture makes no progress however long it is left");
        assertEquals(1000.0, micro.get(Micronutrient.CALCIUM), 1.0E-9,
                "and is not charged for");
        assertTrue(injury.get(BodyRegion.LEFT_LEG).isFractured());
    }

    @Test
    @DisplayName("taking the splint off stops progress but keeps it")
    void unsplintingPausesRatherThanResets() {
        Injury injury = brokenAndSplinted(BodyRegion.LEFT_LEG);
        Micronutrients micro = materialsWith(1000.0, 0.015);

        BoneHealing.healPass(injury, micro,
                PROGRESS_PER_PASS, CALCIUM_PER_PROGRESS, VITAMIN_D_PER_PROGRESS);

        injury.get(BodyRegion.LEFT_LEG).setSplinted(false);
        BoneHealing.healPass(injury, micro,
                PROGRESS_PER_PASS, CALCIUM_PER_PROGRESS, VITAMIN_D_PER_PROGRESS);
        assertEquals(PROGRESS_PER_PASS, injury.get(BodyRegion.LEFT_LEG).getFractureHealing(),
                1.0E-9f, "progress is held, not lost");

        injury.get(BodyRegion.LEFT_LEG).setSplinted(true);
        BoneHealing.healPass(injury, micro,
                PROGRESS_PER_PASS, CALCIUM_PER_PROGRESS, VITAMIN_D_PER_PROGRESS);
        assertEquals(PROGRESS_PER_PASS * 2, injury.get(BodyRegion.LEFT_LEG).getFractureHealing(),
                1.0E-9f, "and resumes from where it stopped once re-splinted");
    }

    @Test
    @DisplayName("a fracture starved of calcium does not mend")
    void noCalciumMeansNoBoneHealing() {
        Injury injury = brokenAndSplinted(BodyRegion.LEFT_LEG);
        Micronutrients micro = materialsWith(0.0, 0.015);

        BoneHealing.healPass(injury, micro,
                PROGRESS_PER_PASS, CALCIUM_PER_PROGRESS, VITAMIN_D_PER_PROGRESS);

        assertEquals(0f, injury.get(BodyRegion.LEFT_LEG).getFractureHealing(), EPS,
                "the mineral that goes into the bone is the one that must be on hand");
        assertTrue(injury.get(BodyRegion.LEFT_LEG).isFractured());
    }

    @Test
    @DisplayName("a fracture starved of vitamin D does not mend, even with plenty of calcium")
    void noVitaminDMeansNoBoneHealing() {
        // The rickets case, and the one that makes a cave unable to mend bone: without D the
        // calcium is not absorbed, so an empty D store blocks the union however much bone
        // mineral the body is holding.
        Injury injury = brokenAndSplinted(BodyRegion.LEFT_LEG);
        Micronutrients micro = materialsWith(1000.0, 0.0);

        BoneHealing.healPass(injury, micro,
                PROGRESS_PER_PASS, CALCIUM_PER_PROGRESS, VITAMIN_D_PER_PROGRESS);

        assertEquals(0f, injury.get(BodyRegion.LEFT_LEG).getFractureHealing(), EPS);
        assertEquals(1000.0, micro.get(Micronutrient.CALCIUM), 1.0E-9,
                "the calcium is still there — it just could not be used");
        assertTrue(injury.get(BodyRegion.LEFT_LEG).isFractured());
    }

    @Test
    @DisplayName("the shorter supply of the two materials is what limits the step")
    void theShorterSupplyLimitsTheStep() {
        // Calcium for 0.25 of a pass, D for all of it: the half-dribble of mineral must be the
        // limit, and D must be charged for the progress actually awarded rather than for a
        // step it never paid for.
        Injury injury = brokenAndSplinted(BodyRegion.LEFT_LEG);
        Micronutrients micro = materialsWith(PROGRESS_PER_PASS * CALCIUM_PER_PROGRESS * 0.25,
                0.015);

        BoneHealing.healPass(injury, micro,
                PROGRESS_PER_PASS, CALCIUM_PER_PROGRESS, VITAMIN_D_PER_PROGRESS);

        assertEquals(PROGRESS_PER_PASS * 0.25,
                injury.get(BodyRegion.LEFT_LEG).getFractureHealing(), 1.0E-9f);
        assertEquals(0.0, micro.get(Micronutrient.CALCIUM), 1.0E-9, "calcium is the binding one");
        assertEquals(0.015 - PROGRESS_PER_PASS * 0.25 * VITAMIN_D_PER_PROGRESS,
                micro.get(Micronutrient.VITAMIN_D), 1.0E-12,
                "D is charged for the quarter step it actually paid for");
    }

    @Test
    @DisplayName("a dribble of material buys a partial step, never nothing")
    void aPartialMaterialPassStillAdvances() {
        // D-008's no-dead-end: a nearly-empty store must buy something, not nothing, so a
        // player who is almost out of calcium still mends, just slowly.
        Injury injury = brokenAndSplinted(BodyRegion.LEFT_LEG);
        Micronutrients micro = materialsWith(PROGRESS_PER_PASS * CALCIUM_PER_PROGRESS / 4, 0.015);

        BoneHealing.healPass(injury, micro,
                PROGRESS_PER_PASS, CALCIUM_PER_PROGRESS, VITAMIN_D_PER_PROGRESS);

        assertEquals(PROGRESS_PER_PASS / 4, injury.get(BodyRegion.LEFT_LEG).getFractureHealing(),
                1.0E-9f, "a quarter of the material buys a quarter of a step");
        assertEquals(0.0, micro.get(Micronutrient.CALCIUM), 1.0E-9, "the store is empty, not drained");
        // Not zero: D is charged only for the quarter step actually awarded. This setup is
        // identical to theShorterSupplyLimitsTheStep above, so the expected value must match it.
        assertEquals(0.015 - PROGRESS_PER_PASS * 0.25 * VITAMIN_D_PER_PROGRESS,
                micro.get(Micronutrient.VITAMIN_D), 1.0E-12,
                "D is charged for the quarter step it paid for, not the whole pass");
    }

    @Test
    @DisplayName("a zero material price makes that material free and unrequired")
    void aZeroPriceDisablesThatMaterial() {
        Injury calciumFree = brokenAndSplinted(BodyRegion.LEFT_LEG);
        Micronutrients noCalcium = materialsWith(0.0, 0.015);

        BoneHealing.healPass(calciumFree, noCalcium,
                PROGRESS_PER_PASS, 0.0, VITAMIN_D_PER_PROGRESS);

        assertEquals(PROGRESS_PER_PASS, calciumFree.get(BodyRegion.LEFT_LEG).getFractureHealing(),
                1.0E-9f, "an empty store that costs nothing does not block the union");

        Injury dFree = brokenAndSplinted(BodyRegion.LEFT_LEG);
        Micronutrients noD = materialsWith(1000.0, 0.0);

        BoneHealing.healPass(dFree, noD, PROGRESS_PER_PASS, CALCIUM_PER_PROGRESS, 0.0);

        assertEquals(PROGRESS_PER_PASS, dFree.get(BodyRegion.LEFT_LEG).getFractureHealing(),
                1.0E-9f, "same for the cofactor");
    }

    @Test
    @DisplayName("the second half of the union advances a quarter as fast")
    void consolidationIsSlowerThanCallus() {
        assertEquals(2.5, BoneHealing.TOTAL_WORK, 1.0E-9, "0.5 callus + 0.5 x 4 consolidation");
        assertEquals(PROGRESS_PER_PASS, BoneHealing.rateAt(0.0, PROGRESS_PER_PASS), 1.0E-9,
                "callus is the fast phase");
        assertEquals(PROGRESS_PER_PASS / 4.0, BoneHealing.rateAt(0.75, PROGRESS_PER_PASS),
                1.0E-9, "consolidation runs at a quarter of the callus rate");
    }

    @Test
    @DisplayName("a full union clears the fracture, knits the bone and closes its wounds — flesh is tissue repair's job")
    void unionCompletesAndTheLimbIsWhole() {
        Injury injury = brokenAndSplinted(BodyRegion.LEFT_LEG);
        injury.get(BodyRegion.LEFT_LEG).addWound(WoundType.BLUNT);
        injury.get(BodyRegion.LEFT_LEG).setBleeding(0.25f);
        Micronutrients micro = materialsWith(1000.0, 0.015);

        healUntilUnion(injury, micro);

        Injury.RegionState leg = injury.get(BodyRegion.LEFT_LEG);
        assertFalse(leg.isFractured(), "the bone is mended, so the fracture is gone");
        assertEquals(BodyRegion.LEFT_LEG.getDefaultBoneMaxHealth(), leg.getBoneHealth(), EPS,
                "the bone is whole again — that is what union is");
        assertEquals(0f, leg.getHealth(), EPS,
                "flesh is NOT refunded by union (D-081): a splint is not a free heal, and the "
                        + "flesh this setup started with stays until tissue repair refills it");
        assertEquals(0f, leg.getFractureHealing(), EPS, "progress resets for any next break");
        assertEquals(0f, leg.getBleeding(), EPS, "intact tissue cannot bleed");
        assertFalse(leg.isWounded(), "and nothing is open any more");
    }

    @Test
    @DisplayName("a union reports the aggregate contribution that came back, which is what the caller syncs the mirror for")
    void unionReportsItsHealthRestoration() {
        Injury injury = brokenAndSplinted(BodyRegion.LEFT_LEG);
        // Flesh partially intact over the dead bone — the ordinary D-081 fracture. The
        // contribution a fractured region pays is zero, and union brings its flesh back
        // online: that figure is what the caller syncs the mirror for.
        injury.get(BodyRegion.LEFT_LEG).setHealth(5f);
        Micronutrients micro = materialsWith(1000.0, 0.015);

        float restored = 0f;
        int passes = 0;
        while (injury.get(BodyRegion.LEFT_LEG).isFractured()) {
            restored = BoneHealing.healPass(injury, micro,
                    PROGRESS_PER_PASS, CALCIUM_PER_PROGRESS, VITAMIN_D_PER_PROGRESS);
            assertTrue(++passes < 100_000, "a splinted union must converge");
        }

        assertEquals(5f, restored, EPS,
                "the flesh the region contributes again — not its max, not the bone");
    }

    @Test
    @DisplayName("the consolidation phase takes about four times as many passes as the callus")
    void theCurveIsNotFlat() {
        // The definitional property of "real-world shaped, not a timer": the second half of a
        // union costs roughly four times what the first half did, because consolidation
        // dominates real healing. A flat rate would give equal halves.
        //
        // The assertion is a ratio, not exact counts, and that is deliberate: the union
        // accumulator is a float, so the callus phase stops a hair past 0.5 and the
        // consolidation phase therefore has a hair under 0.5 left to do. The curve's shape is
        // the property under test; the float tail is not.
        Injury injury = brokenAndSplinted(BodyRegion.LEFT_LEG);
        Micronutrients micro = materialsWith(10000.0, 0.15);

        int callus = passesToHalfUnion(injury, micro);

        int consolidation = 0;
        // Loop on the fracture flag (see healUntilUnion): union on a flesh-drained limb
        // reports zero restored, so a return-based loop spins forever.
        while (injury.get(BodyRegion.LEFT_LEG).isFractured()) {
            BoneHealing.healPass(injury, micro,
                    PROGRESS_PER_PASS, CALCIUM_PER_PROGRESS, VITAMIN_D_PER_PROGRESS);
            consolidation++;
            assertTrue(consolidation < 100_000, "the consolidation half must converge");
        }

        assertTrue(callus >= 450 && callus <= 550,
                "the callus half is the fast half, got " + callus);
        assertTrue(consolidation > 3.5 * callus && consolidation < 4.5 * callus,
                "consolidation must run about 4x the callus rate, got "
                        + callus + " then " + consolidation);
    }

    @Test
    @DisplayName("a full union costs exactly the configured materials, to the last digit")
    void aUnionCostsItsConfiguredMaterials() {
        // The number the balance pass reasons about: one unit of union at the configured price.
        // The tolerance is 1e-9 rather than 1e-6 because the accumulator is a float and the
        // union pass is clamped — charging the aimed progress would bill a bone for union it
        // never stored.
        Injury injury = brokenAndSplinted(BodyRegion.LEFT_LEG);
        Micronutrients micro = materialsWith(1000.0, 0.015);

        healUntilUnion(injury, micro);

        assertEquals(1000.0 - CALCIUM_PER_PROGRESS, micro.get(Micronutrient.CALCIUM), 1.0E-9);
        assertEquals(0.015 - VITAMIN_D_PER_PROGRESS, micro.get(Micronutrient.VITAMIN_D), 1.0E-12);
        assertTrue(micro.get(Micronutrient.CALCIUM) > 0,
                "a full store must be able to cover a fracture, with room for the next one");
    }

    @Test
    @DisplayName("bone repair and tissue repair are separate passes over different stores")
    void fracturesAndTissueAreDifferentPasses() {
        // A broken leg must not block the soft-tissue repair of the rest of the body, and
        // soft-tissue repair must touch neither the fracture nor its health.
        Injury injury = new Injury();
        injury.get(BodyRegion.LEFT_LEG).setHealth(0f);
        injury.get(BodyRegion.LEFT_LEG).setFractured(true);
        injury.get(BodyRegion.LEFT_LEG).setSplinted(true);
        injury.get(BodyRegion.HEAD).setHealth(1f);
        Nutrition nutrition = proteinWith(1000);
        Micronutrients micro = materialsWith(1000.0, 0.015);

        float soft = TissueRepair.healPass(injury, nutrition, 0.05, 0.8);
        float bone = BoneHealing.healPass(injury, micro,
                PROGRESS_PER_PASS, CALCIUM_PER_PROGRESS, VITAMIN_D_PER_PROGRESS);

        assertEquals(0.05f, soft, EPS, "the head still repairs while the leg is broken");
        assertEquals(0f, bone, EPS, "the first bone pass has not united, so it reports nothing");
        assertEquals(1.05f, injury.get(BodyRegion.HEAD).getHealth(), EPS);
        assertEquals(0f, injury.get(BodyRegion.LEFT_LEG).getHealth(), EPS,
                "soft-tissue repair must not touch the fractured region at all");
        assertTrue(injury.get(BodyRegion.LEFT_LEG).getFractureHealing() > 0f,
                "but the fracture is advancing");
    }

    @Test
    @DisplayName("an empty limb that is not broken is not this pass's business")
    void anUnfracturedRegionIsLeftAlone() {
        Injury injury = new Injury();
        injury.get(BodyRegion.LEFT_LEG).setHealth(0f);
        Micronutrients micro = materialsWith(1000.0, 0.015);

        assertEquals(0f, BoneHealing.healPass(injury, micro,
                PROGRESS_PER_PASS, CALCIUM_PER_PROGRESS, VITAMIN_D_PER_PROGRESS), EPS);
        assertEquals(1000.0, micro.get(Micronutrient.CALCIUM), 1.0E-9);
    }

    @Test
    @DisplayName("a zero progress rate disables fracture healing outright")
    void zeroRateIsANoOp() {
        Injury injury = brokenAndSplinted(BodyRegion.LEFT_LEG);
        Micronutrients micro = materialsWith(1000.0, 0.015);

        assertEquals(0f, BoneHealing.healPass(injury, micro,
                0.0, CALCIUM_PER_PROGRESS, VITAMIN_D_PER_PROGRESS), EPS);
        assertEquals(0f, injury.get(BodyRegion.LEFT_LEG).getFractureHealing(), EPS);
        assertEquals(1000.0, micro.get(Micronutrient.CALCIUM), 1.0E-9);
    }

    @Test
    @DisplayName("the derived callus rate honours the union time it was configured for")
    void progressPerPassForHitsTheIntendedDuration() {
        // The conversion must not silently disagree with the curve: TOTAL_WORK units of work
        // at the derived rate must exhaust in exactly the configured number of passes,
        // whatever the curve does to any individual half of them.
        for (double hours : new double[] {0.5, 1.0, 24.0}) {
            double rate = BoneHealing.progressPerPassFor(hours, 1.0);
            double passes = BoneHealing.TOTAL_WORK / rate;
            assertEquals(hours * 3600.0, passes, 1.0E-6, hours + " hours of one-second passes");
        }
    }
}
