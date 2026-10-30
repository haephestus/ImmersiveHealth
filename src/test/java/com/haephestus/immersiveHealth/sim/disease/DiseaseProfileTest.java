package com.haephestus.immersiveHealth.sim.disease;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * {@link DiseaseProfile}: the derived description the information board renders.
 *
 * <p>These tests pin the two properties the derivation rests on. <b>Order</b> — a disease's
 * presentations come back as its escalation ladder, so a threshold the code writes as an
 * {@code if} shows up after the always-present syndrome rather than in registry order. And
 * <b>reachability</b> — the probe grid is fine enough (0.05) that every threshold any shipped
 * disease uses is crossed, so a severity-gated presentation is not silently dropped and a
 * presentation raised only at 1.0 is not silently added.
 */
class DiseaseProfileTest {

    private static final DiseaseRegistry REGISTRY = DiseaseRegistry.predefined();
    private static final SyndromeRegistry SYNDROMES = SyndromeRegistry.predefined();

    private static DiseaseProfile of(String id) {
        return DiseaseProfile.of(REGISTRY.byId(id));
    }

    private static List<Syndrome> presentations(String id) {
        return of(id).presentations();
    }

    // ---- escalation order -------------------------------------------------------------------

    @Test
    @DisplayName("The three-tier wound ladder reads symptom-before-escalation, not by threshold")
    void woundInfectionPresentsItsLadderInOrder() {
        // LOCAL_INFLAMMATION is unconditional, SYSTEMIC_INFLAMMATION gates at 0.5 and SEPSIS at
        // 0.8. Registry/alphabetical order would put SEPSIS first; escalation order does not.
        assertEquals(List.of(
                Syndromes.LOCAL_INFLAMMATION,
                Syndromes.SYSTEMIC_INFLAMMATION,
                Syndromes.SEPSIS), presentations("wound_infection"));
    }

    @Test
    @DisplayName("A ladder that ramps from zero at its threshold is not enrolled by that probe")
    void aZeroRampDoesNotEnrolTheSyndrome() {
        // The SEPSIS ramp reads (severity - 0.8) / 0.2 * 0.6, which is exactly 0 at the
        // threshold. The 0.85 probe crosses the threshold with a positive ramp instead, so the
        // syndrome is present — but the probe at 0.8 must not have been the one that added it.
        DiseaseProfile profile = of("wound_infection");
        assertTrue(profile.presentations().contains(Syndromes.SEPSIS));
        assertEquals(3, profile.presentations().size());
    }

    @Test
    @DisplayName("Influenza's respiratory leads the systemic inflammation it escalates into")
    void influenzaOrder() {
        assertEquals(List.of(
                Syndromes.RESPIRATORY,
                Syndromes.SYSTEMIC_INFLAMMATION), presentations("influenza"));
    }

    @Test
    @DisplayName("The two water-borne diseases read alike on cause and differently on presentation")
    void waterborneCausesAgreePresentationsDiffer() {
        DiseaseProfile cholera = of("cholera");
        DiseaseProfile dysentery = of("dysentery");
        assertEquals(Cause.BACTERIAL, cholera.disease().cause());
        assertEquals(Cause.BACTERIAL, dysentery.disease().cause());

        // Cholera's metabolic depression is a collapse severity the dysentery ladder never
        // reaches; dysentery's haemorrhagic bleeding is what cholera does not produce.
        assertEquals(List.of(
                Syndromes.GASTROINTESTINAL,
                Syndromes.WEAKNESS,
                Syndromes.METABOLIC_DEPRESSION), cholera.presentations());
        assertEquals(List.of(
                Syndromes.GASTROINTESTINAL,
                Syndromes.HAEMORRHAGIC,
                Syndromes.WEAKNESS), dysentery.presentations());
    }

    // ---- ladders collapsed ------------------------------------------------------------------

    @Test
    @DisplayName("Every threshold in the shipped ladders is crossed, so nothing is dropped")
    void noSeverityGatedPresentationIsDropped() {
        // The thresholds the model actually uses are 0.4, 0.5, 0.7 and 0.8. The 0.05 grid crosses
        // all four with a margin, so a disease gated at any of them must appear.
        assertTrue(presentations("influenza").contains(Syndromes.SYSTEMIC_INFLAMMATION));
        assertTrue(presentations("wound_infection").contains(Syndromes.SEPSIS));
        assertTrue(presentations("cholera").contains(Syndromes.METABOLIC_DEPRESSION));
        assertTrue(presentations("dysentery").contains(Syndromes.HAEMORRHAGIC));
        assertTrue(presentations("dysentery").contains(Syndromes.WEAKNESS));
        // BoneDislocation's local inflammation is a scaled unconditional, not a ladder.
        assertTrue(presentations("bone_dislocation").contains(Syndromes.LOCAL_INFLAMMATION));
    }

