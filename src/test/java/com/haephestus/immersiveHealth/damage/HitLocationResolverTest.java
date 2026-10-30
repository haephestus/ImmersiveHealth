package com.haephestus.immersiveHealth.damage;

import org.junit.jupiter.api.Test;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The band contract of {@link HitLocationResolver#bandFor(double)}.
 *
 * <p>The live roll is a mob's own random draw; these tests pin the pure half. Three
 * properties: the widths sum to one (no phantom dead zone a roll could land in), the
 * clinical shape holds (chest dominates, the head is rare — the whole reason the band
 * exists is that look-ray arithmetic head-locked a 4-HP vital region), and the
 * cumulative boundary rule reads the later band at an exact edge.
 */
class HitLocationResolverTest {

    private static final double EPS = 1e-9;

    /** Every pair of the arrays stays index-aligned — drift here is a silent misroute. */
    @Test
    void bandArraysAreIndexAligned() {
        assertEquals(HitLocationResolver.BAND_REGIONS.length, HitLocationResolver.BAND_WIDTHS.length);
    }

    /** The widths must sum to one, or some roll range answers nothing. */
    @Test
    void bandWidthsSumToOne() {
        double total = 0.0;
        for (double width : HitLocationResolver.BAND_WIDTHS) {
            total += width;
        }
        assertEquals(1.0, total, EPS);
    }

    /** Chest is the dominant band — the clinical shape the weights were chosen for. */
    @Test
    void chestDominatesTheBand() {
        double chest = HitLocationResolver.BAND_WIDTHS[0];
        assertTrue(chest > 0.5, "chest band " + chest + " should be the majority outcome");
        assertTrue(chest < 0.7, "chest band " + chest + " should not crowd out the limbs entirely");
    }

    /** The head band is rare and strictly the smallest vital exposure after arms. */
    @Test
    void headBandIsRare() {
        int headIndex = java.util.Arrays.asList(HitLocationResolver.BAND_REGIONS)
                .indexOf(BodyRegion.HEAD);
        assertTrue(headIndex >= 0, "HEAD must be in the band");
        double head = HitLocationResolver.BAND_WIDTHS[headIndex];
        assertTrue(head <= 0.15, "head band " + head + " should stay rare: the head is a "
                + "4-HP vital region and a frequent head route re-creates the two-shot "
                + "problem the band exists to fix");
    }

    /** Interior anchors: one inside each band, read by walking the widths by hand. */
    @Test
    void interiorAnchors() {
        // Chest band: [0, 0.55)
        assertEquals(BodyRegion.CHEST, HitLocationResolver.bandFor(0.0));
        assertEquals(BodyRegion.CHEST, HitLocationResolver.bandFor(0.10));
        assertEquals(BodyRegion.CHEST, HitLocationResolver.bandFor(0.54));
        // Left arm: [0.55, 0.625)
        assertEquals(BodyRegion.LEFT_ARM, HitLocationResolver.bandFor(0.56));
        // Right arm: [0.625, 0.70)
        assertEquals(BodyRegion.RIGHT_ARM, HitLocationResolver.bandFor(0.65));
        // Head: [0.70, 0.80)
        assertEquals(BodyRegion.HEAD, HitLocationResolver.bandFor(0.72));
        assertEquals(BodyRegion.HEAD, HitLocationResolver.bandFor(0.79));
        // Left leg: [0.80, 0.90)
        assertEquals(BodyRegion.LEFT_LEG, HitLocationResolver.bandFor(0.81));
        // Right leg: [0.90, 1.0]
        assertEquals(BodyRegion.RIGHT_LEG, HitLocationResolver.bandFor(0.95));
    }

    /** A roll at a band edge reads the LATER band, per the cumulative contract. */
    @Test
    void boundaryReadsTheLaterBand() {
        // 0.55 is exactly the chest width: the first band's [before, before+width) is
        // exclusive at the top, so the boundary reads LEFT_ARM.
        assertEquals(BodyRegion.LEFT_ARM, HitLocationResolver.bandFor(0.55));
    }

    /** Out-of-range rolls clamp instead of defecting: 0.0 reads the first band, 1.0 the last. */
    @Test
    void clampedRolls() {
        assertEquals(BodyRegion.CHEST, HitLocationResolver.bandFor(-0.5));
        assertEquals(BodyRegion.RIGHT_LEG, HitLocationResolver.bandFor(1.0));
        assertEquals(BodyRegion.RIGHT_LEG, HitLocationResolver.bandFor(50.0));
    }
}
