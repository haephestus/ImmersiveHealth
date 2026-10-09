package com.haephestus.immersiveHealth.sim.disease;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Turns a syndrome's JSON into a {@link SyndromeDef}, and loads the first-party set from the
 * classpath.
 *
 * <p>This is the reader half of "syndromes are data". It depends on Gson and the classpath only —
 * no Minecraft types — so the same parser is used by the game's datapack reload listener (which
 * hands it a parsed {@link JsonObject} from the resource manager) and by
 * {@link SyndromeRegistry#predefined()} (which reads the files shipped in the jar). One format,
 * two sources, so a pack override and the built-in default cannot drift in behaviour.
 *
 * <p>The JSON is deliberately small and total: an object with an optional {@code display} and an
 * optional {@code effects} array. A missing field is a default, not an error — a syndrome with no
 * effects is the tracked-but-silent case the model deliberately supports. A malformed field, by
 * contrast, throws, because silently dropping a symptom named in a pack would hide the mistake.
 */
public final class SyndromeData {

    private SyndromeData() {}

    /**
     * Parses one syndrome.
     *
     * @param id   the full namespaced id, e.g. {@code immersivehealth:respiratory}
     * @param json the file body
     */
    public static SyndromeDef parse(String id, JsonObject json) {
        String display = json.has("display") ? json.get("display").getAsString() : id;

        List<SymptomTier> tiers = new ArrayList<>();
        if (json.has("effects")) {
            JsonArray effects = json.getAsJsonArray("effects");
            for (JsonElement element : effects) {
                tiers.add(parseTier(id, element.getAsJsonObject()));
            }
        }
        return new SyndromeDef(new Syndrome(id), display, tiers);
    }

    private static SymptomTier parseTier(String syndromeId, JsonObject json) {
        double threshold = require(json, "threshold", syndromeId).getAsDouble();
        String effect = require(json, "effect", syndromeId).getAsString();
        int amplifier = json.has("amplifier") ? json.get("amplifier").getAsInt() : 0;
        int duration = json.has("duration") ? json.get("duration").getAsInt() : 200;
        return new SymptomTier(threshold, effect, amplifier, duration);
    }

    private static JsonElement require(JsonObject json, String field, String syndromeId) {
        JsonElement value = json.get(field);
        if (value == null || value.isJsonNull()) {
            throw new IllegalArgumentException(
                    "syndrome " + syndromeId + " effect is missing required field '" + field + "'");
        }
        return value;
    }

    /**
     * The first-party definitions, read from the files shipped at
     * {@code data/immersivehealth/syndromes/}. Every key in {@link Syndromes#ALL} must have one;
     * a missing file is a packaging error and fails loudly.
     */
    public static List<SyndromeDef> builtInDefinitions() {
        List<SyndromeDef> definitions = new ArrayList<>();
        for (Syndrome syndrome : Syndromes.ALL) {
            definitions.add(load(syndrome));
        }
        return List.copyOf(definitions);
    }

    private static SyndromeDef load(Syndrome syndrome) {
        String resource = resourcePath(syndrome);
        try (InputStream in = SyndromeData.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("missing built-in syndrome file: " + resource);
            }
            JsonObject json = JsonParser.parseReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            SyndromeDef def = parse(syndrome.id(), json);
            if (!def.syndrome().equals(syndrome)) {
                throw new IllegalStateException("syndrome file " + resource
                        + " declares " + def.syndrome().id() + " but is filed as " + syndrome.id());
            }
            return def;
        } catch (java.io.IOException e) {
            throw new IllegalStateException("could not read built-in syndrome file: " + resource, e);
        }
    }

    /** {@code immersivehealth:respiratory} -> {@code /data/immersivehealth/syndromes/respiratory.json}. */
    private static String resourcePath(Syndrome syndrome) {
        String id = syndrome.id();
        int colon = id.indexOf(':');
        if (colon <= 0 || colon == id.length() - 1) {
            throw new IllegalArgumentException("syndrome id is not namespaced: " + id);
        }
        String namespace = id.substring(0, colon);
        String path = id.substring(colon + 1);
        return "/data/" + namespace + "/syndromes/" + path + ".json";
    }
}
