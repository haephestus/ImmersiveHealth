package com.haephestus.immersiveHealth.sim;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.Musculature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link Absorption} — the reward for training a region (D-010).
 *
 * <p>The property that matters is the ceiling. Absorption exists to make training matter, and it
 * has to do that without ever becoming immunity; every case here is either "training pays", "the
 * pool is finite", or "the cap holds where a knob would otherwise lift it".
 */
public class AbsorptionTest {

    private static final float EPS = 1.0E-5f;
    private static final float PER_UNIT = 1.5f;
    private static final float CAP = 1.5f;

    private static Injury.RegionState state() {
        return new Injury().get(BodyRegion.LEFT_ARM);
    }

    // ---- region -> group mapping ----

    @Test
    @DisplayName("limbs and torso read their own group; the head reads nothing")
    void regionGroupMapping() {
        assertSame(Musculature.Group.CHEST, Absorption.groupFor(BodyRegion.CHEST));
        assertSame(Musculature.Group.ARMS, Absorption.groupFor(BodyRegion.LEFT_ARM));
        assertSame(Musculature.Group.ARMS, Absorption.groupFor(BodyRegion.RIGHT_ARM));
        assertSame(Musculature.Group.LEGS, Absorption.groupFor(BodyRegion.LEFT_LEG));
        assertSame(Musculature.Group.LEGS, Absorption.groupFor(BodyRegion.RIGHT_LEG));
        // Not CORE, not CHEST — there is no muscle group for a skull, and inventing one would be
        // a fabrication the rest of the sim would have to honour.
        assertNull(Absorption.groupFor(BodyRegion.HEAD));
    }

    // ---- capacity ----

    @Test
    @DisplayName("no training is no absorption, so an untrained body's damage is vanilla")
    void untrainedHasNoCapacity() {
        assertEquals(0f, Absorption.capacity(0f, 0.0, PER_UNIT, CAP), EPS);
    }

    @Test
    @DisplayName("capacity rises with toughness and saturates at full development")
    void capacityRisesWithToughness() {
        assertEquals(0.75f, Absorption.capacity(0f, 0.5, PER_UNIT, CAP), EPS);
        assertEquals(PER_UNIT, Absorption.capacity(0f, 1.0, PER_UNIT, CAP), EPS);
        // Beyond 1.0 is clamped by the same rule the capability itself uses.
        assertEquals(PER_UNIT, Absorption.capacity(0f, 4.0, PER_UNIT, CAP), EPS);
    }

    @Test
    @DisplayName("the cap holds where a raised per-unit rate would otherwise lift it")
    void capIsIndependentOfTheRate() {
        // The whole point of a separate knob: a mistuned rate cannot make damage meaningless.
        assertEquals(2.0f, Absorption.capacity(0f, 1.0, 999.0f, 2.0f), EPS);
        // A zero cap disables absorption without touching anything else.
        assertEquals(0f, Absorption.capacity(1.0f, 1.0, PER_UNIT, 0f), EPS);
    }

    @Test
    @DisplayName("a base gives everyone a floor; the cap still bounds the total")
    void baseIsAFloor() {
        assertEquals(0.5f, Absorption.capacity(0.5f, 0.0, PER_UNIT, CAP), EPS);
        assertEquals(CAP, Absorption.capacity(0.5f, 1.0, PER_UNIT, CAP), EPS);
    }

    // ---- spending ----

    @Test
    @DisplayName("a banked pool soaks the hit and reports exactly what it took")
    void poolSoaksTheHit() {
        Injury.RegionState state = state();
        state.setAbsorption(1.0f);

        assertEquals(0.6f, Absorption.absorb(state, 0.6f), EPS);
        assertEquals(0.4f, state.getAbsorption(), EPS);
    }

    @Test
    @DisplayName("a hit bigger than the pool spends the pool and no more")
    void poolIsFinite() {
        Injury.RegionState state = state();
        state.setAbsorption(0.4f);

        assertEquals(0.4f, Absorption.absorb(state, 5.0f), EPS);
        assertEquals(0f, state.getAbsorption(), EPS);
        // A spent pool absorbs nothing at all: the next hit lands on the bone.
        assertEquals(0f, Absorption.absorb(state, 5.0f), EPS);
    }

