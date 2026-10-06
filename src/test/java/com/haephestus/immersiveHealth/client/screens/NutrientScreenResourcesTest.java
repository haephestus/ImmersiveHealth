package com.haephestus.immersiveHealth.client.screens;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Guards the nutrition screen's external assets: every label it can draw and every sprite it can
 * blit must actually exist in the jar.
 *
 * <p><b>This test exists because neither failure is caught anywhere else.</b> A label key with no
 * entry renders its raw id on screen — the player sees {@code gui.immersivehealth.nutrient.label__},
 * not an error — and a missing texture renders as the purple/black chequer with nothing in the log
 * at build time. Both shipped once already. The build compiles, the tests pass, and the screen is
 * still wrong; only launching the game reveals it. This is the cheapest place to catch it.
 *
 * <p>The lists below are the screen's contract with its assets. They must be updated alongside
 * {@code NutrientScreen.PAGES} and its fixed sprites — if a row is added to a page without a key
 * here, this test starts failing, which is the point. It cannot read {@code PAGES} directly without
 * loading a client-only class, so the duplication is deliberate and load-bearing rather than
 * accidental.
 */
class NutrientScreenResourcesTest {

    private static final String LANG = "assets/immersivehealth/lang/en_us.json";
    private static final String TEX_DIR = "assets/immersivehealth/textures/screens/";

    /** Every {@code label_} key a row on any of the three pages can request. */
    private static final List<String> LABEL_SUFFIXES = List.of(
            // page 1: macronutrients, hydration and electrolytes
            "protein", "saccharides", "fats_and_oil", "moisture_content",
            "sodium", "dietary_fiber", "energy",
            // page 2: minerals and trace elements
            "iron", "magnesium", "potassium", "calcium", "phosphorus", "zinc", "iodine",
            // page 3: vitamins
            "thiamin", "folate", "b12", "vitamin_c", "vitamin_a", "vitamin_d", "vitamin_e");

    /** Every slot icon named by PAGES, across all three pages. */
    private static final List<String> ICONS = List.of(
            "protein", "saccharides", "fats_and_oil", "water", "dietary_fiber",
            "inorganic_salt", "vitamin");

    /** Sprites drawn unconditionally: plate, body, page LED, and the four bar segments. */
    private static final List<String> FIXED_SPRITES = List.of(
            "ntri2", "dna2", "led", "bar1", "bar2", "bar3", "bar4", "forbar");

    private static JsonObject lang() {
        try (InputStream in = NutrientScreenResourcesTest.class.getClassLoader().getResourceAsStream(LANG)) {
            assertNotNull(in, "missing language file on the classpath: " + LANG);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            throw new AssertionError("could not read " + LANG, e);
        }
    }

    @Test
    void everyRowLabelHasATranslation() {
        JsonObject lang = lang();
        for (String suffix : LABEL_SUFFIXES) {
            String key = "gui.immersivehealth.nutrient.label_" + suffix;
            assertTrue(lang.has(key), "missing translation: " + key);
            assertTrue(lang.get(key).isJsonPrimitive()
                            && !lang.get(key).getAsString().isBlank(),
                    "blank translation: " + key);
        }
    }

    /**
     * The tooltip on a not-modelled row has to translate too. It is easy to forget because it is
     * not a row label, and forgetting it shows a raw key inside a tooltip, which is even harder to
     * spot in a screenshot than a raw row label.
     */
    @Test
    void notModelledTooltipHasATranslation() {
        JsonObject lang = lang();
        String key = "gui.immersivehealth.nutrient.not_modelled";
        assertTrue(lang.has(key), "missing translation: " + key);
    }

    @Test
    void everyRowIconExists() {
        for (String icon : ICONS) {
            String path = TEX_DIR + icon + ".png";
            assertNotNull(NutrientScreenResourcesTest.class.getClassLoader().getResource(path),
                    "missing texture: " + path);
        }
    }

    @Test
    void everyFixedSpriteExists() {
        for (String sprite : FIXED_SPRITES) {
            String path = TEX_DIR + sprite + ".png";
            assertNotNull(NutrientScreenResourcesTest.class.getClassLoader().getResource(path),
                    "missing texture: " + path);
        }
    }
}