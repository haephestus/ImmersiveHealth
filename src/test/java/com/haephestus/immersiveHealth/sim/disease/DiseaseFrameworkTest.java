package com.haephestus.immersiveHealth.sim.disease;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.DoubleSupplier;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.Micronutrients.Micronutrient;
import com.haephestus.immersiveHealth.capabilities.WoundType;
import com.haephestus.immersiveHealth.sim.disease.conditions.Anaemia;
import com.haephestus.immersiveHealth.sim.disease.conditions.Beriberi;
import com.haephestus.immersiveHealth.sim.disease.conditions.Cholera;
import com.haephestus.immersiveHealth.sim.disease.conditions.Dysentery;
import com.haephestus.immersiveHealth.sim.disease.conditions.MineralWeakness;
import com.haephestus.immersiveHealth.sim.disease.conditions.WoundInfection;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The disease framework end to end, on a build server.
 *
 * <p>These tests exist to pin the properties the design was chosen for, not just the happy path:
 * a cause decides treatment, several diseases share a syndrome, an exposure can seed more than one
 * disease at once, resistance stretches incubation, a deficiency is derived rather than stored,
 * and the two kinds of disease aggregate through one output. If a future change breaks one of
 * those, it fails here rather than in a dev client.
 */
class DiseaseFrameworkTest {

    private static final double EPS = 1.0E-9;

    /** Seeds whenever the chance is positive (every seed chance is < 1). */
    private static final DoubleSupplier ALWAYS = () -> 0.0;
    /** Seeds nothing (every seed chance is <= 0.9). */
    private static final DoubleSupplier NEVER = () -> 0.99;

    private final DiseaseEngine engine = DiseaseEngine.predefined();
    private final DiseaseState state = new DiseaseState();

    /** Pushes a store to an exact fraction of its pool (the constructor starts every store full). */
    private static void setFraction(Micronutrients micro, Micronutrient n, double fraction) {
        micro.set(n, fraction * micro.getMax(n));
    }

    /** A dirty cut: breaks skin and carries contamination, so a wound infection can take. */
    private static Exposure dirtyCut() {
        return Exposure.contaminatedWound(BodyRegion.LEFT_LEG, Set.of(WoundType.CUT), 0.8, 0.9);
    }

    private List<Disease> seed(Exposure exposure) {
        return engine.expose(state, exposure, ALWAYS, Host.neutral());
    }

    private void seedDirtyCut() {
        seed(dirtyCut());
    }

    /** The incubation a disease serves on a neutral body — base stretched by full resistance. */
    private int incubationOf(String diseaseId, Exposure exposure) {
        return ((SeededDisease) engine.registry().byId(diseaseId))
                .incubationTicks(exposure, Host.neutral());
    }

    private void tick(int ticks) {
        for (int i = 0; i < ticks; i++) {
            engine.tick(state, Host.neutral());
        }
    }

    private void activateDirtyCut() {
        tick(incubationOf("wound_infection", dirtyCut()));
    }

    private double syndrome(Map<Syndrome, Double> map, Syndrome syndrome) {
        return map.getOrDefault(syndrome, 0.0);
    }

    // --- registry / data integrity ---

    @Test
    @DisplayName("the registry partitions into seeded and deficiency diseases")
    void registryPartitions() {
        assertEquals(5, engine.registry().seededDiseases().size());
        assertEquals(3, engine.registry().deficiencyDiseases().size());
        assertTrue(engine.registry().byId("wound_infection") instanceof WoundInfection);
        assertTrue(engine.registry().byId("cholera") instanceof Cholera);
        assertTrue(engine.registry().byId("dysentery") instanceof Dysentery);
        assertTrue(engine.registry().byId("anaemia") instanceof Anaemia);
    }

    @Test
    @DisplayName("every named syndrome is loaded from JSON and the registry rejects duplicates")
    void syndromeDataIsComplete() {
        for (Syndrome syndrome : Syndromes.ALL) {
            assertTrue(engine.syndromeRegistry().contains(syndrome), syndrome + " must be defined");
        }
        SyndromeDef first = engine.syndromeRegistry().all().iterator().next();
        assertThrows(IllegalArgumentException.class,
                () -> new SyndromeRegistry(List.of(first, first)));
        assertThrows(IllegalArgumentException.class,
                () -> engine.syndromeRegistry().get(new Syndrome("does_not_exist")));
    }

    @Test
    @DisplayName("a syndrome defined with no effects is tracked but silent, not an error")
    void silentSyndromeIsLegal() {
        assertTrue(engine.syndromeRegistry().get(Syndromes.NEUROLOGICAL).tiers().isEmpty());
    }

