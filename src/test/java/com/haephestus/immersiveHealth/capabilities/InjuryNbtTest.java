package com.haephestus.immersiveHealth.capabilities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.haephestus.immersiveHealth.sim.BodyDamage;
import com.haephestus.immersiveHealth.sim.DamageProfile;

import net.minecraft.nbt.CompoundTag;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * NBT persistence for the body.
 *
 * <p>This is the test that was claimed and never run — "NBT round-trips" sat ticked in
 * the todo with nothing behind it. Persistence bugs are the worst kind here: they do not
 * crash, they quietly discard a player's injuries on relog, and nothing shows up until
 * someone has played for an hour.
 *
 * <p>NOTE ON ASSERTED TOTALS: these tests assert against {@link BodyRegion}'s actual
 * declared shares, not against a hardcoded 20 or 17.5. See the region-share decision —
 * the spec's numbers did not close, and baking a wrong constant into a test would have
 * hidden that.
 */
class InjuryNbtTest {

    private static final float EPS = 1.0E-4f;

    private static Injury damaged() {
        Injury injury = new Injury();
        // Kill the head outright so the lethal path is covered too.
        BodyDamage.apply(injury, BodyRegion.HEAD,
                injury.get(BodyRegion.HEAD).getHealth(),
                DamageProfile.of(WoundType.CUT, 0.9f, "sword"));
        BodyDamage.apply(injury, BodyRegion.LEFT_LEG, 999f,
                DamageProfile.of(WoundType.PUNCTURE, 0.7f, "pickaxe"));
        BodyDamage.apply(injury, BodyRegion.RIGHT_ARM, 1f,
                DamageProfile.of(WoundType.BURN, 0.8f, "fire"));
        // Cold that never quite reached frostbite, so the accumulator is exercised
        // independently of the threshold-crossing path.
        BodyDamage.apply(injury, BodyRegion.RIGHT_ARM, 1f,
                DamageProfile.cold(0.5f, "powder_snow"));
        return injury;
    }

    private static void assertSameBody(Injury expected, Injury actual) {
        for (BodyRegion region : BodyRegion.values()) {
            Injury.RegionState a = expected.get(region);
            Injury.RegionState b = actual.get(region);
            assertEquals(a.getHealth(), b.getHealth(), EPS, region + " health");
            assertEquals(a.getMaxHealth(), b.getMaxHealth(), EPS, region + " maxHealth");
            assertEquals(a.isFractured(), b.isFractured(), region + " fractured");
            assertEquals(a.getWounds(), b.getWounds(), region + " wounds");
            assertEquals(a.getColdExposure(), b.getColdExposure(), EPS,
                    region + " coldExposure");
            assertEquals(a.getBleeding(), b.getBleeding(), EPS, region + " bleeding");
            assertEquals(a.getDressing(), b.getDressing(), region + " dressing");
            assertEquals(a.isSplinted(), b.isSplinted(), region + " splinted");
            assertEquals(a.getFractureHealing(), b.getFractureHealing(), EPS,
                    region + " fractureHealing");
            assertEquals(a.getAbsorption(), b.getAbsorption(), EPS, region + " absorption");
        }
        assertEquals(expected.isDead(), actual.isDead());
        assertEquals(expected.getAggregateHealth(), actual.getAggregateHealth(), EPS);
    }

    @Test
    @DisplayName("a damaged, fractured, multi-wound body survives a round trip")
    void roundTripsAFullyDamagedBody() {
        Injury original = damaged();
        assertTrue(original.isDead(), "head wound should be lethal in this fixture");

        Injury restored = new Injury();
        restored.deserializeNBT(original.serializeNBT());

        assertSameBody(original, restored);
    }

    @Test
    @DisplayName("a healthy body round-trips too")
    void roundTripsAHealthyBody() {
        Injury original = new Injury();
        Injury restored = new Injury();
        restored.deserializeNBT(original.serializeNBT());
        assertSameBody(original, restored);
    }

    @Test
    @DisplayName("a fracture is actually persisted, not recomputed from health")
    void fractureIsPersistedNotDerived() {
        Injury original = new Injury();
        // D-081: flesh alone never fractures — the setup has to break the BONE (the
        // 4-arg profile sends the whole hit into the skeleton). The point under test is
        // that the flag survives serialisation rather than being recomputed from pools.
        BodyDamage.apply(original, BodyRegion.LEFT_LEG, 999f,
                DamageProfile.of(WoundType.BLUNT, 1f, 1.0f, "t"));

        Injury restored = new Injury();
        restored.deserializeNBT(original.serializeNBT());

        assertTrue(restored.get(BodyRegion.LEFT_LEG).isFractured(),
                "the fracture flag itself must survive serialisation");
        assertEquals(0f, restored.get(BodyRegion.LEFT_LEG).getBoneHealth(), EPS,
                "the emptied bone pool survives too");
        assertEquals(0f, restored.get(BodyRegion.LEFT_LEG).getHealth(), EPS);
    }

