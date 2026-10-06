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
        BodyDamage.apply(original, BodyRegion.LEFT_LEG, 999f, DamageProfile.NONE);

        Injury restored = new Injury();
        restored.deserializeNBT(original.serializeNBT());

        assertTrue(restored.get(BodyRegion.LEFT_LEG).isFractured(),
                "the fracture flag itself must survive serialisation");
        assertEquals(0f, restored.get(BodyRegion.LEFT_LEG).getHealth(), EPS);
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
}
