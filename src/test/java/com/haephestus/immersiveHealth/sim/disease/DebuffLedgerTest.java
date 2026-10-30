package com.haephestus.immersiveHealth.sim.disease;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The debuff ledger and the first-party vocabulary: the properties D-060 was chosen for.
 *
 * <p>Two syndromes pouring into one debuff must sum; the sum must saturate at 1 rather than run
 * past it or take a max that ignores the quieter cause; a syndrome must reach every debuff it
 * composes; and the vocabulary must resolve a key to its effect and ladder or fail loudly.
 */
class DebuffLedgerTest {

    private static final Syndrome A = new Syndrome("test:a");
    private static final Syndrome B = new Syndrome("test:b");

    private static final SyndromeRegistry REGISTRY = new SyndromeRegistry(List.of(
            new SyndromeDef(A, "A", List.of(Debuffs.WEAKNESS)),
            new SyndromeDef(B, "B", List.of(Debuffs.WEAKNESS, Debuffs.SLOWED_MOTION))));

    @Test
    @DisplayName("two syndromes pouring into one debuff are summed, not maxed")
    void twoCausesOfOneDebuffSum() {
        Map<Debuff, Double> out = DebuffLedger.sum(Map.of(A, 0.3, B, 0.4), REGISTRY);
        assertEquals(0.7, out.get(Debuffs.WEAKNESS), 1e-9);
    }

    @Test
    @DisplayName("the summed debuff saturates at 1.0 and never exceeds it")
    void sumClampsAtOne() {
        Map<Debuff, Double> out = DebuffLedger.sum(Map.of(A, 0.8, B, 0.8), REGISTRY);
        assertEquals(1.0, out.get(Debuffs.WEAKNESS), 1e-9);
    }

    @Test
    @DisplayName("a syndrome contributes to every debuff it composes")
    void compositionContributesToAllDebuffs() {
        Map<Debuff, Double> out = DebuffLedger.sum(Map.of(B, 0.6), REGISTRY);
        assertEquals(0.6, out.get(Debuffs.WEAKNESS), 1e-9);
        assertEquals(0.6, out.get(Debuffs.SLOWED_MOTION), 1e-9);
    }

    @Test
    @DisplayName("a zero severity contributes nothing at all")
    void zeroSeverityContributesNothing() {
        assertTrue(DebuffLedger.sum(Map.of(A, 0.0), REGISTRY).isEmpty());
    }

    @Test
    @DisplayName("a debuff only one syndrome composes is untouched by the other")
    void untouchedDebuffAbsent() {
        Map<Debuff, Double> out = DebuffLedger.sum(Map.of(A, 0.5), REGISTRY);
        assertFalse(out.containsKey(Debuffs.SLOWED_MOTION));
    }

    @Test
    @DisplayName("a syndrome the registry does not know contributes nothing rather than crashing")
    void unknownSyndromeIsSkipped() {
        assertTrue(DebuffLedger.sum(Map.of(new Syndrome("test:missing"), 1.0), REGISTRY).isEmpty());
    }

    @Test
    @DisplayName("the vocabulary resolves a key to its effect and ladder, and rejects an unknown one")
    void vocabularyResolvesEffectAndLadder() {
        assertEquals("minecraft:weakness", Debuffs.def(Debuffs.WEAKNESS).effectId());
        assertEquals(2, Debuffs.def(Debuffs.WEAKNESS).activeTiers(Debuffs.FULL_TIER).size());
        assertEquals(1, Debuffs.def(Debuffs.WEAKNESS).activeTiers(0.2).size());
        assertTrue(Debuffs.knows(Debuffs.SLOWED_MOTION));
        assertFalse(Debuffs.knows(new Debuff("test:nope")));
        assertThrows(IllegalArgumentException.class, () -> Debuffs.def(new Debuff("test:nope")));
    }
}
