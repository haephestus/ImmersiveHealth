package com.haephestus.immersiveHealth.nutrition;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.HashMap;
import java.util.Map;

/**
 * Loads per-item nutrient content from datapacks at {@code data/<ns>/nutrition/<item>.json}.
 *
 * <p><b>This is the authoritative source. The Java table in {@link NutritionValues} is the
 * fallback.</b> That ordering is what makes modded food possible without a compile-time
 * dependency on the mod: Farmer's Delight meals are described as JSON that ships in a datapack,
 * so this mod never imports {@code farmerdelight} — it just reads the recipes and writes files
 * (see D-028).
 *
 * <h2>Format</h2>
 * <pre>{@code
 * {
 *   "protein": 26.0, "carbohydrate": 0.0, "fat": 15.0,
 *   "iron": 2.6, "folate": 0.006, "b12": 2.4, "thiamin": 0.09,
 *   "vitamin_c": 0.0, "vitamin_a": 0.5, "vitamin_d": 0.01, "vitamin_e": 0.6,
 *   "magnesium": 21.0, "potassium": 318.0, "calcium": 12.0, "phosphorus": 194.0,
 *   "zinc": 4.5, "iodine": 0.1,
 *   "sodium_mg": 70.0, "fiber_g": 0.0,
 *   "per": "serving",
 *   "source": "USDA FoodData Central 2023",
 *   "derived_from": "farmerdelight:skillet_bacon_and_eggs",
 *   "derivation": "sum"
 * }
 * }</pre>
 *
 * <p><b>Every nutrient is optional and omitting one means NOT MODELLED, not zero</b> — the D-026
 * contract, enforced here at the boundary so no hand-authored file can quietly turn "unknown"
 * into "none".
 *
 * <p>{@code derived_from} and {@code derivation} are not read by the game. They exist so a
 * generated number can be traced to the recipe and policy that produced it, which is the
 * difference between a dataset a reviewer can check and one they have to trust.
 */
public class NutritionDataLoader extends SimpleJsonResourceReloadListener {

    public static final String DIRECTORY = "nutrition";

    /** Populated on load; read on every tooltip render, so it is replaced wholesale, never mutated. */
    private static volatile Map<String, NutritionValues.Values> loaded = Map.of();

    public NutritionDataLoader() {
        super(new com.google.gson.Gson(), DIRECTORY);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> resources, ResourceManager manager,
                         ProfilerFiller profiler) {
        Map<String, NutritionValues.Values> parsed = new HashMap<>(resources.size());
        for (Map.Entry<ResourceLocation, JsonElement> entry : resources.entrySet()) {
            ResourceLocation id = entry.getKey();
            // File names are the ITEM's path, so the resource location's path is the food and
            // its namespace is the namespace of the item — which is why this round-trips
            // straight back through NutritionValues.byKey.
            String itemPath = id.getNamespace() + ":" + id.getPath();
            try {
                parsed.put(itemPath, read(entry.getValue().getAsJsonObject()));
            } catch (RuntimeException e) {
                // One malformed file must not cost the player every other food's data, so this
                // is logged and skipped rather than thrown. A datapack that is mostly right
                // should behave mostly right.
                com.haephestus.immersiveHealth.ImmersiveHealth.LOGGER.warn(
                        "Skipping malformed nutrition data {}: {}", itemPath, e.toString());
            }
        }
        loaded = Map.copyOf(parsed);
    }

    private static NutritionValues.Values read(JsonObject json) {
        return new NutritionValues.Values(
                number(json, "protein"),
                number(json, "carbohydrate"),
                number(json, "fat"),
                number(json, "iron"),
                number(json, "folate"),
                number(json, "b12"),
                number(json, "thiamin"),
                number(json, "vitamin_c"),
                number(json, "vitamin_a"),
                number(json, "vitamin_d"),
                number(json, "vitamin_e"),
                number(json, "magnesium"),
                number(json, "potassium"),
                number(json, "calcium"),
                number(json, "phosphorus"),
                number(json, "zinc"),
                number(json, "iodine"),
                number(json, "sodium_mg"),
                number(json, "fiber_g"),
                // A datapack row is always a measurement. The estimated flag exists for the
                // tag-derived fallback only, and derived for the recipe-deriver (D-075) —
                // neither is ever produced by this loader, so a pack author cannot
                // accidentally ship a guess wearing a measurement's authority.
                false,
                false);
    }

    /** Missing or non-numeric means NOT MODELLED. That is the whole point of this method. */
    private static double number(JsonObject json, String key) {
        JsonElement e = json.get(key);
        if (e == null || !e.isJsonPrimitive()) return NutritionValues.Values.NOT_MODELLED;
        JsonPrimitive p = e.getAsJsonPrimitive();
        if (!p.isNumber()) return NutritionValues.Values.NOT_MODELLED;
        double v = p.getAsDouble();
        return Double.isFinite(v) ? v : NutritionValues.Values.NOT_MODELLED;
    }

    /** Datapack value for a normalised registry path, or null if no pack supplies one. */
    static NutritionValues.Values loaded(String normalisedPath) {
        return loaded.get(normalisedPath);
    }

    public static int loadedCount() {
        return loaded.size();
    }
}
