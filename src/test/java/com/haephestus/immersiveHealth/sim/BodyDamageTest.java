package com.haephestus.immersiveHealth.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.Set;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.WoundType;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The damage model, tested without Minecraft.
 *
 * <p>These are the rules the whole mod rests on: which regions are lethal, what a
 * fracture does to the aggregate, and whether damage lands where it was aimed. If one
 * of these changes silently, every downstream feature inherits the change.
 */
class BodyDamageTest {

    private static final float EPS = 1.0E-4f;

    @Test
    @DisplayName("there are exactly six regions and they partition the declared total")
    void regionsPartitionTheDeclaredTotal() {
        Injury injury = new Injury();
        assertEquals(6, BodyRegion.values().length);

        float sum = 0f;
        for (BodyRegion region : BodyRegion.values()) {
            sum += injury.get(region).getMaxHealth();
        }
        assertEquals(injury.getAggregateMaxHealth(), sum, EPS);
    }

    @Test
    @DisplayName("the aggregate total is pinned, because the health bar depends on it")
    void aggregateTotalIsPinned() {
        // Pinned to a constant rather than derived, on purpose. Vanilla's bar is 20 HP,
        // so if these shares ever stop summing to 20 the player silently reads half a bar
        // (or a full bar with room to spare) and nothing crashes. The sum has to be
        // asserted explicitly to fail loudly instead.
        //
        // 4 + 6 + 2.5 x 4 = 20. A destroyed limb therefore leaves 17.5, which is the
        // number the spec actually wanted. See decision D-013.
        assertEquals(20f, new Injury().getAggregateMaxHealth(), EPS,
                "the six regions must partition exactly 20 HP, the vanilla bar");
    }

    @Test
    @DisplayName("a destroyed limb leaves 17.5 of 20, the figure the spec was written around")
    void destroyedLimbLeavesSeventeenAndAHalf() {
        Injury injury = new Injury();
        BodyDamage.apply(injury, BodyRegion.LEFT_LEG,
                injury.get(BodyRegion.LEFT_LEG).getHealth(), DamageProfile.NONE);

        assertEquals(17.5f, injury.getAggregateHealth(), EPS);
    }

    @Test
    @DisplayName("only HEAD and CHEST are vital")
    void onlyHeadAndChestAreVital() {
        assertTrue(BodyRegion.HEAD.isVital());
        assertTrue(BodyRegion.CHEST.isVital());
        for (BodyRegion region : BodyRegion.values()) {
            if (region != BodyRegion.HEAD && region != BodyRegion.CHEST) {
                assertFalse(region.isVital(), region + " must not be vital");
            }
        }
    }

    @Test
    @DisplayName("zeroing a vital region is lethal")
    void vitalRegionAtZeroIsLethal() {
        Injury injury = new Injury();
        float damage = injury.get(BodyRegion.HEAD).getHealth();

        BodyDamage.Result result =
                BodyDamage.apply(injury, BodyRegion.HEAD, damage, DamageProfile.NONE);

        assertTrue(result.isLethal());
        assertFalse(result.isFractured());
        assertTrue(injury.isDead());
    }

    @Test
    @DisplayName("zeroing a limb fractures it and does NOT kill")
    void limbAtZeroFracturesAndLives() {
        Injury injury = new Injury();
        float damage = injury.get(BodyRegion.LEFT_LEG).getHealth();

        BodyDamage.Result result =
                BodyDamage.apply(injury, BodyRegion.LEFT_LEG, damage, DamageProfile.NONE);

        assertFalse(result.isLethal());
        assertTrue(result.isFractured());
        assertTrue(injury.get(BodyRegion.LEFT_LEG).isFractured());
        assertFalse(injury.isDead());
    }

    @Test
    @DisplayName("a fractured limb drops out of the aggregate entirely")
    void fracturedLimbLeavesTheAggregate() {
        Injury injury = new Injury();
        float before = injury.getAggregateHealth();

        BodyDamage.apply(injury, BodyRegion.RIGHT_ARM,
                injury.get(BodyRegion.RIGHT_ARM).getHealth(), DamageProfile.NONE);

        float limbMax = injury.get(BodyRegion.RIGHT_ARM).getMaxHealth();
        float after = injury.getAggregateHealth();
        assertEquals(before - limbMax, after, EPS,
                "a destroyed limb removes its own max health from the aggregate");
        assertTrue(after < before);
    }

    @Test
    @DisplayName("overkill is wasted, not redistributed")
    void overkillIsNotRedistributed() {
        Injury injury = new Injury();
        float chestBefore = injury.get(BodyRegion.CHEST).getHealth();
        float chestMax = injury.get(BodyRegion.CHEST).getMaxHealth();
        float armBefore = injury.get(BodyRegion.LEFT_ARM).getHealth();

        // A hit far exceeding the chest's whole pool. The arm must be untouched.
        BodyDamage.apply(injury, BodyRegion.CHEST, chestMax * 4f, DamageProfile.NONE);

        assertTrue(chestBefore > 0f);
        assertEquals(0f, injury.get(BodyRegion.CHEST).getHealth(), EPS);
        assertEquals(armBefore, injury.get(BodyRegion.LEFT_ARM).getHealth(), EPS,
                "overkill into the chest must not splash onto an arm");
        assertFalse(injury.get(BodyRegion.LEFT_ARM).isWounded());
    }

