package com.haephestus.immersiveHealth.sim;

import com.haephestus.immersiveHealth.capabilities.Thirst;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The draw cost, which is the only thing stopping the examination loop being a formality.
 *
 * <p>The cost is circulating volume now (D-051), not a protein stand-in: a draw is a small
 * isotonic haemorrhage, so it must show up as hypovolemia and preserve concentration.
 */
class BloodDrawTest {

    private Thirst thirst;

    @BeforeEach
    void setUp() {
        thirst = new Thirst(); // nominal, fully hydrated
    }

    @Test
    @DisplayName("a draw charges exactly one draw's worth of volume")
    void chargesExactlyTheCost() {
        double before = thirst.getTotalWater();
        assertTrue(BloodDraw.draw(thirst));
        assertEquals(before - BloodDraw.VOLUME_COST_LITRES, thirst.getTotalWater(), 1e-9);
    }

    @Test
    @DisplayName("a draw is isotonic: it moves volume, not concentration")
    void drawPreservesOsmolality() {
        assertTrue(BloodDraw.draw(thirst));
        assertEquals(BodyVolumes.NOMINAL_OSMOLALITY, thirst.signals().osmolality(), 1e-9);
    }

    @Test
    @DisplayName("a draw comes out of the vascular space first, so it reads as hypovolemia")
    void drawDrainsTheVascularSpaceFirst() {
        double vascularBefore = thirst.getVascular();
        assertTrue(BloodDraw.draw(thirst));
        assertEquals(vascularBefore - BloodDraw.VOLUME_COST_LITRES, thirst.getVascular(), 1e-9);
        assertTrue(thirst.signals().hypovolemia() > 0.0);
    }

    @Test
    @DisplayName("a dehydrated body is refused, and a refused draw changes nothing")
    void dehydratedBodyRefused() {
        // Drive the body down below the affordability floor, then try to sample it.
        Thirst dry = new Thirst();
        dry.setState(new BodyVolumes.State(
                BodyVolumes.VASCULAR_SETPOINT, BodyVolumes.TISSUE_SETPOINT * 0.4,
                BodyVolumes.NOMINAL_SOLUTE * 0.6));
        assertTrue(dry.getHydrationFraction() < BloodDraw.MIN_HYDRATION_FRACTION);
        double before = dry.getTotalWater();
        assertFalse(BloodDraw.draw(dry));
        assertEquals(before, dry.getTotalWater(), 1e-9, "a refused draw must not partially spend");
    }

    @Test
    @DisplayName("a missing capability is refused, not charged or crashed on")
    void nullRefused() {
        assertFalse(BloodDraw.canDraw(null));
        assertFalse(BloodDraw.draw(null));
    }

    @Test
    @DisplayName("canDraw agrees with draw on a healthy body")
    void canDrawAgreesWithDraw() {
        assertTrue(BloodDraw.canDraw(thirst));
        assertEquals(BloodDraw.canDraw(thirst), BloodDraw.draw(thirst));
    }

    @Test
    @DisplayName("repeated draws stop at the refusal floor rather than draining to zero")
    void repeatedDrawsStopAtTheFloor() {
        int drawn = 0;
        while (BloodDraw.canDraw(thirst)) {
            assertTrue(BloodDraw.draw(thirst));
            drawn++;
            assertTrue(drawn < 1000, "the body must stop being drawable long before it empties");
        }
        assertFalse(BloodDraw.canDraw(thirst));
        // The gate is checked before each draw, so the last accepted draw can carry the body up to
        // one draw's worth below the floor — never more.
        double floor = BloodDraw.MIN_HYDRATION_FRACTION
                - BloodDraw.VOLUME_COST_LITRES / BodyVolumes.NOMINAL_TOTAL - 1e-9;
        assertTrue(thirst.getHydrationFraction() >= floor,
                "a draw never takes the body below the floor by more than one draw's worth");
    }
}
