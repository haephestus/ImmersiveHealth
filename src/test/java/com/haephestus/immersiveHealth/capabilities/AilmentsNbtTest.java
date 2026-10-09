package com.haephestus.immersiveHealth.capabilities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.haephestus.immersiveHealth.sim.disease.Condition;
import com.haephestus.immersiveHealth.sim.disease.DiseaseRegistry;
import com.haephestus.immersiveHealth.sim.disease.conditions.Influenza;
import com.haephestus.immersiveHealth.sim.disease.conditions.WoundInfection;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * NBT persistence for the per-player disease state.
 *
 * <p>Same class of bug this project has already been bitten by with injuries: persistence failures
 * do not crash, they silently discard a player's condition on relog or reload, and nothing shows
 * up until someone has played for an hour. So the round trip is asserted field-by-field, including
 * the incubation countdown — if age and incubation did not survive, every disease in progress
 * would restart its timer on every relog.
 */
class AilmentsNbtTest {

    private static final double EPS = 1.0E-9;

    private static Ailments withARegionCase() {
        Ailments ailments = new Ailments();
        Condition condition = new Condition(new WoundInfection(), BodyRegion.LEFT_LEG, 0.7);
        condition.setAgeTicks(120);
        condition.setIncubationRemaining(300);
        ailments.state().add(condition);
        return ailments;
    }

    @Test
    @DisplayName("a regional case round-trips with severity, age and incubation intact")
    void roundTripsARegionalCase() {
        Ailments original = withARegionCase();

        Ailments restored = new Ailments();
        restored.deserializeNBT(original.serializeNBT());

        assertEquals(1, restored.state().size());
        Condition condition = restored.state().conditions().get(0);
        assertEquals("wound_infection", condition.disease().id());
        assertEquals(BodyRegion.LEFT_LEG, condition.region());
        assertEquals(0.7, condition.severity(), EPS);
        assertEquals(120, condition.ageTicks(), "age must survive, or progression resets");
        assertEquals(300, condition.incubationRemaining(),
                "incubation must survive, or every case re-incubates on relog");
    }

    @Test
    @DisplayName("a systemic case round-trips with a null region")
    void roundTripsASystemicCase() {
        Ailments original = new Ailments();
        original.state().add(new Condition(new Influenza(), null, 0.4));

        Ailments restored = new Ailments();
        restored.deserializeNBT(original.serializeNBT());

        assertEquals(1, restored.state().size());
        assertNull(restored.state().conditions().get(0).region(),
                "a systemic case has no region and must not acquire one on load");
    }

    @Test
    @DisplayName("an unknown disease id is dropped, not fatal")
    void unknownDiseaseIsDropped() {
        // A save written by a version that had a disease since removed. Losing the stale case is
        // recoverable; refusing to load the body is not.
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        CompoundTag entry = new CompoundTag();
        entry.putString("id", "a_disease_this_build_does_not_have");
        entry.putDouble("severity", 0.9);
        list.add(entry);
        tag.put("Conditions", list);

        Ailments restored = new Ailments();
        restored.read(tag, DiseaseRegistry.predefined());

        assertTrue(restored.state().isEmpty());
    }

    @Test
    @DisplayName("an empty tag yields an empty state, not a crash")
    void emptyTagIsEmptyState() {
        Ailments restored = new Ailments();
        restored.deserializeNBT(new CompoundTag());
        assertTrue(restored.state().isEmpty());
    }

    @Test
    @DisplayName("copyFrom drops every disease that does not survive death")
    void copyFromKeepsOnlyRetainedDiseases() {
        // Every modelled disease currently returns false from retainedOnDeath, so a respawn is a
        // fresh body. This asserts the filter actually filters rather than copying blindly.
        Ailments source = withARegionCase();
        Ailments target = new Ailments();

        target.copyFrom(source);

        assertTrue(target.state().isEmpty(),
                "a non-retained disease must not follow the player through death");
    }

    @Test
    @DisplayName("restored state does not share conditions with the source")
    void restoredStateIsIndependent() {
        Ailments original = withARegionCase();
        Ailments restored = new Ailments();
        restored.deserializeNBT(original.serializeNBT());

        restored.state().conditions().get(0).setSeverity(0.1);

        assertFalse(original.state().conditions().get(0).severity() == 0.1,
                "deserialised conditions must be copies, not shared references");
    }
}
