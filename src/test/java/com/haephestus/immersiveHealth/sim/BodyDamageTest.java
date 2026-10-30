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
    @DisplayName("the flesh pools are pinned, because the mirror's denominator depends on them")
    void aggregateTotalIsPinned() {
        // Pinned to a constant rather than derived, on purpose. Since D-081 the pools are
        // sized for the clinical model, NOT to vanilla's 20 — the bar is proportional
        // (BodyMirror scales by aggregateMax). If these shares drift, every on-screen
        // fraction drifts with them and nothing crashes. The sum has to be asserted
        // explicitly to fail loudly instead.
        //
        // 10 + 15 + 8 x 4 = 57. A maimed limb therefore leaves 49, which is the number
        // the panel reads. The bone pools are pinned separately (see the bone tests).
        assertEquals(57f, new Injury().getAggregateMaxHealth(), EPS,
                "the six flesh pools must sum to the pinned 57 HP");
        float boneSum = 0f;
        for (BodyRegion region : BodyRegion.values()) {
            boneSum += new Injury().get(region).getBoneMaxHealth();
        }
        assertEquals(38f, boneSum, EPS, "the six bone pools must sum to the pinned 38");
    }

    @Test
    @DisplayName("a maimed limb leaves 49 of 57 — out of the aggregate, alive")
    void destroyedLimbLeavesSeventeenAndAHalf() {
        Injury injury = new Injury();
        BodyDamage.apply(injury, BodyRegion.LEFT_LEG,
                injury.get(BodyRegion.LEFT_LEG).getHealth(), DamageProfile.NONE);

        assertEquals(49f, injury.getAggregateHealth(), EPS,
                "a limb whose flesh is gone contributes nothing: 57 - 8");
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
    @DisplayName("zeroing a limb's flesh MAIMS it — no fracture, no death")
    void limbAtZeroFracturesAndLives() {
        Injury injury = new Injury();
        float damage = injury.get(BodyRegion.LEFT_LEG).getHealth();

        BodyDamage.Result result =
                BodyDamage.apply(injury, BodyRegion.LEFT_LEG, damage, DamageProfile.NONE);

        assertFalse(result.isLethal());
        assertFalse(result.isFractured(),
                "flesh running out must not break anything (D-081): the bone is a separate pool");
        assertTrue(result.isMaimed());
        assertTrue(injury.get(BodyRegion.LEFT_LEG).isMaimed(BodyRegion.LEFT_LEG));
        assertFalse(injury.isDead());
        // And the bone is untouched by a flesh-only profile.
        assertTrue(injury.get(BodyRegion.LEFT_LEG).isBoneIntact());
    }

    @Test
    @DisplayName("zeroing a limb's BONE fractures it — flesh intact or not")
    void boneAtZeroFractures() {
        Injury injury = new Injury();
        float boneMax = injury.get(BodyRegion.LEFT_LEG).getBoneMaxHealth();

        // A BLUNT hit with most of its force in the skeleton, taking the bone to zero in
        // one blow while leaving most of the flesh: the anvil-on-the-leg case.
        DamageProfile crushing = DamageProfile.of(WoundType.BLUNT, 0.5f, 1.0f, "t");
        BodyDamage.Result result =
                BodyDamage.apply(injury, BodyRegion.LEFT_LEG, boneMax, crushing);

        assertFalse(result.isLethal());
        assertTrue(result.isFractured(), "bone zero is bone zero, wherever it happens");
        assertTrue(injury.get(BodyRegion.LEFT_LEG).isFractured());
        assertFalse(injury.isDead());
        assertTrue(injury.get(BodyRegion.LEFT_LEG).getHealth() > 0f,
                "the flesh outlived the bone — the old model could not say this");
    }

    @Test
    @DisplayName("a vital region's bone can fracture without killing — the ribs, the skull")
    void vitalBoneFractureIsNotDeath() {
        Injury injury = new Injury();
        float ribMax = injury.get(BodyRegion.CHEST).getBoneMaxHealth();

        DamageProfile crushing = DamageProfile.of(WoundType.BLUNT, 0.5f, 1.0f, "t");
        BodyDamage.Result result =
                BodyDamage.apply(injury, BodyRegion.CHEST, ribMax, crushing);

        assertFalse(result.isLethal(), "broken ribs are not death");
        assertTrue(injury.get(BodyRegion.CHEST).isFractured());
        assertFalse(injury.isDead());
        assertTrue(injury.get(BodyRegion.CHEST).getHealth() > 0f);
    }

    @Test
    @DisplayName("one blow carrying most of the skull's bone is lethal — the skull exception")
    void skullException() {
        Injury injury = new Injury();
        float skullMax = injury.get(BodyRegion.HEAD).getBoneMaxHealth();

        // Just under the exception: cracks the skull, does not kill.
        DamageProfile crushing = DamageProfile.of(WoundType.BLUNT, 0.5f, 1.0f, "t");
        BodyDamage.Result cracked =
                BodyDamage.apply(injury, BodyRegion.HEAD, skullMax * BodyDamage.SKULL_FATAL_FRACTION - 0.01f, crushing);
        assertFalse(cracked.isLethal(), "a cracked skull is a concussion, not a death");

        injury.healAll();

        // At the threshold: the one impact that kills through an intact brain pan.
        BodyDamage.Result fatal =
                BodyDamage.apply(injury, BodyRegion.HEAD, skullMax * BodyDamage.SKULL_FATAL_FRACTION, crushing);
        assertTrue(fatal.isLethal(),
                "a single blow carrying 2/3 of the skull's bone is the lethal exception");
        // Death itself is the event layer's job (it reads Result.isLethal and hurts the
        // player) — the capability's derived isDead() only knows vital flesh at zero,
        // and the skull exception deliberately leaves the flesh standing.
        assertFalse(injury.isDead(),
                "the skull exception kills through the Result, not through the pools");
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
        assertEquals(injury.get(BodyRegion.HEAD).getMaxHealth(),
                injury.get(BodyRegion.HEAD).getHealth(), EPS,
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
        // A hit that empties the flesh AND the bone: maimed and fractured at once, which
        // is exactly the state a deep copy has to carry faithfully.
        BodyDamage.apply(source, BodyRegion.RIGHT_LEG, 50f,
                DamageProfile.of(WoundType.PUNCTURE, 1f, 1.0f, "t"));

        Injury target = new Injury();
        target.copyFrom(source);

        assertTrue(target.get(BodyRegion.RIGHT_LEG).isFractured());
        // NOT maimed: maimed requires an intact bone (a shattered limb is a fracture,
        // not a maim — the two are mutually exclusive by definition), and this hit
        // emptied the bone too.
        assertFalse(target.get(BodyRegion.RIGHT_LEG).isMaimed(BodyRegion.RIGHT_LEG));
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
        // Maim the leg first (flesh gone, bone whole under D-081), then freeze it.
        BodyDamage.apply(injury, BodyRegion.LEFT_LEG, 999f, DamageProfile.NONE);
        assertTrue(injury.get(BodyRegion.LEFT_LEG).isMaimed(BodyRegion.LEFT_LEG));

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

    // ---- bleeding: a magnitude set at the hit ----

    @Test
    @DisplayName("a bleeding wound sets the region's bleed from the hit severity")
    void bleedingWoundSetsBleed() {
        Injury injury = new Injury();
        // 2 HP into a 10 HP HEAD, CUT at scale 1.0: wound severity 0.2, bleed factor 1.0.
        BodyDamage.apply(injury, BodyRegion.HEAD, 2f, DamageProfile.of(WoundType.CUT, 1.0f, "t"));

        assertEquals(0.2f, injury.get(BodyRegion.HEAD).getBleeding(), EPS);
        assertTrue(injury.get(BodyRegion.HEAD).isBleeding());
    }

    @Test
    @DisplayName("a wound that does not bleed leaves the region dry")
    void nonBleedingWoundSetsNoBleed() {
        Injury injury = new Injury();
        BodyDamage.apply(injury, BodyRegion.CHEST, 3f,
                DamageProfile.of(WoundType.BURN, 1.0f, "t"));

        assertTrue(injury.get(BodyRegion.CHEST).hasWound(WoundType.BURN));
        assertFalse(injury.get(BodyRegion.CHEST).isBleeding());
    }

    @Test
    @DisplayName("a second wound on an already-bleeding region escalates it")
    void repeatedWoundsEscalateBleeding() {
        Injury injury = new Injury();
        DamageProfile cut = DamageProfile.of(WoundType.CUT, 1.0f, "t");

        BodyDamage.apply(injury, BodyRegion.LEFT_ARM, 1f, cut); // severity 0.4 of a 2.5 arm
        float first = injury.get(BodyRegion.LEFT_ARM).getBleeding();
        BodyDamage.apply(injury, BodyRegion.LEFT_ARM, 1f, cut);

        assertTrue(injury.get(BodyRegion.LEFT_ARM).getBleeding() > first,
                "another slash across a bleeding arm must open it further");
    }

    @Test
    @DisplayName("a light hit bleeds less than a heavy one")
    void bleedingScalesWithTheBite() {
        Injury light = new Injury();
        BodyDamage.apply(light, BodyRegion.CHEST, 1f, DamageProfile.of(WoundType.CUT, 1.0f, "t"));
        Injury heavy = new Injury();
        BodyDamage.apply(heavy, BodyRegion.CHEST, 5f, DamageProfile.of(WoundType.CUT, 1.0f, "t"));

        assertTrue(heavy.get(BodyRegion.CHEST).getBleeding()
                        > light.get(BodyRegion.CHEST).getBleeding(),
                "a bigger bite of the same region bleeds harder");
    }

    @Test
    @DisplayName("damage that leaves no wound (NONE) bleeds nothing")
    void noWoundBleedsNothing() {
        Injury injury = new Injury();
        BodyDamage.apply(injury, BodyRegion.CHEST, 3f, DamageProfile.NONE);
        assertFalse(injury.get(BodyRegion.CHEST).isBleeding());
    }

    @Test
    @DisplayName("healAll stops every bleed")
    void healAllStopsBleeding() {
        Injury injury = new Injury();
        BodyDamage.apply(injury, BodyRegion.LEFT_ARM, 2f,
                DamageProfile.of(WoundType.CUT, 1.0f, "t"));
        assertTrue(injury.get(BodyRegion.LEFT_ARM).isBleeding());

        injury.healAll();

        assertFalse(injury.get(BodyRegion.LEFT_ARM).isBleeding(),
                "a fully healed body is not bleeding");
    }

    @Test
    @DisplayName("copyFrom carries bleeding, and does not alias it")
    void bleedingIsCopied() {
        Injury source = new Injury();
        source.get(BodyRegion.LEFT_LEG).setBleeding(0.6f);

        Injury target = new Injury();
        target.copyFrom(source);
        assertEquals(0.6f, target.get(BodyRegion.LEFT_LEG).getBleeding(), EPS);

        target.get(BodyRegion.LEFT_LEG).setBleeding(0.1f);
        assertEquals(0.6f, source.get(BodyRegion.LEFT_LEG).getBleeding(), EPS,
                "mutating the copy must not touch the source");
    }
}