    // --- syndrome JSON parsing ---

    @Test
    @DisplayName("a syndrome JSON file becomes a definition with its tiers")
    void parseReadsDisplayAndTiers() {
        JsonObject json = JsonParser.parseString("""
                {"display":"Test syndrome","effects":[
                  {"threshold":0.25,"effect":"minecraft:poison","amplifier":2,"duration":40}
                ]}""").getAsJsonObject();

        SyndromeDef def = SyndromeData.parse("test:foo", json);
        assertEquals("test:foo", def.syndrome().id());
        assertEquals("Test syndrome", def.display());
        assertEquals(1, def.tiers().size());
        assertEquals(0.25, def.tiers().get(0).threshold(), EPS);
        assertEquals("minecraft:poison", def.tiers().get(0).effectId());
        assertEquals(2, def.tiers().get(0).amplifier());
        assertEquals(40, def.tiers().get(0).durationTicks());
    }

    @Test
    @DisplayName("a tier with no effect id is rejected rather than silently dropped")
    void parseRejectsTierWithoutEffect() {
        JsonObject json = JsonParser.parseString(
                "{\"effects\":[{\"threshold\":0.5}]}").getAsJsonObject();
        assertThrows(IllegalArgumentException.class, () -> SyndromeData.parse("test:bad", json));
    }

    // --- seeding / incubation ---

    @Test
    @DisplayName("a contaminated cut seeds a wound infection at that region")
    void contaminatedCutSeedsWoundInfection() {
        List<Disease> seeded = seed(dirtyCut());
        assertTrue(seeded.contains(engine.registry().byId("wound_infection")));
        Condition condition = state.find(engine.registry().byId("wound_infection")).orElseThrow();
        assertEquals(BodyRegion.LEFT_LEG, condition.region());
        assertTrue(condition.isIncubating(), "wound infection incubates before it presents");
    }

    @Test
    @DisplayName("a high roll prevents an accepted exposure from seeding")
    void highRollPreventsSeeding() {
        assertTrue(engine.expose(state, dirtyCut(), NEVER, Host.neutral()).isEmpty());
        assertTrue(state.isEmpty());
    }

    @Test
    @DisplayName("a closed sprain seeds the dislocation, not a wound infection")
    void sprainSeedsDislocationNotInfection() {
        Exposure exposure = Exposure.wound(BodyRegion.RIGHT_LEG, Set.of(WoundType.SPRAIN), 0.9);
        seed(exposure);
        assertTrue(state.has(engine.registry().byId("bone_dislocation")));
        assertFalse(state.has(engine.registry().byId("wound_infection")));
    }

    // --- route-specific diseases (water-borne) ---

    @Test
    @DisplayName("a contaminated drink seeds the water-borne pair, systemically")
    void contaminatedDrinkSeedsWaterBorne() {
        List<Disease> seeded = seed(Exposure.contaminatedDrink(1.0, 0.9));
        assertEquals(Set.of("cholera", "dysentery"),
                seeded.stream().map(Disease::id).collect(java.util.stream.Collectors.toSet()));

        for (String id : List.of("cholera", "dysentery")) {
            Condition condition = state.find(engine.registry().byId(id)).orElseThrow();
            assertNull(condition.region(), id + " is systemic, not regional");
            assertTrue(condition.isIncubating(), id + " incubates before it presents");
        }
    }

    @Test
    @DisplayName("a wound never seeds a water-borne disease — the route is the disease's own")
    void woundDoesNotSeedWaterBorne() {
        seedDirtyCut();
        assertFalse(state.has(engine.registry().byId("cholera")));
        assertFalse(state.has(engine.registry().byId("dysentery")));
    }

    @Test
    @DisplayName("a clean drink is a hard guarantee, not a very low chance")
    void cleanDrinkDoesNotSeed() {
        // contamination 0.0 makes every water-borne seed chance 0.0; even the ALWAYS roll cannot
        // seed against it, which is what "purified" has to mean.
        assertTrue(seed(Exposure.contaminatedDrink(1.0, 0.0)).isEmpty());
        assertTrue(state.isEmpty());
    }

