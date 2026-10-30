package com.haephestus.immersiveHealth.sim.disease;

import org.junit.jupiter.api.Test;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.sim.disease.conditions.Zombification;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The zombification rule (D-077), pinned pure: only the committed packet seeds it, severity is
 * the incubation clock (never regresses, closes at 1.0), the course escalates into neurological
 * territory late, and the ANTIDOTE is the only treatment while the pharmacy's wrong classes
 * stay honest no-ops.
 */
class ZombificationTest {

    private static final double EPS = 1e-9;
    private static final int TICKS_PER_DAY = 24000;
    private static final Host HOST = Host.neutral();

    private Condition seed() {
        Condition c = new Condition(new Zombification(), null, 0.0);
        c.setIncubationRemaining(Zombification.INCUBATION_TICKS);
        return c;
    }

    private static java.util.Map<Syndrome, Double> presented(Zombification z, double severity) {
        java.util.Map<Syndrome, Double> map = new java.util.LinkedHashMap<>();
        z.contribute(severity, null, Host.neutral(),
                (s, sev) -> map.merge(s, sev, (a, b) -> Math.min(1.0, a + b)));
        return map;
    }

    @Test
    void onlyTheCommittedPacketSeedsIt() {
        Zombification z = new Zombification();
        assertTrue(z.accepts(Exposure.pathogenSeed()));
        assertFalse(z.accepts(Exposure.wound(BodyRegion.CHEST, Set.of(), 1.0)));
        assertFalse(z.accepts(Exposure.contaminatedWound(
                BodyRegion.LEFT_ARM, Set.of(), 1.0, 1.0)));
        // Ordinary environmental contact: sharing a room with a sick zombie bites nobody.
        assertFalse(z.accepts(new Exposure(Exposure.Kind.PATHOGEN_CONTACT, 1.0, null,
                Set.of(), 0.0)));
        assertFalse(z.accepts(new Exposure(Exposure.Kind.CONTAMINATED_DRINK, 1.0, null,
                Set.of(), 1.0)));
    }

    @Test
    void incubationIsThreeDaysAndIgnoresTheHost() {
        Zombification z = new Zombification();
        assertEquals(3 * TICKS_PER_DAY, z.baseIncubationTicks(Exposure.pathogenSeed()));
        // No vitality stretch ("other diseases give 0.5x..1.5x on the same base"): the packet
        // and the case must agree to the tick, and a strong or dying host re-writing the
        // core's timeline here would desync the two clocks.
        assertEquals(3 * TICKS_PER_DAY, z.incubationTicks(Exposure.pathogenSeed(), Host.neutral()));
    }

    @Test
    void severityIsTheClock() {
        Condition c = seed();
        Zombification z = (Zombification) c.disease();
        DiseaseContext ctx = new DiseaseContext() {
            @Override public void spawn(Disease d, BodyRegion r, double s) { fail("no successor"); }
            @Override public void cure(Condition x) { fail("the clock never cures"); }
        };

        double previous = -1;
        for (int i = 0; i <= 3 * TICKS_PER_DAY; i++) {
            c.tick();
            z.progress(c, HOST, ctx);
            double presenting = z.severityOf(c, HOST);
            assertTrue(presenting >= previous - EPS, "the course moves forward, never back");
            if (c.incubationProgress() >= 0.35) {
                assertTrue(presenting > 0, "after day one the body is visibly sick");
            }
            previous = presenting;
        }
        assertEquals(1.0, previous, EPS, "full incubation is full sickness");
    }

    @Test
    void presentationTracksTheThreeDayCourse() {
        Zombification z = new Zombification();

        // Day one (s ~ 0.2): a flu shell — weakness, mild fever, gastric — but NOT neuro.
        java.util.Map<Syndrome, Double> early = presented(z, 0.2);
        assertTrue(early.containsKey(Syndromes.WEAKNESS));
        assertTrue(early.containsKey(Syndromes.SYSTEMIC_INFLAMMATION));
        assertFalse(early.containsKey(Syndromes.NEUROLOGICAL),
                "day one is a fever, not a neurological disease");

        // Late course (s ~ 0.9): the neuro-erosion has arrived, weakness dominates.
        java.util.Map<Syndrome, Double> late = presented(z, 0.9);
        assertTrue(late.containsKey(Syndromes.NEUROLOGICAL),
                "the closing stage erodes the mind");
        assertTrue(late.get(Syndromes.WEAKNESS) > early.get(Syndromes.WEAKNESS));
        assertTrue(late.containsKey(Syndromes.GASTROINTESTINAL), "nausea chests through mid-course");
    }

    @Test
    void theAntidoteIsTheOnlyAnswer() {
        DiseaseEngine engine = DiseaseEngine.predefined();
        DiseaseState state = new DiseaseState();
        state.add(seed());
        Disease zombification = engine.registry().byId("zombification");

        // Wrong class: the pharmacy's stock answers do nothing — the frame is the honesty.
        assertFalse(engine.treat(state, Treatment.of(TreatmentClass.ANTIBIOTIC)),
                "nothing bacterial is happening; antibiotics are a no-op");
        assertFalse(engine.treat(state, Treatment.of(TreatmentClass.ANTIVIRAL)),
                "synthetic antivirals do not reach this agent; the mis-match is the honesty");
        assertTrue(state.has(zombification), "and the case survives them both");

        // The antiserum dose is the whole cure.
        assertTrue(engine.treat(state, Treatment.of(TreatmentClass.ANTIDOTE)));
        assertFalse(state.has(zombification), "one full dose removes the case outright");
    }

    @Test
    void boardWiring() {
        assertEquals(Set.of(TreatmentClass.ANTIDOTE), new Zombification().treatableBy());
        assertEquals("Zombification", new Zombification().display());
        assertFalse(new Zombification().retainedOnDeath(),
                "a fresh body is a cured body for everything in the world so far");
    }
}