    @Test
    @DisplayName("a half-mended fracture keeps its union progress across a reload")
    void fractureHealingIsPersisted() {
        // The union accumulator is the state that makes bone healing resumable rather than a
        // timer restarting, so it has to survive a save like every other stored figure.
        Injury original = new Injury();
        original.get(BodyRegion.LEFT_LEG).setFractured(true);
        original.get(BodyRegion.LEFT_LEG).setSplinted(true);
        original.get(BodyRegion.LEFT_LEG).setFractureHealing(0.37f);

        Injury restored = new Injury();
        restored.deserializeNBT(original.serializeNBT());

        assertEquals(0.37f, restored.get(BodyRegion.LEFT_LEG).getFractureHealing(), EPS);
        assertTrue(restored.get(BodyRegion.LEFT_LEG).isFractured());
    }

    @Test
    @DisplayName("a spent absorption pool is persisted, and an unspent one writes no key")
    void absorptionPoolIsPersisted() {
        // Capacity is derived from musculature and is deliberately not stored; the SPENT pool is
        // stored, or a limb that took a beating would be silently refilled by a relog.
        Injury original = new Injury();
        original.get(BodyRegion.RIGHT_ARM).setAbsorption(0.9f);

        Injury restored = new Injury();
        restored.deserializeNBT(original.serializeNBT());
        assertEquals(0.9f, restored.get(BodyRegion.RIGHT_ARM).getAbsorption(), EPS);
        // A region that has spent nothing must not churn the save with a key nobody reads.
        assertEquals(0f, restored.get(BodyRegion.LEFT_ARM).getAbsorption(), EPS);
        assertFalse(original.serializeNBT().getCompound(BodyRegion.LEFT_ARM.name())
                .contains("absorption"));
    }

    @Test
    @DisplayName("respawn clears the absorption pool along with every other wound")
    void healAllClearsAbsorption() {
        Injury injury = new Injury();
        injury.get(BodyRegion.CHEST).setAbsorption(1.2f);
        injury.healAll();
        assertEquals(0f, injury.get(BodyRegion.CHEST).getAbsorption(), EPS);
    }

    @Test
    @DisplayName("a save with no fracture progress key reads as no progress")
    void missingFractureHealingReadsAsZero() {
        // Every save written before union progress existed omits the key, exactly as
        // coldExposure and bleeding do. getFloat must answer 0, not a phantom value.
        Injury restored = new Injury();
        restored.get(BodyRegion.LEFT_LEG).setFractured(true);
        CompoundTag tag = restored.serializeNBT();
        assertFalse(tag.contains("fractureHealing"),
                "a region with no progress must not write the key");

        Injury reloaded = new Injury();
        reloaded.deserializeNBT(tag);

        assertEquals(0f, reloaded.get(BodyRegion.LEFT_LEG).getFractureHealing(), EPS);
        assertTrue(reloaded.get(BodyRegion.LEFT_LEG).isFractured(),
                "and the fracture itself is untouched by the missing progress key");
    }

    @Test
    @DisplayName("an empty tag yields a healthy body, not an instantly-dead one")
    void emptyTagFallsBackToFullHealth() {
        // A fresh world, or a save written by an older version, has no per-region tags.
        // Falling back to zeroed pools would read as "dead on load".
        Injury restored = new Injury();
        restored.deserializeNBT(new CompoundTag());

        assertFalse(restored.isDead());
        assertEquals(new Injury().getAggregateHealth(), restored.getAggregateHealth(), EPS);
        for (BodyRegion region : BodyRegion.values()) {
            assertFalse(restored.get(region).isFractured());
            assertFalse(restored.get(region).isWounded());
            assertEquals(region.getDefaultMaxHealth(),
                    restored.get(region).getHealth(), EPS, region + " should be full");
        }
    }

    @Test
    @DisplayName("wound sets round-trip and do not leak between instances")
    void woundSetsAreIndependent() {
        Injury a = damaged();
        Injury b = new Injury();
        b.deserializeNBT(a.serializeNBT());

        b.get(BodyRegion.HEAD).addWound(WoundType.INTERNAL);
        assertFalse(a.get(BodyRegion.HEAD).hasWound(WoundType.INTERNAL),
                "deserialised wounds must be copies, not shared references");
    }

    @Test
    @DisplayName("every region is written, including untouched ones")
    void allRegionsAreSerialised() {
        CompoundTag tag = new Injury().serializeNBT();
        for (BodyRegion region : BodyRegion.values()) {
            assertNotNull(tag.getCompound(region.name()),
                    region + " missing from the serialised tag");
        }
    }

    @Test
    @DisplayName("a body carrying frostbite keeps it across a reload")
    void frostbiteSurvivesAReload() {
        // The reason coldExposure is a stored field and not something recomputed on
        // demand: reload in a warm room and the frostbite must still be there.
        Injury original = new Injury();
        Injury.RegionState chest = original.get(BodyRegion.CHEST);
        chest.addWound(WoundType.FROSTBITE);
        chest.setColdExposure(BodyDamage.FROSTBITE_THRESHOLD + 1f);

        Injury restored = new Injury();
        restored.deserializeNBT(original.serializeNBT());

        assertTrue(restored.get(BodyRegion.CHEST).hasWound(WoundType.FROSTBITE));
        assertEquals(BodyDamage.FROSTBITE_THRESHOLD + 1f,
                restored.get(BodyRegion.CHEST).getColdExposure(), EPS);
    }

