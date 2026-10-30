package com.haephestus.immersiveHealth.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.Nutrition;
import com.haephestus.immersiveHealth.capabilities.WoundType;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Protein-gated tissue repair, tested without Minecraft.
 *
 * <p>This is the mechanism that replaces every instant-heal item in the game (D-007), and
 * it is the one place where "the regions changed" and "the health bar was told" can drift
 * apart. The first test here exists specifically to pin that bug.
 */
class TissueRepairTest {

    private static final float EPS = 1.0E-4f;

    /** The shipped config defaults, restated so a config change shows up as a test change. */
    private static final double HP_PER_PASS = 0.05;
    private static final double PROTEIN_PER_HP = 0.8;
    private static final double SPEND_PER_REGION = HP_PER_PASS * PROTEIN_PER_HP; // 0.04 g

    private static Nutrition nutritionWith(double protein) {
        Nutrition n = new Nutrition();
        // setProtein clamps to the pool, so an "effectively unlimited" test pool has to
        // raise the pool first — otherwise setProtein(1000) silently becomes 120 and the
        // test is asserting against a number it never asked for.
        n.setMaxProtein(Math.max(Nutrition.DEFAULT_MAX_PROTEIN, protein));
        n.setProtein(protein);
        return n;
    }

    private static Injury withDamaged(BodyRegion region, float health) {
        Injury injury = new Injury();
        injury.get(region).setHealth(health);
        return injury;
    }

    private static Injury everyRegionAt(float health) {
        Injury injury = new Injury();
        for (BodyRegion region : BodyRegion.values()) {
            injury.get(region).setHealth(health);
        }
        return injury;
    }

    @Test
    @DisplayName("a pass that runs dry on protein still reports what it healed")
    void aStarvedPassStillReportsItsHealing() {
        // THE REGRESSION. The repair used to live in a private method on the event class,
        // which signalled "I changed something" through a local `healed` flag and then
        // RETURNED when protein ran dry — past the caller that syncs the vanilla mirror.
        // The region was already mutated, the bar was never told, and because the top of
        // the next pass bailed on `protein <= 0` the two never re-converged. Nothing
        // crashed; the bar just quietly read low forever.
        //
        // The fix is structural, not defensive: healPass RETURNS the amount healed, so
        // there is no flag for a loop to strand. This test is that guarantee.
        Injury injury = withDamaged(BodyRegion.HEAD, 1.0f);
        Nutrition nutrition = nutritionWith(0.02); // half of one region's charge

        float healed = TissueRepair.healPass(injury, nutrition, HP_PER_PASS, PROTEIN_PER_HP);

        assertTrue(healed > 0f,
                "a partial-protein pass repaired tissue, so it must report it — otherwise "
                        + "the caller skips the mirror and the bar drifts permanently");
        assertEquals(0.025f, healed, EPS, "half a charge buys half the HP");
        assertEquals(1.025f, injury.get(BodyRegion.HEAD).getHealth(), EPS);
        assertEquals(0.0, nutrition.getProtein(), 1.0E-9, "protein is spent, not merely checked");
    }

    @Test
    @DisplayName("protein running out part-way through the regions still returns the total")
    void exhaustionMidPassStillReturnsATotal() {
        // Enough for two full charges and half of a third, against three damaged regions.
        Injury injury = everyRegionAt(1.0f);
        Nutrition nutrition = nutritionWith(SPEND_PER_REGION * 2 + SPEND_PER_REGION / 2);

        float healed = TissueRepair.healPass(injury, nutrition, HP_PER_PASS, PROTEIN_PER_HP);

        // HEAD, CHEST and LEFT_ARM each get charged; the pool dies during the third.
        assertEquals(0.05f * 2 + 0.025f, healed, EPS, "two full repairs plus a partial one");
        assertEquals(1.05f, injury.get(BodyRegion.HEAD).getHealth(), EPS);
        assertEquals(1.05f, injury.get(BodyRegion.CHEST).getHealth(), EPS);
        assertEquals(1.025f, injury.get(BodyRegion.LEFT_ARM).getHealth(), EPS,
                "the region the pool ran out on still gets its partial repair");
        assertEquals(0.0, nutrition.getProtein(), 1.0E-9);
    }

