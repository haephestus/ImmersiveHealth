package com.haephestus.immersiveHealth.events;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.capabilities.Ailments;
import com.haephestus.immersiveHealth.capabilities.AilmentsProvider;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.InjuryProvider;
import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.MicronutrientProvider;
import com.haephestus.immersiveHealth.capabilities.Nutrition;
import com.haephestus.immersiveHealth.capabilities.NutritionProvider;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.content.DiseaseFramework;
import com.haephestus.immersiveHealth.sim.BodyDamage;
import com.haephestus.immersiveHealth.sim.DamageProfile;
import com.haephestus.immersiveHealth.sim.SymptomScaling;
import com.haephestus.immersiveHealth.sim.disease.Exposure;
import com.haephestus.immersiveHealth.sim.disease.Host;
import com.haephestus.immersiveHealth.sim.disease.Syndrome;
import com.haephestus.immersiveHealth.sim.disease.SyndromeDef;
import com.haephestus.immersiveHealth.sim.disease.SyndromeRegistry;
import com.haephestus.immersiveHealth.sim.disease.SymptomTier;

import java.util.Map;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Drives the disease model against the live player: advances cases each tick, turns real events
 * into {@link Exposure}s, and is the one place a syndrome becomes a mob effect.
 *
 * <p>This class is the game boundary. It is the only place that knows how to read the body's
 * capabilities into a {@link Host}, and the only place that knows a hit is a wound exposure — the
 * {@code sim.disease} model itself never touches a player (D-044). Everything here is translation
 * plus routing; every rule lives in the framework.
 *
 * <p><b>One applier, two gates.</b> Deficiency syndromes and seeded-disease syndromes both come
 * out of the same engine, so they are applied by the same code path here rather than each system
 * owning its own copy — which is what used to make a deficiency apply twice the moment seeded
 * symptoms were wired. The two sources keep separate switches, though: deficiency symptoms answer
 * to {@code enableNutrition} (they <em>are</em> the nutrition system's readout) and seeded
 * symptoms answer to {@code enableDiseases}. Turning nutrition off must not silence a bacterial
 * infection, and turning disease off must not silence anaemia.
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealth.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class DiseaseEvents {

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Player player = event.player;
        if (player.level().isClientSide) return;

        applyDeficiencySymptoms(player);
        applySeededSymptoms(player);
    }

    /**
     * The nutritional-deficiency half: reads the micronutrient capability, which is all a
     * deficiency disease needs to grade itself, and applies its syndromes.
     */
    private static void applyDeficiencySymptoms(Player player) {
        if (!IHConfig.ENABLE_NUTRITION.get()) return;
        double strength = IHConfig.MICRONUTRIENT_SYMPTOM_STRENGTH.get();
        if (strength <= 0.0) return;

        Micronutrients micro = player.getCapability(MicronutrientProvider.MICRONUTRIENTS).orElse(null);
        if (micro == null) return;
        applySymptoms(player, DiseaseFramework.engine().deficiencySyndromes(Host.of(micro)), strength);
    }

    /**
     * The seeded-disease half: advances every stored case, then applies the syndromes it presents.
     *
     * <p>Progression runs even when the symptom slider is at zero — a case still incubates,
     * worsens and can be treated, it just is not felt. That separation is the same promise the
     * nutrition slider makes: muting symptoms does not pause the model.
     */
    private static void applySeededSymptoms(Player player) {
        if (!IHConfig.ENABLE_DISEASES.get()) return;

        Ailments ailments = player.getCapability(AilmentsProvider.AILMENTS).orElse(null);
        if (ailments == null || ailments.state().isEmpty()) return;
        Host host = hostOf(player);
        if (host == null) return;

        DiseaseFramework.engine().tick(ailments.state(), host);

        double strength = IHConfig.DISEASE_SYMPTOM_STRENGTH.get();
        if (strength <= 0.0) return;
        applySymptoms(player, DiseaseFramework.engine().seededSyndromes(ailments.state(), host), strength);
    }

    /**
     * Turns an aggregated syndrome map into effect instances.
     *
     * <p>Effects are renewed with a fresh fixed duration each tick rather than cleared explicitly,
     * so a body that recovers simply stops being re-applied — the same shape {@code ThirstEvents}
     * uses. Strength 0.0 cannot reach here (both callers check), but the guard stays so the method
     * is safe standalone. Threshold semantics are {@link SymptomScaling}'s: any positive strength
     * keeps the amplifier-0 tier, amplifier 1 needs full strength.
     *
     * <p>Effects are applied with particles off, matching the deficiency pass this replaces.
     */
    private static void applySymptoms(Player player, Map<Syndrome, Double> syndromes, double strength) {
        if (strength <= 0.0 || syndromes.isEmpty()) return;
        SyndromeRegistry registry = DiseaseFramework.engine().syndromeRegistry();
        for (Map.Entry<Syndrome, Double> entry : syndromes.entrySet()) {
            SyndromeDef definition = registry.get(entry.getKey());
            for (SymptomTier tier : definition.activeTiers(entry.getValue())) {
                if (!SymptomScaling.applies(strength, tier.amplifier())) {
                    continue;
                }
                MobEffect effect = effectById(tier.effectId());
                if (effect == null) {
                    continue;
                }
                player.addEffect(new MobEffectInstance(
                        effect, tier.durationTicks(), tier.amplifier(), false, false, false));
            }
        }
    }

    /**
     * Resolves a syndrome's effect id at the game boundary.
     *
     * <p>This is the one place the data-driven syndrome set touches a vanilla registry: the sim
     * stores ids, and the game resolves them here. A null result (an effect id that names nothing)
     * is skipped rather than crashing — a pack that adds a syndrome naming a missing effect should
     * lose that symptom, not the tick.
     */
    private static MobEffect effectById(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key == null ? null : ForgeRegistries.MOB_EFFECTS.getValue(key);
    }

    /**
     * Turns one hit into a wound exposure and offers it to the disease model.
     *
     * <p>Called from {@code DamageEvents} with the {@link BodyDamage.Result} the hit already
     * produced, so the wound set and the region are the ones the trauma model actually applied —
     * this does not re-resolve the hit and cannot disagree with the injury that was dealt. A
     * lethal hit is skipped: the player is dead, and seeding a disease onto a corpse only leaves a
     * case to carry through a respawn that wipes it anyway.
     */
    public static void exposeWound(Player player, BodyDamage.Result result, DamageProfile profile) {
        if (!IHConfig.ENABLE_DISEASES.get()) return;
        if (result.isLethal() || result.getWounds().isEmpty()) return;

        Ailments ailments = player.getCapability(AilmentsProvider.AILMENTS).orElse(null);
        if (ailments == null) return;
        Host host = hostOf(player);
        if (host == null) return;

        Exposure exposure = Exposure.wound(
                result.getRegion(), result.getWounds(), BodyDamage.woundSeverity(result, profile));
        // The engine draws one roll per disease it could seed, so it is handed the player's RNG
        // rather than a single pre-drawn number. See DiseaseEngine#expose.
        DiseaseFramework.engine().expose(
                ailments.state(), exposure, player.getRandom()::nextDouble, host);
    }

    /**
     * Turns a contaminated drink into a water exposure and offers it to the disease model.
     *
     * <p>Called from both drink paths once the water has actually gone down and the game has
     * decided this drink is a risk at all (its own sickness roll passed). The two callers differ
     * only in what they know about cleanliness: a configured drink knows its {@code purity} and
     * passes {@code 1 - purity}, while raw open water passes {@code 1.0}. The disease scales its
     * own seed chance by that number, so a pond is riskier than a half-purified canteen without
     * either disease needing to know what was drunk.
     *
     * <p>{@code contamination <= 0} is a clean drink and is skipped: a purified drink must be a
     * hard guarantee, not a roll that almost never fires.
     */
    public static void exposeContaminatedDrink(Player player, double magnitude, double contamination) {
        if (!IHConfig.ENABLE_DISEASES.get()) return;
        if (contamination <= 0.0) return;

        Ailments ailments = player.getCapability(AilmentsProvider.AILMENTS).orElse(null);
        if (ailments == null) return;
        Host host = hostOf(player);
        if (host == null) return;

        Exposure exposure = Exposure.contaminatedDrink(magnitude, contamination);
        DiseaseFramework.engine().expose(
                ailments.state(), exposure, player.getRandom()::nextDouble, host);
    }

    /**
     * The full body view a disease reads: nutrition, micronutrients and injury together.
     *
     * <p>All three are required, because {@link Host} exposes all three and a partial host would
     * quietly answer "healthy" for the capabilities that were missing — a malnourished player
     * briefly lacking the nutrition capability would incubate as though well fed. Returning null
     * and skipping the tick is the honest failure: no body, no disease.
     */
    private static Host hostOf(Player player) {
        Nutrition nutrition = player.getCapability(NutritionProvider.NUTRITION).orElse(null);
        Micronutrients micronutrients = player.getCapability(MicronutrientProvider.MICRONUTRIENTS).orElse(null);
        Injury injury = player.getCapability(InjuryProvider.INJURY).orElse(null);
        if (nutrition == null || micronutrients == null || injury == null) {
            return null;
        }
        return Host.of(nutrition, micronutrients, injury);
    }
}
