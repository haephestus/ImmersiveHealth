package com.haephestus.immersiveHealth.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.Nutrition;
import com.haephestus.immersiveHealth.capabilities.Thirst;
import com.haephestus.immersiveHealth.sim.disease.Syndromes;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The panel is a snapshot, so the properties worth pinning are: it does not alias the state it
 * was built from, it does not depend on the order the capabilities happened to be in, and it
 * reports a terminal body as terminal rather than rounding it into "low".
 */
class BloodPanelTest {

    private static final double EPS = 1e-9;

    private static Nutrition nutrition(double p, double c, double f,
                                      double maxP, double maxC, double maxF) {
        Nutrition n = new Nutrition();
        n.setMaxProtein(maxP);
        n.setMaxCarbohydrate(maxC);
        n.setMaxFat(maxF);
        n.setProtein(p);
        n.setCarbohydrate(c);
        n.setFat(f);
        return n;
    }

    @Test
    @DisplayName("a fed body reports no starvation and no atrophy")
    void healthyBody() {
        BloodPanel panel = BloodPanel.from(nutrition(200, 400, 80, 200, 400, 80),
                new Micronutrients());

        assertEquals(Starvation.Phase.GLYCOGEN_DEPLETION, panel.phase());
        assertFalse(panel.starving());
        assertFalse(panel.terminal());
        assertEquals(0.0, panel.atrophy(), EPS);
    }

    @Test
    @DisplayName("the MOISTURE row reports total body water in litres, not legacy 0..100 units")
    void moistureRowIsRealLitres() {
        // Regression guard for a latent unit bug: the old row printed the 0..100 unit value with
        // unit "L", so a full body read as "100 L". D-051 moved the row to real litres.
        Thirst thirst = new Thirst();
        BloodPanel panel = BloodPanel.from(nutrition(100, 200, 40, 200, 400, 80),
                new Micronutrients(), thirst);
        BloodPanel.Row moisture = panel.macronutrients().get(3);
        assertEquals(BodyVolumes.NOMINAL_TOTAL, moisture.amount(), EPS);
        assertEquals(BodyVolumes.NOMINAL_TOTAL, moisture.capacity(), EPS);
        assertEquals("L", moisture.unit());
    }

    @Test
    @DisplayName("the panel does not alias the capability it was built from")
    void snapshotDoesNotAlias() {
        Nutrition n = nutrition(100, 200, 40, 200, 400, 80);
        BloodPanel panel = BloodPanel.from(n, new Micronutrients());

        n.setProtein(0);

        // If the panel held the capability rather than copying numbers out, the row would now
        // read 0. It must still read 100 — a body that changed under an open screen would make
        // the reading unattributable.
        assertEquals(100.0, panel.macronutrients().get(0).amount(), EPS);
    }

    @Test
    @DisplayName("six macronutrients and fourteen micronutrients, in fixed order")
    void rowCounts() {
        // The vitamin rows grow as nutrients graduate: C (D-039), A (D-040), then D and E
        // (D-041), then the six minerals appended as one slice (D-042) so index 8-13 are
        // magnesium, potassium, calcium, phosphorus, zinc and iodine.
        BloodPanel panel = BloodPanel.from(nutrition(100, 200, 40, 200, 400, 80),
                new Micronutrients());

        assertEquals(6, panel.macronutrients().size());
        assertEquals(14, panel.micronutrients().size());
        assertEquals("panel.immersivehealth.micro.iron", panel.micronutrients().get(0).translationKey());
        assertEquals("panel.immersivehealth.micro.thiamin", panel.micronutrients().get(3).translationKey());
        assertEquals("panel.immersivehealth.micro.vitamin_c", panel.micronutrients().get(4).translationKey());
        assertEquals("panel.immersivehealth.micro.vitamin_a", panel.micronutrients().get(5).translationKey());
        assertEquals("panel.immersivehealth.micro.vitamin_d", panel.micronutrients().get(6).translationKey());
        assertEquals("panel.immersivehealth.micro.vitamin_e", panel.micronutrients().get(7).translationKey());
        assertEquals("panel.immersivehealth.micro.magnesium", panel.micronutrients().get(8).translationKey());
        assertEquals("panel.immersivehealth.micro.potassium", panel.micronutrients().get(9).translationKey());
        assertEquals("panel.immersivehealth.micro.calcium", panel.micronutrients().get(10).translationKey());
        assertEquals("panel.immersivehealth.micro.phosphorus", panel.micronutrients().get(11).translationKey());
        assertEquals("panel.immersivehealth.micro.zinc", panel.micronutrients().get(12).translationKey());
        assertEquals("panel.immersivehealth.micro.iodine", panel.micronutrients().get(13).translationKey());
        // Macro order: protein, carbohydrate, fat, fiber, sodium, energy
        assertEquals("panel.immersivehealth.protein", panel.macronutrients().get(0).translationKey());
        assertEquals("panel.immersivehealth.carbohydrate", panel.macronutrients().get(1).translationKey());
        assertEquals("panel.immersivehealth.fat", panel.macronutrients().get(2).translationKey());
        assertEquals("panel.immersivehealth.fiber", panel.macronutrients().get(3).translationKey());
        assertEquals("panel.immersivehealth.sodium", panel.macronutrients().get(4).translationKey());
        assertEquals("panel.immersivehealth.energy", panel.macronutrients().get(5).translationKey());
    }