    @Test
    @DisplayName("a broken leg is not repaired")
    void fracturesAreNotRepaired() {
        // Fracture healing is its own feature with its own curve. A flat protein-gated
        // tick would heal a compound fracture as fast as a paper cut.
        Injury injury = withDamaged(BodyRegion.LEFT_LEG, 0f);
        injury.get(BodyRegion.LEFT_LEG).setFractured(true);
        Injury other = withDamaged(BodyRegion.HEAD, 1.0f);
        Nutrition nutrition = nutritionWith(1000);

        assertEquals(0f, TissueRepair.healPass(injury, nutrition, HP_PER_PASS, PROTEIN_PER_HP), EPS,
                "the fracture stays broken");
        assertEquals(1000.0, nutrition.getProtein(), 1.0E-9, "and is not charged for");

        assertTrue(TissueRepair.healPass(other, nutrition, HP_PER_PASS, PROTEIN_PER_HP) > 0f,
                "one broken limb must not stop every other region from healing");
    }

    @Test
    @DisplayName("an undamaged body costs nothing")
    void undamagedRegionsAreFree() {
        Injury injury = new Injury();
        Nutrition nutrition = nutritionWith(1000);

        assertEquals(0f, TissueRepair.healPass(injury, nutrition, HP_PER_PASS, PROTEIN_PER_HP), EPS);
        assertEquals(1000.0, nutrition.getProtein(), 1.0E-9,
                "nothing was repaired, so nothing was charged");
    }

    @Test
    @DisplayName("no protein means no repair")
    void noProteinMeansNoRepair() {
        Injury injury = withDamaged(BodyRegion.HEAD, 0.5f);
        Nutrition nutrition = nutritionWith(0.0);

        assertEquals(0f, TissueRepair.healPass(injury, nutrition, HP_PER_PASS, PROTEIN_PER_HP), EPS);
        assertEquals(0.5f, injury.get(BodyRegion.HEAD).getHealth(), EPS);
    }

    @Test
    @DisplayName("repair converges and never overshoots")
    void repairConvergesAndNeverOvershoots() {
        Injury injury = everyRegionAt(0f);
        Injury untouched = new Injury();
        Nutrition nutrition = nutritionWith(1000);

        int passes = 0;
        while (TissueRepair.healPass(injury, nutrition, HP_PER_PASS, PROTEIN_PER_HP) > 0f) {
            passes++;
            assertTrue(passes < 10_000, "repair must converge, not loop forever");
        }

        assertEquals(new Injury().getAggregateMaxHealth(), injury.getAggregateHealth(), 1.0E-3f,
                "a full body is reachable");
        for (BodyRegion region : BodyRegion.values()) {
            assertEquals(untouched.get(region).getMaxHealth(),
                    injury.get(region).getHealth(), EPS, region + " capped at its maximum");
        }
    }