    @Test
    @DisplayName("the water-borne pair share a route and a cause but not a signature")
    void waterBorneShareRouteNotSignature() {
        seed(Exposure.contaminatedDrink(1.0, 1.0));
        tick(1800); // cholera's neutral-host incubation; dysentery's is shorter

        Map<Syndrome, Double> syndromes = engine.syndromes(state, Host.neutral());
        // Both upset the gut...
        assertTrue(syndrome(syndromes, Syndromes.GASTROINTESTINAL) > 0.9);
        // ...but cholera drains and collapses, dysentery invades and bleeds.
        assertTrue(syndrome(syndromes, Syndromes.METABOLIC_DEPRESSION) > 0.0, "cholera collapses");
        assertTrue(syndrome(syndromes, Syndromes.HAEMORRHAGIC) > 0.0, "dysentery bleeds");

        Markers markers = engine.markers(state, Host.neutral());
        assertTrue(markers.get(Marker.OSMOTIC_PRESSURE) > 0.0, "cholera's dehydration shows");
        assertTrue(markers.get(Marker.BASAL_FLOW) > 0.0, "dysentery's blood loss shows");
    }

    @Test
    @DisplayName("one exposure seeds every disease it can cause — co-occurrence is allowed")
    void exposureSeedsEveryAcceptedDisease() {
        // A single fall that both breaks skin and sprains the leg: two diseases, not one.
        Exposure exposure = Exposure.contaminatedWound(
                BodyRegion.LEFT_LEG, Set.of(WoundType.CUT, WoundType.SPRAIN), 0.9, 0.5);

        List<Disease> seeded = seed(exposure);
        assertEquals(Set.of("wound_infection", "bone_dislocation"),
                seeded.stream().map(Disease::id).collect(java.util.stream.Collectors.toSet()));
        assertEquals(2, state.size(), "both infections stand, each on its own case");
    }

    @Test
    @DisplayName("a disease presents only once its incubation ends")
    void incubationGatesPresentation() {
        seedDirtyCut();
        int incubation = incubationOf("wound_infection", dirtyCut());

        assertTrue(engine.syndromes(state, Host.neutral()).isEmpty(),
                "an incubating case has no presentation");
        tick(incubation - 1);
        assertTrue(engine.syndromes(state, Host.neutral()).isEmpty(), "still one tick short");
        tick(1);
        assertTrue(syndrome(engine.syndromes(state, Host.neutral()),
                Syndromes.LOCAL_INFLAMMATION) > 0.0, "now it presents");
    }

    @Test
    @DisplayName("resistance stretches incubation: a failing body incubates sooner than a whole one")
    void vitalityModifiesIncubation() {
        Exposure exposure = dirtyCut();
        SeededDisease woundInfection =
                (SeededDisease) engine.registry().byId("wound_infection");

        // Neutral host: 1200 * (0.5 + 1.0) = 1800.
        assertEquals(1800, woundInfection.incubationTicks(exposure, Host.neutral()));

        Host failing = new Host() {
            @Override public double deficiency(Micronutrient nutrient) { return 1.0; }
            @Override public double proteinFraction() { return 0.0; }
            @Override public double regionHealthFraction(BodyRegion region) { return 0.0; }
            @Override public boolean isFractured(BodyRegion region) { return false; }
            @Override public boolean hasWound(BodyRegion region, WoundType type) { return false; }
            @Override public double radiationDamage(BodyRegion region) { return 0.0; }
        };
        assertEquals(0.0, failing.vitality(), EPS);
        // 1200 * (0.5 + 0.0) = 600: the same dose takes hold in a third of the time.
        assertEquals(600, woundInfection.incubationTicks(exposure, failing));
    }

    // --- shared syndromes / markers ---

    @Test
    @DisplayName("two diseases share one syndrome and the severities fuzzy-OR")
    void sharedSyndromeAggregatesFuzzyOr() {
        seedDirtyCut(); // severity 0.7
        seed(Exposure.wound(BodyRegion.RIGHT_LEG, Set.of(WoundType.SPRAIN), 0.9)); // severity 0.85
        activateDirtyCut(); // both are now active

        // Wound infection contributes 0.7 to local inflammation; dislocation contributes
        // 0.85 * 0.5 = 0.425. Fuzzy-OR: 1 - (1-0.7)(1-0.425) = 0.8275.
        double local = syndrome(engine.syndromes(state, Host.neutral()),
                Syndromes.LOCAL_INFLAMMATION);
        assertEquals(0.8275, local, EPS);
        assertTrue(syndrome(engine.syndromes(state, Host.neutral()),
                Syndromes.MUSCULOSKELETAL) > 0.8);
    }