    @Test
    @DisplayName("energy is the caloric sum of the three fuel pools, not a fourth store")
    void energyIsDerived() {
        // 200*4 + 400*4 + 80*9 = 3120 kcal, and a full body sits exactly at capacity.
        BloodPanel full = BloodPanel.from(nutrition(200, 400, 80, 200, 400, 80),
                new Micronutrients());
        BloodPanel.Row energy = full.macronutrients().get(5);
        assertEquals(3120.0, energy.amount(), EPS);
        assertEquals(3120.0, energy.capacity(), EPS);
        assertEquals(1.0, energy.fraction(), EPS);

        // Burn the carbohydrate and the derived figure drops with it — there is no separate
        // energy field that could disagree with the macros it is summed from.
        BloodPanel burnt = BloodPanel.from(nutrition(200, 0, 80, 200, 400, 80),
                new Micronutrients());
        assertEquals(800.0 + 720.0, burnt.macronutrients().get(5).amount(), EPS);
    }

    @Test
    @DisplayName("an empty store is critical, not merely low")
    void emptyStoreIsCritical() {
        Micronutrients micro = new Micronutrients();
        micro.set(Micronutrients.Micronutrient.IRON, 0);

        BloodPanel panel = BloodPanel.from(nutrition(100, 200, 40, 200, 400, 80), micro);

        BloodPanel.Row iron = panel.micronutrients().get(0);
        // Empty means fraction 0 and severity 1. The two run opposite ways, and conflating
        // them is how a panel ends up drawing an empty store as a full green bar.
        assertEquals(1.0, iron.deficiency(), EPS);
        assertEquals(0.0, iron.fraction(), EPS);
        assertTrue(iron.deficient());
        assertTrue(!iron.note().isEmpty(), "a deficient store must name its syndrome");
    }

    @Test
    @DisplayName("a healthy store carries no syndrome note")
    void healthyStoreHasNoNote() {
        BloodPanel panel = BloodPanel.from(nutrition(100, 200, 40, 200, 400, 80),
                new Micronutrients());

        for (BloodPanel.Row row : panel.micronutrients()) {
            assertEquals(0.0, row.deficiency(), EPS);
            assertTrue(row.note().isEmpty(), row.translationKey() + " should name no syndrome");
        }
    }

    @Test
    @DisplayName("exhausted carbohydrate and fat reports TERMINAL")
    void exhaustedBodyIsTerminal() {
        BloodPanel panel = BloodPanel.from(nutrition(100, 0, 0, 200, 400, 80),
                new Micronutrients());

        assertEquals(Starvation.Phase.TERMINAL, panel.phase());
        assertTrue(panel.starving());
        // Phase is TERMINAL but atrophy is still 0: the phase says the fuel is gone, the
        // atrophy says the body has not started paying for it yet. Conflating them would either
        // kill a lean body instantly or hide a wasting one until it was too late.
        assertFalse(panel.terminal());
    }

    @Test
    @DisplayName("a wasting body reports terminal once atrophy crosses the threshold")
    void wastingBodyIsTerminal() {
        Nutrition n = nutrition(100, 0, 0, 200, 400, 80);
        // Deliberately isTerminal's 0.9, not LETHAL_ATROPHY_THRESHOLD's 0.6. Those are two
        // different facts — damage begins at 0.6, the outcome is decided at 0.9 — and a panel
        // that reported "terminal" at 0.6 would cry wolf for a body that is still recoverable.
        n.setAtrophy(0.9);

        assertTrue(BloodPanel.from(n, new Micronutrients()).terminal());
    }

    @Test
    @DisplayName("the panel carries the body's syndromes, keyed by id")
    void carriesSyndromes() {
        Map<String, Double> syndromes = Map.of(Syndromes.SEPSIS.id(), 0.6);

        BloodPanel panel = BloodPanel.from(nutrition(100, 200, 40, 200, 400, 80),
                new Micronutrients(), null, syndromes);

        assertEquals(0.6, panel.syndromes().get(Syndromes.SEPSIS.id()), EPS);
    }

    @Test
    @DisplayName("the syndrome map is copied, so mutating the source cannot change the snapshot")
    void syndromeMapIsCopied() {
        Map<String, Double> syndromes = new HashMap<>();
        syndromes.put(Syndromes.SEPSIS.id(), 0.6);
        BloodPanel panel = BloodPanel.from(nutrition(100, 200, 40, 200, 400, 80),
                new Micronutrients(), null, syndromes);

        syndromes.put(Syndromes.SEPSIS.id(), 0.0);

        assertEquals(0.6, panel.syndromes().get(Syndromes.SEPSIS.id()), EPS);
    }

    @Test
    @DisplayName("a fraction is clamped, so an over-full store cannot report more than 100%")
    void fractionClamped() {
        BloodPanel.Row row = new BloodPanel.Row("k", 500, 100, "g", 0, "");

        assertEquals(1.0, row.fraction(), EPS);
    }

    @Test
    @DisplayName("an unbounded store reports fraction 0 rather than dividing by zero")
    void unboundedStore() {
        BloodPanel.Row row = new BloodPanel.Row("k", 500, 0, "g", 0, "");

        assertEquals(0.0, row.fraction(), EPS);
    }
}