    @Test
    @DisplayName("repairing a full body costs its HP x 0.8 g, over as many passes as the largest pool needs")
    void aFullRepairCostsSixteenGrams() {
        // The numbers the balance pass actually reasons about, measured rather than
        // asserted from arithmetic. Cost: aggregateMax x 0.8 g/HP against a 120 g pool —
        // the 20 HP body cost 16 g; D-081's 57 HP body costs 45.6 g. The economy scales
        // with the pools by construction, so the RATIO is what is pinned here.
        // Passes: healPass restores hpPerPass to EVERY damaged region each pass, so the
        // loop runs as long as the largest single pool needs (the old 6 HP chest gave
        // 120; D-081's 15 HP chest gives 300). Changing any of healHpPerPass,
        // proteinPerHp or maxProtein breaks this, which is the point — it makes the
        // economy a deliberate edit rather than a silent drift.
        Injury injury = everyRegionAt(0f);
        float totalHp = injury.getAggregateMaxHealth();
        float largestPool = 0f;
        for (BodyRegion region : BodyRegion.values()) {
            largestPool = Math.max(largestPool, injury.get(region).getMaxHealth());
        }
        Nutrition nutrition = nutritionWith(Nutrition.DEFAULT_MAX_PROTEIN);

        int passes = 0;
        while (TissueRepair.healPass(injury, nutrition, HP_PER_PASS, PROTEIN_PER_HP) > 0f) {
            passes++;
        }

        double spent = Nutrition.DEFAULT_MAX_PROTEIN - nutrition.getProtein();
        assertEquals(totalHp * PROTEIN_PER_HP, spent, 0.05,
                "0.8 g per HP of body, whatever the pools sum to");
        assertEquals((int) (largestPool / HP_PER_PASS), passes, 6,
                "the largest pool's fill time governs the whole-body repair");
        assertEquals(totalHp, injury.getAggregateHealth(), 1.0E-3f);
        assertTrue(nutrition.getProtein() > 0,
                "a full pool must cover more than one full repair, so one leaves plenty");
    }

    @Test
    @DisplayName("a region that fills up closes its wounds")
    void aRegionThatFillsClosesItsWounds() {
        Injury injury = withDamaged(BodyRegion.LEFT_ARM, 0f); // one pool's worth of passes
        injury.get(BodyRegion.LEFT_ARM).addWound(WoundType.CUT);
        injury.get(BodyRegion.LEFT_ARM).addWound(WoundType.PUNCTURE);
        assertTrue(injury.get(BodyRegion.LEFT_ARM).isWounded());

        Nutrition nutrition = nutritionWith(1000);
        int passes = 0;
        while (TissueRepair.healPass(injury, nutrition, HP_PER_PASS, PROTEIN_PER_HP) > 0f) {
            passes++;
        }

        assertEquals(injury.get(BodyRegion.LEFT_ARM).getMaxHealth(),
                injury.get(BodyRegion.LEFT_ARM).getHealth(), EPS);
        assertFalse(injury.get(BodyRegion.LEFT_ARM).isWounded(),
                "full health means intact tissue, so nothing is open any more");
    }

    @Test
    @DisplayName("a region that fills up stops bleeding")
    void aRegionThatFillsStopsBleeding() {
        // Bleeding is cleared on the same event the wound closes: full health is intact
        // tissue, and intact tissue cannot bleed. Left set, the region would keep draining the
        // body through a wound that no longer exists.
        Injury injury = withDamaged(BodyRegion.LEFT_ARM, 0f);
        injury.get(BodyRegion.LEFT_ARM).addWound(WoundType.CUT);
        injury.get(BodyRegion.LEFT_ARM).setBleeding(0.8f);

        Nutrition nutrition = nutritionWith(1000);
        int passes = 0;
        while (TissueRepair.healPass(injury, nutrition, HP_PER_PASS, PROTEIN_PER_HP) > 0f) {
            passes++;
        }

        assertEquals(0f, injury.get(BodyRegion.LEFT_ARM).getBleeding(), EPS,
                "a closed wound cannot bleed");
        assertEquals(injury.get(BodyRegion.LEFT_ARM).getMaxHealth(),
                injury.get(BodyRegion.LEFT_ARM).getHealth(), EPS);
    }

