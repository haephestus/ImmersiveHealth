package com.haephestus.immersiveHealth.content;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.sim.disease.SyndromeData;
import com.haephestus.immersiveHealth.sim.disease.SyndromeDef;
import com.haephestus.immersiveHealth.sim.disease.SyndromeRegistry;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * Loads syndrome definitions from datapacks at {@code data/<ns>/syndromes/<name>.json}.
 *
 * <p><b>The datapack is authoritative; the shipped files are the default.</b> On every resource
 * reload this scans every loaded pack, parses each syndrome with {@link SyndromeData}, and swaps
 * the resulting {@link SyndromeRegistry} into {@link SyndromeDefinitions} — which is the object
 * the disease engine reads through. That ordering is what lets a pack tune a ladder or add a
 * presentation with no recompile, and what makes {@code /reload} enough to see the change.
 *
 * <p>One malformed file is logged and skipped rather than thrown, the same contract
 * {@code NutritionDataLoader} keeps: a pack that is mostly right should behave mostly right
 * instead of costing the player every other syndrome. A file that parses but names a bad effect
 * is caught later, at the game boundary, when the effect id is resolved.
 */
public class SyndromeReloadListener extends SimpleJsonResourceReloadListener {

    public static final String DIRECTORY = "syndromes";

    public SyndromeReloadListener() {
        super(new Gson(), DIRECTORY);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> resources, ResourceManager manager,
                         ProfilerFiller profiler) {
        List<SyndromeDef> parsed = new ArrayList<>(resources.size());
        for (Map.Entry<ResourceLocation, JsonElement> entry : resources.entrySet()) {
            ResourceLocation id = entry.getKey();
            try {
                parsed.add(SyndromeData.parse(id.toString(), entry.getValue().getAsJsonObject()));
            } catch (RuntimeException e) {
                ImmersiveHealth.LOGGER.warn(
                        "Skipping malformed syndrome data {}: {}", id, e.toString());
            }
        }
        SyndromeDefinitions.set(new SyndromeRegistry(parsed));
    }
}
