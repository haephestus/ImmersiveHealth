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
 * optional {@code debuffs} array of namespaced {@link Debuff} ids. A missing field is a default,
 * not an error — a syndrome with no debuffs is the tracked-but-silent case the model deliberately
 * supports. A malformed field throws: a debuff id that names nothing in the vocabulary
 * ({@link Debuffs}) is a mistake, not a default, and silently dropping it would hide it.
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

        List<Debuff> debuffs = new ArrayList<>();
        if (json.has("debuffs")) {
            for (JsonElement element : json.getAsJsonArray("debuffs")) {
                debuffs.add(parseDebuff(id, element));
            }
        }
        return new SyndromeDef(new Syndrome(id), display, debuffs);
    }

    /**
     * Resolves one debuff name, loudly refusing one the vocabulary does not know.
     *
     * <p>A syndrome naming a debuff the vocabulary has no definition for would silently lose that
     * symptom at the game boundary (the applier skips an unknown key). Failing here instead is the
     * same contract every other malformed field keeps: a pack's mistake is a load error, not a
     * quieter body.
     */
    private static Debuff parseDebuff(String syndromeId, JsonElement element) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException(
                    "syndrome " + syndromeId + " debuff must be a string id");
        }
        String debuffId = element.getAsString();
        Debuff debuff = new Debuff(debuffId);
        if (!Debuffs.knows(debuff)) {
            throw new IllegalArgumentException(
                    "syndrome " + syndromeId + " names unknown debuff: " + debuffId);
        }
        return debuff;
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