    @Test
    @DisplayName("a hit smaller than the pool leaves the remainder banked")
    void smallerHitLeavesTheRemainder() {
        Injury.RegionState state = state();
        state.setAbsorption(1.2f);
        Absorption.absorb(state, 0.2f);
        assertEquals(1.0f, state.getAbsorption(), EPS);
    }

    @Test
    @DisplayName("no path absorbs a negative or zero hit")
    void noAbsorptionFromNothing() {
        Injury.RegionState state = state();
        state.setAbsorption(1.0f);
        assertEquals(0f, Absorption.absorb(state, 0f), EPS);
        assertEquals(0f, Absorption.absorb(state, -4f), EPS);
        assertEquals(1.0f, state.getAbsorption(), EPS);
    }

    // ---- recovery ----

    @Test
    @DisplayName("the pool refills by a per-second trickle, not a full restore")
    void refillIsATrickle() {
        Injury.RegionState state = state();
        state.setAbsorption(0f);

        Absorption.tick(state, CAP, 1.0f); // one tick of a 1.0-per-second rate
        assertEquals(1.0f / Absorption.TICKS_PER_SECOND, state.getAbsorption(), EPS);
        assertTrue(state.getAbsorption() < CAP, "one tick must not restore the whole pool");
    }

    @Test
    @DisplayName("refill saturates at capacity and never overshoots")
    void refillSaturates() {
        Injury.RegionState state = state();
        state.setAbsorption(0f);
        for (int i = 0; i < 1000; i++) {
            Absorption.tick(state, CAP, 1.0f);
        }
        assertEquals(CAP, state.getAbsorption(), EPS);
    }

    @Test
    @DisplayName("a fallen capacity clamps the pool down — the ceiling is authoritative")
    void fallenCapacityClampsThePool() {
        // Conditioning decays; a body must not keep banking a pool it no longer justifies.
        Injury.RegionState state = state();
        state.setAbsorption(1.5f);
        Absorption.tick(state, 0.25f, 0f);
        assertEquals(0.25f, state.getAbsorption(), EPS);
    }

    @Test
    @DisplayName("no regen rate holds the pool where it is, without refilling")
    void zeroRegenJustClamps() {
        Injury.RegionState state = state();
        state.setAbsorption(0.8f);
        Absorption.tick(state, CAP, 0f);
        assertEquals(0.8f, state.getAbsorption(), EPS);
    }

    @Test
    @DisplayName("the pool can never go negative, whatever it is handed")
    void poolIsNeverNegative() {
        Injury.RegionState state = state();
        state.setAbsorption(-5f);
        assertEquals(0f, state.getAbsorption(), EPS);
        Absorption.tick(state, -3f, 10f);
        assertEquals(0f, state.getAbsorption(), EPS);
    }

    // ---- the read that sizes it ----

    @Test
    @DisplayName("toughness reads the axis a group has actually trained")
    void toughnessReadsTheTrainedAxis() {
        Musculature musculature = new Musculature();
        // Running trains conditioning on CHEST/LEGS; melee trains strength on ARMS.
        musculature.train(Musculature.Group.CHEST, 0.4, 0.0);
        musculature.train(Musculature.Group.ARMS, 0.0, 0.7);

        assertEquals(0.4, musculature.toughness(Musculature.Group.CHEST), EPS);
        assertEquals(0.7, musculature.toughness(Musculature.Group.ARMS), EPS);
        // Never trained reads zero: no reward without training, rather than a baseline buff.
        assertEquals(0.0, musculature.toughness(Musculature.Group.CORE), EPS);
    }

    @Test
    @DisplayName("a region's capacity comes from its own group, not from general fitness")
    void capacityIsPerRegion() {
        Musculature musculature = new Musculature();
        musculature.train(Musculature.Group.LEGS, 1.0, 0.0);

        double legs = musculature.toughness(Absorption.groupFor(BodyRegion.LEFT_LEG));
        double arms = musculature.toughness(Absorption.groupFor(BodyRegion.RIGHT_ARM));
        assertEquals(PER_UNIT, Absorption.capacity(0f, legs, PER_UNIT, CAP), EPS);
        assertEquals(0f, Absorption.capacity(0f, arms, PER_UNIT, CAP), EPS,
                "a runner's arms must not soak a hit their legs earned");
    }
}