    @Test
    @DisplayName("bacteria raise neutrophils, viruses raise lymphocytes")
    void markersDistinguishCause() {
        seedDirtyCut();
        activateDirtyCut();
        Markers bacterial = engine.markers(state, Host.neutral());
        assertTrue(bacterial.get(Marker.NEUTROPHILS) > bacterial.get(Marker.LYMPHOCYTES));

        DiseaseState viralState = new DiseaseState();
        DiseaseEngine viralEngine = DiseaseEngine.predefined();
        Exposure pathogen = new Exposure(
                Exposure.Kind.PATHOGEN_CONTACT, 1.0, null, Set.of(), 0.0);
        viralEngine.expose(viralState, pathogen, ALWAYS, Host.neutral());
        int fluIncubation = ((SeededDisease) viralEngine.registry().byId("influenza"))
                .incubationTicks(pathogen, Host.neutral());
        for (int i = 0; i < fluIncubation; i++) {
            viralEngine.tick(viralState, Host.neutral());
        }
        Markers viral = viralEngine.markers(viralState, Host.neutral());
        assertTrue(viral.get(Marker.LYMPHOCYTES) > viral.get(Marker.NEUTROPHILS));
    }

    @Test
    @DisplayName("markers become the panel's integers in display order")
    void markersMapToBiomarkers() {
        seedDirtyCut();
        activateDirtyCut();
        Markers markers = engine.markers(state, Host.neutral());
        assertEquals(markers.percent(Marker.NEUTROPHILS), markers.toBiomarkers().neutrophils());
        assertEquals(markers.percent(Marker.LYMPHOCYTES), markers.toBiomarkers().lymphocytes());
    }

    // --- treatment ---

    @Test
    @DisplayName("the right class cures; the wrong class does nothing")
    void treatmentIsCauseSpecific() {
        seedDirtyCut();
        activateDirtyCut();

        assertFalse(engine.treat(state, Treatment.of(TreatmentClass.ANTIVIRAL)),
                "an antiviral must not touch a bacterium");
        assertEquals(1, state.size());

        assertTrue(engine.treat(state, Treatment.of(TreatmentClass.ANTIBIOTIC)));
        assertTrue(state.isEmpty(), "a full antibiotic course is a cure");
    }

    @Test
    @DisplayName("a partial treatment reduces but does not cure")
    void partialTreatmentReducesSeverity() {
        seedDirtyCut();
        activateDirtyCut();
        Condition condition = state.conditions().get(0);
        double before = condition.severity();

        engine.treat(state, new Treatment(TreatmentClass.ANTIBIOTIC, 0.5));
        assertEquals(before * 0.5, condition.severity(), EPS);
        assertEquals(1, state.size());
    }

    // --- deficiency diseases ---

    @Test
    @DisplayName("anaemia fuzzy-ORs iron, folate and B12 exactly as the old enum did")
    void anaemiaFuzzyOr() {
        Micronutrients micro = new Micronutrients();
        setFraction(micro, Micronutrient.IRON, 0.1); // severity 0.5
        Host host = Host.of(micro);
        Anaemia anaemia = new Anaemia();
        assertEquals(0.5, anaemia.severityFrom(host), EPS);

        setFraction(micro, Micronutrient.FOLATE, 0.1);
        assertEquals(0.75, anaemia.severityFrom(host), EPS);

        micro.set(Micronutrient.B12, 0);
        assertEquals(1.0, anaemia.severityFrom(host), EPS);
    }

    @Test
    @DisplayName("deficiency diseases present through the shared syndrome map")
    void deficiencyPresentsThroughSyndromes() {
        Micronutrients micro = new Micronutrients();
        setFraction(micro, Micronutrient.THIAMIN, 0); // beriberi severity 1
        Map<Syndrome, Double> syndromes = engine.deficiencySyndromes(Host.of(micro));
        assertEquals(1.0, syndrome(syndromes, Syndromes.METABOLIC_DEPRESSION), EPS);
    }

    @Test
    @DisplayName("mineral weakness is a fuzzy-OR over magnesium, potassium and phosphorus")
    void mineralWeaknessAggregates() {
        Micronutrients micro = new Micronutrients();
        setFraction(micro, Micronutrient.MAGNESIUM, 0.16); // severity 0.2
        setFraction(micro, Micronutrient.POTASSIUM, 0.16);
        setFraction(micro, Micronutrient.PHOSPHORUS, 0.16);
        MineralWeakness weakness = new MineralWeakness();
        assertEquals(1 - Math.pow(0.8, 3), weakness.severityFrom(Host.of(micro)), EPS);
        assertEquals(1 - Math.pow(0.8, 3),
                syndrome(engine.deficiencySyndromes(Host.of(micro)), Syndromes.WEAKNESS), EPS);
    }

