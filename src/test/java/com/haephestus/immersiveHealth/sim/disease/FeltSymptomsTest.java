package com.haephestus.immersiveHealth.sim.disease;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * {@link FeltSymptoms}: the three icons the body reads, distilled from a live syndrome map.
 *
 * <p>These tests pin the two properties the HUD and the board depend on. <b>Buckets</b> — a
 * syndrome lands in exactly one felt read (fever, pain or fatigue), so the icon set is the same
 * no matter which surface reads it. And <b>strengths</b> — per bucket the read is the strongest
 * contributing severity, nulls are absent, and an empty body feels nothing; the board's
 * per-disease booleans are the same buckets asked "present?" while the HUD asks "how strong?".
 */
class FeltSymptomsTest {

    // ---- buckets -----------------------------------------------------------------------------

    @Test
    @DisplayName("Fever reads from the systemic-inflammatory and septic presentations only")
    void feverReadsItsBucket() {
        FeltSymptoms s = FeltSymptoms.of(mapOf(
                Syndromes.SYSTEMIC_INFLAMMATION, 0.6));
        assertEquals(0.6, s.fever(), 1e-9);
        assertEquals(0.0, s.pain(), 1e-9);
        assertEquals(0.0, s.fatigue(), 1e-9);
    }

    @Test
    @DisplayName("Pain reads from the musculoskeletal and haemorrhagic presentations only")
    void painReadsItsBucket() {
        FeltSymptoms s = FeltSymptoms.of(mapOf(
                Syndromes.HAEMORRHAGIC, 0.4));
        assertEquals(0.0, s.fever(), 1e-9);
        assertEquals(0.4, s.pain(), 1e-9);
        assertEquals(0.0, s.fatigue(), 1e-9);
    }

    @Test
    @DisplayName("Fatigue reads from the respiratory, anaemic, weakness and metabolic presentations")
    void fatigueReadsItsBucket() {
        FeltSymptoms s = FeltSymptoms.of(mapOf(
                Syndromes.ANAEMIA, 0.7));
        assertEquals(0.0, s.fever(), 1e-9);
        assertEquals(0.0, s.pain(), 1e-9);
        assertEquals(0.7, s.fatigue(), 1e-9);
    }

    @Test
    @DisplayName("A syndrome outside every bucket is not felt")
    void outsideBucketsIsNotFelt() {
        FeltSymptoms s = FeltSymptoms.of(mapOf(
                Syndromes.GASTROINTESTINAL, 0.9));
        assertFalse(s.any());
        assertEquals(0.0, s.fever(), 1e-9);
        assertEquals(0.0, s.pain(), 1e-9);
        assertEquals(0.0, s.fatigue(), 1e-9);
    }

    // ---- strengths ---------------------------------------------------------------------------

    @Test
    @DisplayName("The bucket reads the strongest of its contributing severities, never a sum")
    void bucketReadsStrongestNotSum() {
        FeltSymptoms s = FeltSymptoms.of(mapOf(
                Syndromes.MUSCULOSKELETAL, 0.3,
                Syndromes.HAEMORRHAGIC, 0.8));
        assertEquals(0.8, s.pain(), 1e-9);
    }

    @Test
    @DisplayName("Null severities are treated as absent, so engine maps pass straight in")
    void nullValuesAreAbsent() {
        Map<Syndrome, Double> map = new HashMap<>();
        map.put(Syndromes.SYSTEMIC_INFLAMMATION, null);
        FeltSymptoms s = FeltSymptoms.of(map);
        assertEquals(0.0, s.fever(), 1e-9);
        assertFalse(s.any());
    }

    @Test
    @DisplayName("An empty or null map reads a body feeling nothing")
    void emptyBodyFeelsNothing() {
        assertFalse(FeltSymptoms.of(Map.of()).any());
        assertFalse(FeltSymptoms.of(null).any());
        assertFalse(FeltSymptoms.NONE.any());
    }

    @Test
    @DisplayName("Any positive severity is felt; zero stops the icon from drawing")
    void anyReportsExactlyOneFeltSymptom() {
        assertFalse(FeltSymptoms.of(mapOf(Syndromes.SYSTEMIC_INFLAMMATION, 0.0)).any());
        assertTrue(FeltSymptoms.of(mapOf(Syndromes.SYSTEMIC_INFLAMMATION, 0.01)).any());
    }

    private static Map<Syndrome, Double> mapOf(Syndrome a, Double va) {
        Map<Syndrome, Double> map = new HashMap<>();
        map.put(a, va);
        return map;
    }

    private static Map<Syndrome, Double> mapOf(Syndrome a, Double va, Syndrome b, Double vb) {
        Map<Syndrome, Double> map = mapOf(a, va);
        map.put(b, vb);
        return map;
    }
}