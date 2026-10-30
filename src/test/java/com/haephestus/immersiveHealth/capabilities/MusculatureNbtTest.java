package com.haephestus.immersiveHealth.capabilities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import com.haephestus.immersiveHealth.capabilities.Musculature.Group;

import net.minecraft.nbt.CompoundTag;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Storage and clamping for the physical-development capability.
 *
 * <p>Persistence is the part that silently matters: a training stat that does not round-trip is a
 * stat the player earns and then loses on relog, with nothing crashing to say so. The round-trip
 * test exercises all four groups at different values, because a bug that only copies one group (or
 * transposes two) would pass a single-group test.
 */
class MusculatureNbtTest {

    private static final double EPS = 1.0E-9;

    private static Musculature trained() {
        Musculature m = new Musculature();
        m.set(Group.CHEST, new Musculature.Development(0.8, 0.2));
        m.set(Group.LEGS, new Musculature.Development(0.9, 0.3));
        m.set(Group.CORE, new Musculature.Development(0.4, 0.5));
        m.set(Group.ARMS, new Musculature.Development(0.1, 0.75));
        return m;
    }

    // ---- defaults and clamping --------------------------------------------------------------

    @Test
    @DisplayName("a fresh body starts at zero in every group and axis")
    void freshBodyIsUntrained() {
        Musculature m = new Musculature();
        for (Group group : Group.values()) {
            assertEquals(0.0, m.conditioning(group), EPS, group + " conditioning");
            assertEquals(0.0, m.strength(group), EPS, group + " strength");
        }
    }

    @Test
    @DisplayName("development clamps to 0..1 on construction")
    void developmentClamps() {
        assertEquals(1.0, new Musculature.Development(5.0, 5.0).conditioning(), EPS);
        assertEquals(0.0, new Musculature.Development(-5.0, -5.0).strength(), EPS);
    }

    @Test
    @DisplayName("training saturates at 1 and decay floors at 0")
    void trainAndDecaySaturate() {
        Musculature m = new Musculature();
        m.train(Group.LEGS, 5.0, 5.0);
        assertEquals(1.0, m.conditioning(Group.LEGS), EPS);
        assertEquals(1.0, m.strength(Group.LEGS), EPS);

        m.decay(Group.LEGS, 5.0, 5.0);
        assertEquals(0.0, m.conditioning(Group.LEGS), EPS);
        assertEquals(0.0, m.strength(Group.LEGS), EPS);
    }

    // ---- the age ceiling (sim.Age) -----------------------------------------------------------

    @Test
    @DisplayName("training stops at the ceiling instead of overshooting it")
    void trainingRespectsCeiling() {
        Musculature m = new Musculature();
        m.train(Group.ARMS, 0.0, 5.0, 0.7);
        assertEquals(0.7, m.strength(Group.ARMS), EPS, "a gain must not pass the ceiling");
    }

    @Test
    @DisplayName("the ceiling bounds growth but never blocks decay")
    void ceilingDoesNotBlockDecay() {
        Musculature m = new Musculature();
        m.set(Group.LEGS, new Musculature.Development(0.5, 0.0));
        // Already below the ceiling: a further gain is free to move, and a loss always is.
        m.train(Group.LEGS, 0.1, 0.0, 0.6);
        assertEquals(0.6, m.conditioning(Group.LEGS), EPS);

        m.decay(Group.LEGS, 0.4, 0.0);
        assertEquals(0.2, m.conditioning(Group.LEGS), EPS, "decay must fall below the ceiling");
    }

    @Test
    @DisplayName("a full ceiling still allows reaching 1.0")
    void ceilingOfOneIsOrdinaryTraining() {
        Musculature m = new Musculature();
        m.train(Group.CHEST, 5.0, 5.0, Musculature.MAX);
        assertEquals(1.0, m.conditioning(Group.CHEST), EPS);
        assertEquals(1.0, m.strength(Group.CHEST), EPS);
    }

    @Test
    @DisplayName("cap lowers a group that sits above a fallen ceiling, and never raises one below")
    void capEnforcesAFallenCeiling() {
        Musculature m = trained(); // CHEST 0.8/0.2, LEGS 0.9/0.3, CORE 0.4/0.5, ARMS 0.1/0.75
        m.cap(Group.LEGS, 0.5);

        assertEquals(0.5, m.conditioning(Group.LEGS), EPS, "above-ceiling axis must come down");
        assertEquals(0.3, m.strength(Group.LEGS), EPS, "an axis already inside the ceiling stays put");

        // A ceiling above the stored value is not a grant: cap must not train anything.
        m.cap(Group.ARMS, 1.0);
        assertEquals(0.1, m.conditioning(Group.ARMS), EPS);
        assertEquals(0.75, m.strength(Group.ARMS), EPS);
    }

    // ---- derived reads ----------------------------------------------------------------------

    @Test
    @DisplayName("running conditioning is the chest+legs average, and ignores arms")
    void runningConditioningReadsChestAndLegs() {
        Musculature m = trained();
        assertEquals((0.8 + 0.9) / 2.0, m.runningConditioning(), EPS);

        // Arms alone must not move the running read: that is the whole reason groups exist.
        double before = m.runningConditioning();
        m.set(Group.ARMS, new Musculature.Development(1.0, 1.0));
        assertEquals(before, m.runningConditioning(), EPS);
    }

    @Test
    @DisplayName("melee force reads the arms")
    void meleeStrengthReadsArms() {
        assertEquals(0.75, trained().meleeStrength(), EPS);
    }

    @Test
    @DisplayName("overall conditioning averages all four groups")
    void overallConditioningAveragesAllGroups() {
        assertEquals((0.8 + 0.9 + 0.4 + 0.1) / 4.0, trained().overallConditioning(), EPS);
    }

    // ---- persistence ------------------------------------------------------------------------

    @Test
    @DisplayName("every group survives a round trip at a distinct value")
    void roundTripsAllGroups() {
        Musculature original = trained();
        Musculature restored = new Musculature();
        restored.loadNBTData(original.serializeNBT());

        assertSame(original, restored);
    }

    @Test
    @DisplayName("a tag missing a group loads that group as untrained, not stale")
    void missingGroupLoadsAsUntrained() {
        // A save written before a group existed must not leave the constructor default in place
        // for a group the tag does mention, nor resurrect stale state for one it omits.
        Musculature m = trained();
        CompoundTag partial = new CompoundTag();
        partial.put("chest", groupTag(0.5, 0.5));

        m.loadNBTData(partial);

        assertEquals(0.5, m.conditioning(Group.CHEST), EPS);
        assertEquals(0.0, m.conditioning(Group.LEGS), EPS, "an omitted group must reset");
        assertEquals(0.0, m.strength(Group.ARMS), EPS, "an omitted group must reset");
    }

    @Test
    @DisplayName("copyFrom carries every group")
    void copyFromCarriesEveryGroup() {
        Musculature original = trained();
        Musculature copy = new Musculature();
        copy.copyFrom(original);

        assertSame(original, copy);
        assertNotEquals(0.0, copy.conditioning(Group.CORE), "a copy must not silently stay default");
    }

    private static CompoundTag groupTag(double conditioning, double strength) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("conditioning", conditioning);
        tag.putDouble("strength", strength);
        return tag;
    }

    private static void assertSame(Musculature expected, Musculature actual) {
        for (Group group : Group.values()) {
            Musculature.Development a = expected.get(group);
            Musculature.Development b = actual.get(group);
            assertEquals(a.conditioning(), b.conditioning(), EPS, group + " conditioning");
            assertEquals(a.strength(), b.strength(), EPS, group + " strength");
        }
    }
}