    @Test
    @DisplayName("a region still damaged keeps bleeding")
    void aDamagedRegionKeepsBleeding() {
        Injury injury = withDamaged(BodyRegion.HEAD, 1.0f); // max 4, far from full
        injury.get(BodyRegion.HEAD).addWound(WoundType.CUT);
        injury.get(BodyRegion.HEAD).setBleeding(0.5f);

        Nutrition nutrition = nutritionWith(1000);
        TissueRepair.healPass(injury, nutrition, HP_PER_PASS, PROTEIN_PER_HP);

        assertEquals(0.5f, injury.get(BodyRegion.HEAD).getBleeding(), EPS,
                "a wound that is still open is still bleeding");
    }

    @Test
    @DisplayName("wounds survive on a region that is only partly repaired")
    void woundsSurvivePartialRepair() {
        // The closing rule is tied to reaching full health, not to spending protein. A
        // wound is still open on a body that is still damaged.
        Injury injury = withDamaged(BodyRegion.HEAD, 1.0f); // max 4
        injury.get(BodyRegion.HEAD).addWound(WoundType.CUT);
        Nutrition nutrition = nutritionWith(1000);

        TissueRepair.healPass(injury, nutrition, HP_PER_PASS, PROTEIN_PER_HP);

        assertTrue(injury.get(BodyRegion.HEAD).isWounded());
        assertTrue(injury.get(BodyRegion.HEAD).getHealth() < injury.get(BodyRegion.HEAD).getMaxHealth());
    }

    @Test
    @DisplayName("damage that leaves no wound is still repairable")
    void unwoundedDamageStillRepairs() {
        // This is the load-bearing negative test. Gating repair on "has a wound" — the
        // obvious reading of the plan's gap — strands every source that classifies as
        // DamageProfile.NONE, because there is no wound to repair against and the HP is
        // therefore permanent. That includes starvation, drowning, poison, wither, magic,
        // the void, any config override set to NONE, and freezing below the frostbite
        // threshold (which banks cold exposure but wounds nothing).
        //
        // Pin it here so the gate is not added later by someone who has not enumerated
        // those five. See TissueRepair's class comment for the full argument and for what
        // would have to change first.
        Injury starved = withDamaged(BodyRegion.CHEST, 0f); // how starvation lands: no wound
        assertFalse(starved.get(BodyRegion.CHEST).isWounded());

        Nutrition nutrition = nutritionWith(1000);
        int passes = 0;
        while (TissueRepair.healPass(starved, nutrition, HP_PER_PASS, PROTEIN_PER_HP) > 0f) {
            passes++;
        }

        assertEquals(starved.get(BodyRegion.CHEST).getMaxHealth(),
                starved.get(BodyRegion.CHEST).getHealth(), EPS,
                "starvation damage must not be a permanent HP deficit");
    }

    @Test
    @DisplayName("a frozen region is repairable before it is frostbitten")
    void coldDamageIsRepairableBeforeFrostbite() {
        // The nastiest case for a wound gate, and the one that makes it perverse: cold
        // damage banks exposure and wounds nothing until BodyDamage.FROSTBITE_THRESHOLD, so
        // a wound gate would mean getting MORE hurt is what makes you healable.
        Injury chilled = withDamaged(BodyRegion.LEFT_LEG, 1.0f);
        chilled.get(BodyRegion.LEFT_LEG).setColdExposure(1.0f); // under the 3.0 threshold
        assertFalse(chilled.get(BodyRegion.LEFT_LEG).hasWound(WoundType.FROSTBITE));
        assertFalse(chilled.get(BodyRegion.LEFT_LEG).isWounded());

        Nutrition nutrition = nutritionWith(1000);
        int passes = 0;
        while (TissueRepair.healPass(chilled, nutrition, HP_PER_PASS, PROTEIN_PER_HP) > 0f) {
            passes++;
        }

        assertEquals(chilled.get(BodyRegion.LEFT_LEG).getMaxHealth(),
                chilled.get(BodyRegion.LEFT_LEG).getHealth(), EPS);
        assertEquals(1.0f, chilled.get(BodyRegion.LEFT_LEG).getColdExposure(), EPS,
                "repair does not rewarm — that is the body-temperature feature's job");
    }
}