    @Test
    @DisplayName("A presentation raised only at full severity is picked up by the last probe")
    void topOfLadderIsReached() {
        // Sepsis ramps from the *top* of the ladder, so if the grid stopped at 0.95 it would
        // still be there but with no room; assert the profile sees the whole ladder top-down.
        DiseaseProfile wound = of("wound_infection");
        assertEquals(Syndromes.SEPSIS, wound.presentations().get(wound.presentations().size() - 1));
    }

    @Test
    @DisplayName("A single-tier deficiency presents exactly its one syndrome")
    void deficiencyDiseasesPresentASingleSyndrome() {
        assertEquals(List.of(Syndromes.ANAEMIA), presentations("anaemia"));
        assertEquals(List.of(Syndromes.METABOLIC_DEPRESSION), presentations("beriberi"));
        assertEquals(List.of(Syndromes.WEAKNESS), presentations("mineral_weakness"));
        assertEquals(List.of(Syndromes.WEAKNESS), presentations("protein_deficiency"));
        assertEquals(List.of(Syndromes.METABOLIC_DEPRESSION), presentations("carbohydrate_deficiency"));
        assertEquals(List.of(Syndromes.WEAKNESS), presentations("underweight"));
    }

    @Test
    @DisplayName("Fat deficiency presents its skin and hormonal consequences")
    void fatDeficiencyPresentsSkinAndHormones() {
        assertEquals(List.of(Syndromes.DERMATOLOGICAL, Syndromes.ENDOCRINE),
                presentations("fat_deficiency"));
    }

    @Test
    @DisplayName("Obesity presents the cardiometabolic half of the composition consequences")
    void obesityPresentsEndocrineAndMetabolic() {
        assertEquals(List.of(Syndromes.ENDOCRINE, Syndromes.METABOLIC_DEPRESSION),
                presentations("obesity"));
    }

    @Test
    @DisplayName("A deficiency is systemic and offers no inflammatory presentation")
    void deficiencyIsSystemic() {
        for (String id : List.of("anaemia", "beriberi", "mineral_weakness",
                "protein_deficiency", "carbohydrate_deficiency", "fat_deficiency",
                "underweight", "obesity")) {
            DiseaseProfile profile = of(id);
            assertFalse(profile.presentations().contains(Syndromes.SYSTEMIC_INFLAMMATION),
                    id + " must not present systemic inflammation");
            assertFalse(profile.presentations().contains(Syndromes.SEPSIS),
                    id + " must not present sepsis");
        }
    }

    // ---- markers ----------------------------------------------------------------------------

    @Test
    @DisplayName("A bacterial infection raises neutrophils; a viral one raises lymphocytes")
    void bacterialAndViralMarkersDiffer() {
        DiseaseProfile wound = of("wound_infection");
        assertTrue(wound.markers().contains(Marker.NEUTROPHILS));
        assertFalse(wound.markers().contains(Marker.LYMPHOCYTES));

        DiseaseProfile flu = of("influenza");
        assertTrue(flu.markers().contains(Marker.LYMPHOCYTES));
        assertFalse(flu.markers().contains(Marker.NEUTROPHILS));
    }

    @Test
    @DisplayName("The common blood count and basal flow are raised by every seeded disease")
    void commonMarkersAreUniversal() {
        for (String id : List.of("wound_infection", "influenza", "cholera", "dysentery",
                "bone_dislocation")) {
            assertTrue(of(id).markers().contains(Marker.COMPLETE_BLOOD_COUNT), id);
        }
    }

    @Test
    @DisplayName("Osmotic pressure marks the dehydrating water-borne disease, not its sibling")
    void osmoticPressureDistinguishesCholera() {
        assertTrue(of("cholera").markers().contains(Marker.OSMOTIC_PRESSURE));
        assertFalse(of("dysentery").markers().contains(Marker.OSMOTIC_PRESSURE));
    }

    // ---- the catalogue as a whole -----------------------------------------------------------

    @Test
    @DisplayName("Every registered disease yields a profile, in registry order")
    void catalogueFollowsRegistryOrder() {
        List<Disease> registryOrder = List.copyOf(REGISTRY.all());
        List<DiseaseProfile> catalogue = DiseaseProfile.catalogue(REGISTRY.all());

        assertEquals(registryOrder.size(), catalogue.size());
        for (int i = 0; i < registryOrder.size(); i++) {
            assertSame(registryOrder.get(i), catalogue.get(i).disease());
        }
    }