    @Test
    @DisplayName("a full body has no deficiency disease and no markers")
    void fullBodyIsClean() {
        Host full = Host.of(new Micronutrients());
        assertTrue(engine.deficiencySyndromes(full).isEmpty());
        assertEquals(Markers.zeroed(), engine.markers(new DiseaseState(), full));
        for (DeficiencyDisease disease : engine.registry().deficiencyDiseases()) {
            assertEquals(0.0, disease.severityFrom(full), EPS, disease.id());
        }
    }

    @Test
    @DisplayName("beriberi is thiamin-only and cannot be raised by a salt deficiency")
    void beriberiIsThiaminOnly() {
        Micronutrients micro = new Micronutrients();
        setFraction(micro, Micronutrient.MAGNESIUM, 0);
        setFraction(micro, Micronutrient.POTASSIUM, 0);
        assertEquals(0.0, new Beriberi().severityFrom(Host.of(micro)), EPS);
        assertTrue(new MineralWeakness().severityFrom(Host.of(micro)) > 0.99);
    }

    // --- phase-gated treatment window (opt-in) ---

    @Test
    @DisplayName("the default response ignores phase entirely")
    void treatmentIsPhaseBlindByDefault() {
        seedDirtyCut();
        activateDirtyCut();
        // Same potency, before or after onset: the built-in diseases do not gate on phase.
        Condition condition = state.conditions().get(0);
        assertFalse(condition.isIncubating());
        assertEquals(Treatment.of(TreatmentClass.ANTIBIOTIC).potency(),
                condition.disease().responseTo(condition, Treatment.of(TreatmentClass.ANTIBIOTIC)),
                EPS);
    }

    @Test
    @DisplayName("incubation progress runs 0..1 across the window")
    void incubationProgressMeasuresWindow() {
        Condition condition = new Condition(new EarlyOnlyInfection(), BodyRegion.LEFT_LEG, 0.5);
        condition.setIncubationRemaining(100);

        assertEquals(0.0, condition.incubationProgress(), EPS); // caught this instant
        condition.tick(); // age 1, remaining 99
        assertEquals(0.01, condition.incubationProgress(), EPS);
        for (int i = 0; i < 99; i++) {
            condition.tick();
        }
        assertFalse(condition.isIncubating());
        assertEquals(1.0, condition.incubationProgress(), EPS); // onset
    }

    @Test
    @DisplayName("a disease can close its treatment window at onset")
    void treatmentWindowCanGateOnPhase() {
        DiseaseEngine windowed = new DiseaseEngine(
                new DiseaseRegistry(List.of(new EarlyOnlyInfection())), engine.syndromeRegistry());
        Exposure exposure = Exposure.wound(BodyRegion.LEFT_LEG, Set.of(WoundType.CUT), 0.3);

        DiseaseState during = new DiseaseState();
        windowed.expose(during, exposure, ALWAYS, Host.neutral());
        assertTrue(windowed.treat(during, Treatment.of(TreatmentClass.ANTIBIOTIC)),
                "the window is open while incubating");
        assertTrue(during.isEmpty(), "an early course cures it");

        DiseaseState after = new DiseaseState();
        windowed.expose(after, exposure, ALWAYS, Host.neutral());
        for (int i = 0; i < 150; i++) { // base 100 * 1.5 resistance = onset at 150
            windowed.tick(after, Host.neutral());
        }
        assertFalse(windowed.treat(after, Treatment.of(TreatmentClass.ANTIBIOTIC)),
                "the window is shut once it presents");
        assertEquals(1, after.size(), "the case survives the too-late course");
    }

    /**
     * A test-only disease proving the opt-in window: antibiotics work on the incubating case and
     * fail once it presents. Small on purpose — implementing a window is one method override.
     */
    private static final class EarlyOnlyInfection extends SeededDisease {

        EarlyOnlyInfection() {
            super("early_only", Cause.BACTERIAL);
        }

        @Override
        public boolean accepts(Exposure exposure) {
            return exposure.kind() == Exposure.Kind.WOUND;
        }

        @Override
        public double seedChance(Exposure exposure) {
            return 1.0;
        }

        @Override
        public int baseIncubationTicks(Exposure exposure) {
            return 100;
        }

        @Override
        public void contribute(double severity, BodyRegion region, Host host, SyndromeSink sink) {
            sink.add(Syndromes.LOCAL_INFLAMMATION, severity);
        }

        @Override
        public double responseTo(Condition condition, Treatment treatment) {
            return condition.isIncubating() ? super.responseTo(condition, treatment) : 0.0;
        }
    }
}