    @Test
    @DisplayName("a wounding profile records the wound; NONE does not")
    void woundsAreRecordedByProfile() {
        Injury cut = new Injury();
        BodyDamage.apply(cut, BodyRegion.HEAD, 2f, DamageProfile.of(WoundType.CUT, 0.9f, "test"));
        assertTrue(cut.get(BodyRegion.HEAD).hasWound(WoundType.CUT));

        Injury clean = new Injury();
        BodyDamage.apply(clean, BodyRegion.HEAD, 2f, DamageProfile.NONE);
        assertFalse(clean.get(BodyRegion.HEAD).isWounded());
    }

    @Test
    @DisplayName("a bigger bite of the same region wounds harder than a nick")
    void woundSeverityScalesWithFractionOfRegion() {
        DamageProfile profile = DamageProfile.of(WoundType.CUT, 1.0f, "test");

        Injury grazed = new Injury();
        BodyDamage.Result graze = BodyDamage.apply(grazed, BodyRegion.HEAD, 0.5f, profile);
        float grazeSeverity = BodyDamage.woundSeverity(graze, profile);

        Injury deep = new Injury();
        BodyDamage.Result deepCut = BodyDamage.apply(deep, BodyRegion.HEAD, 2f, profile);
        float deepSeverity = BodyDamage.woundSeverity(deepCut, profile);

        assertTrue(deepSeverity > grazeSeverity,
                "2 HP into a 4 HP region should wound harder than 0.5 HP: "
                        + deepSeverity + " vs " + grazeSeverity);
        assertTrue(grazeSeverity >= 0f && deepSeverity <= 1f);
        assertFalse(graze.isLethal(), "severity must be measurable without killing");
        assertFalse(deepCut.isLethal());
    }

    @Test
    @DisplayName("region health never goes negative or above max")
    void healthStaysClamped() {
        Injury injury = new Injury();

        BodyDamage.apply(injury, BodyRegion.HEAD, 999f, DamageProfile.NONE);
        assertEquals(0f, injury.get(BodyRegion.HEAD).getHealth(), EPS);

        injury.healAll();
        BodyDamage.apply(injury, BodyRegion.HEAD, -50f, DamageProfile.NONE);
        assertEquals(4f, injury.get(BodyRegion.HEAD).getHealth(), EPS,
                "negative damage must not heal above max");
    }

    @Test
    @DisplayName("healAll restores a fully broken body")
    void healAllRestoresEverything() {
        Injury injury = new Injury();

        BodyDamage.apply(injury, BodyRegion.LEFT_LEG, 50f, DamageProfile.of(WoundType.BLUNT, 1f, "t"));
        BodyDamage.apply(injury, BodyRegion.HEAD, 50f, DamageProfile.of(WoundType.CUT, 1f, "t"));
        assertTrue(injury.isDead());

        injury.healAll();

        assertFalse(injury.isDead());
        assertEquals(injury.getAggregateMaxHealth(), injury.getAggregateHealth(), EPS);
        for (BodyRegion region : BodyRegion.values()) {
            assertFalse(injury.get(region).isFractured(), region + " still fractured");
            assertFalse(injury.get(region).isWounded(), region + " still wounded");
        }
    }

    @Test
    @DisplayName("copyFrom is a deep copy, not an alias")
    void copyFromDoesNotAlias() {
        Injury source = new Injury();
        BodyDamage.apply(source, BodyRegion.RIGHT_LEG, 50f,
                DamageProfile.of(WoundType.PUNCTURE, 1f, "t"));

        Injury target = new Injury();
        target.copyFrom(source);

        assertTrue(target.get(BodyRegion.RIGHT_LEG).isFractured());
        assertTrue(target.get(BodyRegion.RIGHT_LEG).hasWound(WoundType.PUNCTURE));

        target.get(BodyRegion.RIGHT_LEG).addWound(WoundType.BURN);
        assertFalse(source.get(BodyRegion.RIGHT_LEG).hasWound(WoundType.BURN),
                "mutating the copy must not affect the source");
    }

    @Test
    @DisplayName("copyFrom carries cold across, and a full heal clears it")
    void coldIsCopiedAndCleared() {
        Injury source = new Injury();
        source.get(BodyRegion.LEFT_LEG).setColdExposure(2f);

        Injury target = new Injury();
        target.copyFrom(source);
        assertEquals(2f, target.get(BodyRegion.LEFT_LEG).getColdExposure(), EPS);

        target.healAll();
        assertEquals(0f, target.get(BodyRegion.LEFT_LEG).getColdExposure(), EPS,
                "a full heal that leaves the region frozen would strand the player");
    }

    // ---- freezing: cold stacks before it bites ----