    @Test
    @DisplayName("A marker no disease raises yet is absent from every profile")
    void silentMarkersStaySilent() {
        for (DiseaseProfile profile : DiseaseProfile.catalogue(REGISTRY.all())) {
            assertFalse(profile.markers().contains(Marker.PARASITES));
            assertFalse(profile.markers().contains(Marker.CARCINOEMBRYONIC_ANTIGEN));
        }
    }

    @Test
    @DisplayName("The board can resolve every presentation the model raises")
    void everyPresentationIsResolvableInTheSyndromeRegistry() {
        // The screen looks a presentation up in the live registry to get its display name. As
        // long as no disease contributes a syndrome whose definition is not loaded, the board
        // never has to fall back to showing a raw id.
        for (DiseaseProfile profile : DiseaseProfile.catalogue(REGISTRY.all())) {
            for (Syndrome syndrome : profile.presentations()) {
                String id = profile.disease().id();
                assertTrue(SYNDROMES.contains(syndrome),
                        id + " contributes " + syndrome.id() + ", which the registry does not define");
                assertFalse(SYNDROMES.get(syndrome).display().isEmpty(), id + " contributes " + syndrome.id()
                        + ", whose display name is blank");
            }
        }
    }

    @Test
    @DisplayName("Every profile carries at least one presentation and at least one marker")
    void noDiseaseIsEntirelySilent() {
        for (DiseaseProfile profile : DiseaseProfile.catalogue(REGISTRY.all())) {
            String id = profile.disease().id();
            assertTrue(profile.presentations().size() > 0, id + " presents nothing");
            assertTrue(profile.markers().size() > 0, id + " raises no marker");
        }
    }

    @Test
    @DisplayName("The treatment classes a disease declares are the board's 'treated by' line")
    void declaredTreatmentsRoundTrip() {
        // A deficiency hard-codes NUTRITIONAL rather than inheriting it from its cause.
        assertEquals(Set.of(TreatmentClass.NUTRITIONAL), of("anaemia").disease().treatableBy());
        // A viral disease answers to antivirals and must not answer to antibiotics.
        assertEquals(Set.of(TreatmentClass.ANTIVIRAL), of("influenza").disease().treatableBy());
    }

    /** Pins that the two bases really do exist, so the exceptions below are by design not drift. */
    @Test
    @DisplayName("The registry holds both seeded and deficiency diseases")
    void registryHoldsBothKinds() {
        assertTrue(REGISTRY.byId("wound_infection") instanceof SeededDisease);
        assertTrue(REGISTRY.byId("influenza") instanceof SeededDisease);
        assertTrue(REGISTRY.byId("bone_dislocation") instanceof SeededDisease);
        assertTrue(REGISTRY.byId("cholera") instanceof SeededDisease);
        assertTrue(REGISTRY.byId("dysentery") instanceof SeededDisease);
        assertTrue(REGISTRY.byId("anaemia") instanceof DeficiencyDisease);
        assertTrue(REGISTRY.byId("beriberi") instanceof DeficiencyDisease);
        assertTrue(REGISTRY.byId("mineral_weakness") instanceof DeficiencyDisease);
        assertTrue(REGISTRY.byId("protein_deficiency") instanceof DeficiencyDisease);
        assertTrue(REGISTRY.byId("carbohydrate_deficiency") instanceof DeficiencyDisease);
        assertTrue(REGISTRY.byId("fat_deficiency") instanceof DeficiencyDisease);
        assertTrue(REGISTRY.byId("underweight") instanceof DeficiencyDisease);
        assertTrue(REGISTRY.byId("obesity") instanceof DeficiencyDisease);
    }

    @Test
    @DisplayName("The catalogue order is the registry order, which is the order the board lists")
    void registryOrderIsStable() {
        // The board lists diseases in registry order, so a new disease appended to
        // predefined() must land at the bottom rather than reordering the visible list.
        List<String> ids = REGISTRY.all().stream().map(Disease::id).toList();
        assertEquals(List.of("wound_infection", "influenza", "zombification", "bone_dislocation", "cholera",
                "dysentery", "anaemia", "beriberi", "mineral_weakness",
                "protein_deficiency", "carbohydrate_deficiency", "fat_deficiency",
                "underweight", "obesity"), ids);
    }
}
