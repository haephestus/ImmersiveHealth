package com.haephestus.immersiveHealth.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.haephestus.immersiveHealth.capabilities.Fatigue;

/**
 * The central fatigue bucket is a pure value holder by design (D-049): the rates live in
 * config and the driver in KinesisEvents, so this only needs to prove the storage and
 * clamping cannot produce an out-of-range value. The interesting fatigue math (gain per
 * activity, rest-vs-sleep recovery, the drain/regen debuff) is capped on the config side
 * and read as a fraction here.
 */
class FatigueTest {

    private static final double EPS = 1.0E-9;

    @Test
    @DisplayName("a new body starts fresh")
    void startsAtZero() {
        assertEquals(0.0, new Fatigue().getFatigue(), EPS);
        assertEquals(0.0, new Fatigue().getFatigueFraction(), EPS);
    }

    @Test
    @DisplayName("set clamps out-of-range values into [0, MAX]")
    void setClamps() {
        Fatigue f = new Fatigue();
        f.setFatigue(-5.0);
        assertEquals(0.0, f.getFatigue(), EPS);
        f.setFatigue(Fatigue.MAX + 40.0);
        assertEquals(Fatigue.MAX, f.getFatigue(), EPS);
    }

    @Test
    @DisplayName("add accumulates within bounds")
    void addAccumulatesWithinBounds() {
        Fatigue f = new Fatigue();
        f.add(30.0);
        f.add(20.0);
        assertEquals(50.0, f.getFatigue(), EPS);
        f.add(10_000.0);
        assertEquals(Fatigue.MAX, f.getFatigue(), EPS);
    }

    @Test
    @DisplayName("add accepts negative deltas (recovery)")
    void addNegativeRecovers() {
        Fatigue f = new Fatigue();
        f.setFatigue(80.0);
        f.add(-20.0);
        assertEquals(60.0, f.getFatigue(), EPS);
        f.add(-1_000.0);
        assertEquals(0.0, f.getFatigue(), EPS);
    }

    @Test
    @DisplayName("fraction is the 0..1 view for multiplier math")
    void fractionScalesLinearly() {
        Fatigue f = new Fatigue();
        f.setFatigue(50.0);
        assertEquals(0.5, f.getFatigueFraction(), EPS);
        f.setFatigue(Fatigue.MAX);
        assertEquals(1.0, f.getFatigueFraction(), EPS);
    }

    @Test
    @DisplayName("fraction stays bounded even after a huge add")
    void fractionBounded() {
        Fatigue f = new Fatigue();
        f.add(1.0E9);
        assertTrue(f.getFatigueFraction() <= 1.0);
        assertEquals(1.0, f.getFatigueFraction(), EPS);
    }
}