    @Test
    @DisplayName("cold alone does not wound; it accumulates")
    void coldAccumulatesWithoutWounding() {
        Injury injury = new Injury();
        Injury.RegionState chest = injury.get(BodyRegion.CHEST);
        DamageProfile cold = DamageProfile.cold(0.5f, "is_freezing");

        BodyDamage.Result first =
                BodyDamage.apply(injury, BodyRegion.CHEST, 1f, cold);

        assertTrue(chest.getColdExposure() > 0f, "a freezing hit must bank cold");
        assertFalse(chest.hasWound(WoundType.FROSTBITE));
        assertFalse(first.isFrostbiteTriggered());
        assertFalse(first.getWounds().contains(WoundType.FROSTBITE));
        assertTrue(first.getColdBefore() < first.getColdAfter(),
                "the result must report the cold it banked, not just the region state");
    }

    @Test
    @DisplayName("enough stacked cold turns into frostbite, exactly once")
    void coldStacksIntoFrostbite() {
        Injury injury = new Injury();
        Injury.RegionState chest = injury.get(BodyRegion.CHEST);
        DamageProfile cold = DamageProfile.cold(0.5f, "is_freezing");

        // 0.5 exposure per hit against a 6 HP chest: 0.5 * (1/6) per hit, so this needs
        // a lot of hits to reach the threshold. Set the bank directly to the edge instead
        // so the test asserts the RULE rather than the calibration constant.
        chest.setColdExposure(BodyDamage.FROSTBITE_THRESHOLD - 0.01f);

        BodyDamage.Result result = BodyDamage.apply(injury, BodyRegion.CHEST, 1f, cold);

        assertTrue(result.isFrostbiteTriggered());
        assertTrue(chest.hasWound(WoundType.FROSTBITE));

        // Stacking further must not keep re-triggering the same event; the wound is
        // already there.
        BodyDamage.Result again = BodyDamage.apply(injury, BodyRegion.CHEST, 1f, cold);
        assertFalse(again.isFrostbiteTriggered(),
                "frostbite is one event, not one per hit once you have it");
    }

    @Test
    @DisplayName("cold that lands on a region with no health left banks nothing")
    void coldOnDestroyedRegionBanksNothing() {
        Injury injury = new Injury();
        // Break the leg first, then freeze it.
        BodyDamage.apply(injury, BodyRegion.LEFT_LEG, 999f, DamageProfile.NONE);
        assertTrue(injury.get(BodyRegion.LEFT_LEG).isFractured());

        BodyDamage.apply(injury, BodyRegion.LEFT_LEG, 1f, DamageProfile.cold(1f, "is_freezing"));

        assertEquals(0f, injury.get(BodyRegion.LEFT_LEG).getColdExposure(), EPS,
                "there is no tissue left to freeze");
    }

    @Test
    @DisplayName("a bigger freezing hit builds cold faster than a graze")
    void coldScalesWithTheBite() {
        Injury grazed = new Injury();
        BodyDamage.apply(grazed, BodyRegion.HEAD, 0.5f, DamageProfile.cold(1f, "c"));
        BodyDamage.apply(grazed, BodyRegion.HEAD, 0.5f, DamageProfile.cold(1f, "c"));

        Injury soaked = new Injury();
        BodyDamage.apply(soaked, BodyRegion.HEAD, 2f, DamageProfile.cold(1f, "c"));

        assertTrue(soaked.get(BodyRegion.HEAD).getColdExposure()
                        > grazed.get(BodyRegion.HEAD).getColdExposure(),
                "one hard freeze must bank more than two grazes");
    }

    // ---- lightning: two wounds, one instant ----

    @Test
    @DisplayName("lightning burns and wrecks the nerves in the same hit")
    void lightningWoundsTwice() {
        Injury injury = new Injury();
        DamageProfile bolt = DamageProfile.of(
                EnumSet.of(WoundType.BURN, WoundType.NEUROLOGICAL), 0.9f, "is_lightning");

        BodyDamage.Result result = BodyDamage.apply(injury, BodyRegion.CHEST, 1f, bolt);

        Injury.RegionState chest = injury.get(BodyRegion.CHEST);
        assertTrue(chest.hasWound(WoundType.BURN));
        assertTrue(chest.hasWound(WoundType.NEUROLOGICAL),
                "lightning must leave neurological damage, not just a burn");
        assertEquals(2, result.getWounds().size());
    }

    @Test
    @DisplayName("a profile's wound set is immutable once built")
    void profileWoundsCannotBeMutatedFromOutside() {
        Set<WoundType> source = EnumSet.of(WoundType.BURN);
        DamageProfile profile = DamageProfile.of(source, 1f, "t");

        source.add(WoundType.PUNCTURE);

        assertEquals(1, profile.getWounds().size(),
                "the profile must copy the caller's set, not alias it");
        assertThrows(UnsupportedOperationException.class,
                () -> profile.getWounds().add(WoundType.CUT),
                "the exposed set must not be modifiable");
    }
}