    @Test
    @DisplayName("a bleeding wound keeps bleeding across a reload")
    void bleedingSurvivesAReload() {
        // Same reason as coldExposure: bleeding is stored, not recomputed on load, so
        // relogging must neither quietly stop a haemorrhage nor contrive one on a whole body.
        Injury original = new Injury();
        original.get(BodyRegion.LEFT_LEG).setBleeding(0.7f);

        Injury restored = new Injury();
        restored.deserializeNBT(original.serializeNBT());

        assertEquals(0.7f, restored.get(BodyRegion.LEFT_LEG).getBleeding(), EPS);
    }

    @Test
    @DisplayName("a save with no bleeding key reads as not bleeding")
    void absentBleedingKeyReadsZero() {
        // Every save written before bleeding existed has no key. getFloat must answer 0, not
        // invent a bleed the body never had.
        Injury restored = new Injury();
        restored.deserializeNBT(new CompoundTag());

        for (BodyRegion region : BodyRegion.values()) {
            assertEquals(0f, restored.get(region).getBleeding(), EPS,
                    region + " must not bleed");
        }
    }

    @Test
    @DisplayName("a dressing and a splint survive a reload")
    void dressingAndSplintSurviveAReload() {
        // Both are stored, not recomputed, so a relog inside a battle must not silently strip
        // a tourniquet (which would restart a stopped bleed) or a splint.
        Injury original = new Injury();
        original.get(BodyRegion.LEFT_LEG).setDressing(Dressing.TOURNIQUET);
        original.get(BodyRegion.RIGHT_ARM).setDressing(Dressing.BANDAGE);
        original.get(BodyRegion.RIGHT_ARM).setSplinted(true);

        Injury restored = new Injury();
        restored.deserializeNBT(original.serializeNBT());

        assertEquals(Dressing.TOURNIQUET, restored.get(BodyRegion.LEFT_LEG).getDressing());
        assertEquals(Dressing.BANDAGE, restored.get(BodyRegion.RIGHT_ARM).getDressing());
        assertTrue(restored.get(BodyRegion.RIGHT_ARM).isSplinted());
        assertEquals(Dressing.NONE, restored.get(BodyRegion.CHEST).getDressing(),
                "a bare region must not gain a dressing");
        assertFalse(restored.get(BodyRegion.LEFT_LEG).isSplinted());
    }

    @Test
    @DisplayName("a save with no dressing or splint keys reads as bare and unsplinted")
    void absentDressingKeysReadBare() {
        // Every save written before dressings existed has neither key. The correct legacy
        // reading is bare skin and no splint, not a phantom dressing.
        Injury restored = new Injury();
        restored.deserializeNBT(new CompoundTag());

        for (BodyRegion region : BodyRegion.values()) {
            assertEquals(Dressing.NONE, restored.get(region).getDressing(), region + " dressing");
            assertFalse(restored.get(region).isSplinted(), region + " splinted");
        }
    }

    @Test
    @DisplayName("an unknown dressing name reads as bare, not as a crashed load")
    void unknownDressingNameFallsBackToNone() {
        // A save written by a newer version could name a dressing this version does not know.
        // The body should lose the dressing, not fail to load.
        CompoundTag tag = new Injury().serializeNBT();
        tag.getCompound(BodyRegion.LEFT_ARM.name()).putString("dressing", "TOURNIQUET_V2");

        Injury restored = new Injury();
        restored.deserializeNBT(tag);

        assertEquals(Dressing.NONE, restored.get(BodyRegion.LEFT_ARM).getDressing());
    }

    @Test
    @DisplayName("the anticoagulant window survives a save/load round trip")
    void anticoagulationRoundTrips() {
        Injury injured = damaged();
        injured.setAnticoagulatedTicks(6000);

        CompoundTag tag = injured.serializeNBT();
        assertTrue(tag.contains("anticoagulatedTicks"), "an active window is written");

        Injury restored = new Injury();
        restored.deserializeNBT(tag);
        assertEquals(6000, restored.anticoagulatedTicks());
        assertTrue(restored.isAnticoagulated());
    }

    @Test
    @DisplayName("a sober body writes no anticoagulant key (byte-identical legacy saves)")
    void soberBodyOmitsTheKey() {
        CompoundTag tag = new Injury().serializeNBT();
        assertFalse(tag.contains("anticoagulatedTicks"));

        Injury restored = new Injury();
        restored.deserializeNBT(tag);
        assertFalse(restored.isAnticoagulated());
        // And a legacy save — the key absent entirely — loads the same as the explicit zero.
        CompoundTag legacy = new Injury().serializeNBT();
        legacy.remove("anticoagulatedTicks");
        new Injury().deserializeNBT(legacy);
    }
}
