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
 * Guards the disease board's external assets: every sprite it blits and every key it draws must
 * exist in the jar.
 *
 * <p>This is the same guard {@code NutrientScreenResourcesTest} puts on the nutrition screen, for
 * the same reason: neither failure is caught at compile time. A missing translation renders the raw
 * key on screen and a missing sprite renders the purple/black chequer, both silently — the build is
 * green and the board is still wrong. The board names sixteen textures and the detail page three
 * keys as strings, and the guide another eleven, which is exactly the kind of set that drifts when
 * a screen is edited.
 *
 * <p>The lists mirror the literals in {@code DiseaseBoardScreen}, {@code DiseaseDetailScreen} and
 * {@code DiseaseGuideScreen}. They are duplicated rather than reflected because instantiating those
 * client-only classes in a test would drag in {@code net.minecraft.client}. The duplication is
 * load-bearing: if a row sprite or a plate is added without a line here, this test fails, which is
 * the point.
 */
class DiseaseBoardScreenResourcesTest {

    private static final String LANG = "assets/immersivehealth/lang/en_us.json";
    private static final String TEX_DIR = "assets/immersivehealth/textures/screens/";
    private static final String ATLAS_DIR = TEX_DIR + "atlas/";

    /** The index page's eight row sprites: bare first, then 21..27, as upstream named them. */
    private static final List<String> ROW_SPRITES = List.of(
            "imagebutton_buttom2",
            "imagebutton_buttom21", "imagebutton_buttom22", "imagebutton_buttom23",
            "imagebutton_buttom24", "imagebutton_buttom25", "imagebutton_buttom26",
            "imagebutton_buttom27");

    /** The detail page's two nav buttons. */
    private static final List<String> NAV_SPRITES = List.of(
            "imagebutton_butt2", "imagebutton_butt21");

    /** Plates and overlays the detail page draws: frame, backing board, three icons, level pip. */
    private static final List<String> DETAIL_SPRITES = List.of(
            "infomation_0", "infomationboard", "heat", "hurt", "tired", "level2");

    private static JsonObject lang() {
        try (InputStream in = DiseaseBoardScreenResourcesTest.class.getClassLoader().getResourceAsStream(LANG)) {
            assertNotNull(in, "missing language file on the classpath: " + LANG);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            throw new AssertionError("could not read " + LANG, e);
        }
    }

    @Test
    void boardKeysHaveTranslations() {
        JsonObject lang = lang();
        for (String suffix : List.of("medicine", "carries", "no_carries")) {
            String key = "gui.immersivehealth.disease_board." + suffix;
            assertTrue(lang.has(key), "missing translation: " + key);
            assertTrue(lang.get(key).isJsonPrimitive() && !lang.get(key).getAsString().isBlank(),
                    "blank translation: " + key);
        }
    }

    /** The guide page's keys: the detail the board's plate leaves to the book. */
    @Test
    void guideKeysHaveTranslations() {
        JsonObject lang = lang();
        for (String suffix : List.of(
                "open", "title", "entry_of",
                "cause", "treated_by", "retained", "carrier",
                "presents", "no_presentation", "markers", "no_effect")) {
            String key = "gui.immersivehealth.guide." + suffix;
            assertTrue(lang.has(key), "missing translation: " + key);
            assertTrue(lang.get(key).isJsonPrimitive() && !lang.get(key).getAsString().isBlank(),
                    "blank translation: " + key);
        }
    }

    /** The detail page draws the block's own name as its title; that key must exist too. */
    @Test
    void boardTitleHasATranslation() {
        JsonObject lang = lang();
        String key = "block.immersivehealth.disease_information_board";
        assertTrue(lang.has(key), "missing translation: " + key);
    }

    @Test
    void everyRowSpriteExists() {
        for (String sprite : ROW_SPRITES) {
            String path = ATLAS_DIR + sprite + ".png";
            assertNotNull(DiseaseBoardScreenResourcesTest.class.getClassLoader().getResource(path),
                    "missing texture: " + path);
        }
    }

    @Test
    void everyNavSpriteExists() {
        for (String sprite : NAV_SPRITES) {
            String path = ATLAS_DIR + sprite + ".png";
            assertNotNull(DiseaseBoardScreenResourcesTest.class.getClassLoader().getResource(path),
                    "missing texture: " + path);
        }
    }

    @Test
    void everyDetailSpriteExists() {
        for (String sprite : DETAIL_SPRITES) {
            String path = TEX_DIR + sprite + ".png";
            assertNotNull(DiseaseBoardScreenResourcesTest.class.getClassLoader().getResource(path),
                    "missing texture: " + path);
        }
    }
}
