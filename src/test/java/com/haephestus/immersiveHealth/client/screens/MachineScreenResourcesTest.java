package com.haephestus.immersiveHealth.client.screens;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the five machine screens' external assets: every plate they blit and the one label the
 * purifier draws must actually exist in the jar.
 *
 * <p>Same reasoning as {@code NutrientScreenResourcesTest}: a missing texture renders as the
 * purple/black chequer with nothing in the log, and a missing label key renders its raw id on screen
 * — both compile, both pass any code-level test, and only launching the game shows them. The lists
 * below are hardcoded rather than read from {@link MachineScreens} on purpose: loading that class
 * would pull in {@code ContainerPlateScreen} and the client-only screen hierarchy, which a pure unit
 * test cannot bootstrap. The duplication is the cost of testing it at all, and it is load-bearing —
 * a plate added to {@code MachineScreens} without a row here stops being covered.
 */
class MachineScreenResourcesTest {

    private static final String LANG = "assets/immersivehealth/lang/en_us.json";
    private static final String TEX_DIR = "assets/immersivehealth/textures/screens/";

    /** Every plate {@code MachineScreens} blits: the four machine plates plus the shared inventory. */
    private static final List<String> PLATES = List.of(
            "extract0", "inventury", "thickener", "purify2", "tube2", "chair");

    private static JsonObject lang() {
        try (InputStream in = MachineScreenResourcesTest.class.getClassLoader().getResourceAsStream(LANG)) {
            assertNotNull(in, "missing language file on the classpath: " + LANG);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            throw new AssertionError("could not read " + LANG, e);
        }
    }

    @Test
    void everyPlateExists() {
        for (String plate : PLATES) {
            String path = TEX_DIR + plate + ".png";
            assertNotNull(MachineScreenResourcesTest.class.getClassLoader().getResource(path),
                    "missing texture: " + path);
        }
    }

    @Test
    void purifyLabelHasATranslation() {
        JsonObject lang = lang();
        String key = "gui.immersivehealth.purify.label_purifying";
        assertTrue(lang.has(key), "missing translation: " + key);
        assertTrue(lang.get(key).isJsonPrimitive() && !lang.get(key).getAsString().isBlank(),
                "blank translation: " + key);
    }
}
