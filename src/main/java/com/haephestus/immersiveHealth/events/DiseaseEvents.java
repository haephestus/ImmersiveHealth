package com.haephestus.immersiveHealth.events;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.capabilities.Ailments;
import com.haephestus.immersiveHealth.capabilities.AilmentsProvider;
import com.haephestus.immersiveHealth.capabilities.BodyComposition;
import com.haephestus.immersiveHealth.capabilities.BodyCompositionProvider;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.InjuryProvider;
import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.MicronutrientProvider;
import com.haephestus.immersiveHealth.capabilities.Nutrition;
import com.haephestus.immersiveHealth.capabilities.NutritionProvider;
import com.haephestus.immersiveHealth.capabilities.Respiration;
import com.haephestus.immersiveHealth.capabilities.RespirationProvider;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.content.DiseaseFramework;
import com.haephestus.immersiveHealth.network.IHNetwork;
import com.haephestus.immersiveHealth.sim.Bleeding;
import com.haephestus.immersiveHealth.sim.BodyDamage;
import com.haephestus.immersiveHealth.sim.DamageProfile;
import com.haephestus.immersiveHealth.sim.SymptomScaling;
import com.haephestus.immersiveHealth.sim.disease.Debuff;
import com.haephestus.immersiveHealth.sim.disease.DebuffDef;
import com.haephestus.immersiveHealth.sim.disease.DebuffLedger;
import com.haephestus.immersiveHealth.sim.disease.DebuffTier;
import com.haephestus.immersiveHealth.sim.disease.Debuffs;
import com.haephestus.immersiveHealth.sim.disease.Exposure;
import com.haephestus.immersiveHealth.sim.disease.FeltSymptoms;
import com.haephestus.immersiveHealth.sim.disease.Host;
import com.haephestus.immersiveHealth.sim.disease.Syndrome;
import com.haephestus.immersiveHealth.sim.disease.Syndromes;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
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
 * <p><b>One applier, three gates.</b> Deficiency syndromes, seeded-disease syndromes and the
 * atmosphere's lung-damage presentation all come out of the same syndrome machinery, so they are
 * applied by the same code path here rather than each system owning its own copy — which is what
 * used to make a deficiency apply twice the moment seeded symptoms were wired. The three sources
 * keep separate switches, though: deficiency symptoms answer to {@code enableNutrition} (they
 * <em>are</em> the nutrition system's readout), seeded symptoms answer to {@code enableDiseases},
 * and the atmosphere's lung damage answers to {@code enableAtmosphere} and its own
 * {@code atmosphereSymptomStrength}. Turning nutrition off must not silence a bacterial
 * infection, and turning disease off must not silence a mine's toxic air.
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
        applyAtmosphereSymptoms(player);
        applyInjurySymptoms(player);
        syncSymptomsToClient(player);
    }

    /**
     * The nutritional-deficiency half: reads the macro and micronutrient capabilities, which is
     * all a deficiency disease needs to grade itself — micronutrient stores for anaemia and the
     * mineral syndromes, the protein and glycogen pools for macro malnutrition (D-062) — and
     * applies its syndromes.
     */
    private static void applyDeficiencySymptoms(Player player) {
        if (!IHConfig.ENABLE_NUTRITION.get()) return;
        double strength = IHConfig.MICRONUTRIENT_SYMPTOM_STRENGTH.get();
        if (strength <= 0.0) return;

        Host host = deficiencyHost(player);
        if (host == null) return;

        applySymptoms(player, DiseaseFramework.engine().deficiencySyndromes(host), strength);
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
     * The atmosphere's half: the lung damage {@code AtmosphereEvents} accrues from toxic air is
     * presented as the existing {@link Syndromes#RESPIRATORY} syndrome, scaled straight off the
     * stored damage. There is no separate lung injury model — a body's lungs are damaged to a
     * degree, and that degree is the syndrome's severity, which is why the same
     * {@code mining_fatigue} the framework already uses for respiratory illness is all this needs.
     *
     * <p>Gated on {@code enableAtmosphere} and {@code atmosphereSymptomStrength}, independently of
     * {@code enableDiseases}: turning infections off must not make a gas cloud harmless, and the
     * slider is the same promise it makes everywhere — 0 leaves the model running and the body
     * unfeeling.
     */
    private static void applyAtmosphereSymptoms(Player player) {
        if (!IHConfig.ENABLE_ATMOSPHERE.get()) return;
        double strength = IHConfig.ATMOSPHERE_SYMPTOM_STRENGTH.get();
        if (strength <= 0.0) return;

        Respiration respiration = player.getCapability(RespirationProvider.RESPIRATION).orElse(null);
        if (respiration == null || respiration.lungDamage() <= 0.0) return;

        applySymptoms(player, Map.of(Syndromes.RESPIRATORY, respiration.lungDamage()), strength);
    }

    /**
     * The injury's half: an occult internal bleed presents as the existing
     * {@link Syndromes#HAEMORRHAGIC} syndrome, scaled straight off the injury capability's
     * inward bleeding. There is no visible wound to read — that is the point of the internal
     * bleed — so the symptom is the only thing that tells the player it is there, and its
     * escalation is the discovery mechanic.
     *
     * <p>External bleeding does not come through here. A cut bleeds <em>out</em> of a wound
     * the player can see and treat; its consequence is the volume loss itself
     * ({@code BleedingEvents}, driving the thirst ladder), not a syndrome. Only the inward
     * part — {@link Bleeding#occultSeverity} — has no other way to announce itself.
     *
     * <p>Gated on {@code enableInjuries}, {@code enableInternalBleeding} and {@code injurySymptomStrength}, independently of
     * {@code enableDiseases} and {@code enableAtmosphere}: a wound must still present when the
     * infection model is off, the switch kills the occult half outright when internal bleeding is
     * deactivated, and the slider is the same promise it makes everywhere — 0 leaves the
     * drain running and the body unfeeling.
     */
    private static void applyInjurySymptoms(Player player) {
        if (!IHConfig.ENABLE_INJURIES.get()) return;
        boolean internalBleeding = IHConfig.ENABLE_INTERNAL_BLEEDING.get();
        if (!internalBleeding) return;
        double strength = IHConfig.INJURY_SYMPTOM_STRENGTH.get();
        if (strength <= 0.0) return;

        Injury injury = player.getCapability(InjuryProvider.INJURY).orElse(null);
        if (injury == null) return;

        double severity = Bleeding.occultSeverity(injury, internalBleeding);
        if (severity <= 0.0) return;

        applySymptoms(player, Map.of(Syndromes.HAEMORRHAGIC, severity), strength);
    }

    /**
     * Pushes this player's felt-symptom snapshot to the client.
     *
     * <p>Computes the same folded sources the appliers use — seeded syndromes scaled by
     * {@code diseaseSymptomStrength}, deficiency syndromes scaled by
     * {@code micronutrientSymptomStrength}, the atmosphere's respiratory damage scaled by
     * {@code atmosphereSymptomStrength}, and an internal bleed's haemorrhagic presentation
     * scaled by {@code injurySymptomStrength} (fed only while {@code enableInternalBleeding}
     * holds) — and merges them strongest-wins per syndrome,
     * then reads the three felt buckets ({@link FeltSymptoms}). A source with strength 0 is not felt
     * at all and contributes nothing, so the HUD shows exactly what the body applies: if the
     * body would not get the effect (strength 0), the icon stays dark.
     *
     * <p>Sent on a fixed cadence rather than on change, like the thirst snapshot: the severities
     * move every tick and a delta check can miss a slow crossing. One hertz is plenty — syndromes
     * change over seconds, not ticks, and the icons only need to not lie.
     */
    private static void syncSymptomsToClient(Player player) {
        if (!IHConfig.SHOW_SYMPTOM_HUD_SURVIVAL.get() && !IHConfig.SHOW_SYMPTOM_HUD_CREATIVE.get()) {
            return;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) return;

        int since = TICKS_SINCE_SYNC.merge(player.getUUID(), 1, Integer::sum);
        if (since < SYNC_INTERVAL_TICKS) return;
        TICKS_SINCE_SYNC.put(player.getUUID(), 0);

        double diseaseStrength = IHConfig.ENABLE_DISEASES.get()
                ? IHConfig.DISEASE_SYMPTOM_STRENGTH.get() : 0.0;
        double microStrength = IHConfig.ENABLE_NUTRITION.get()
                ? IHConfig.MICRONUTRIENT_SYMPTOM_STRENGTH.get() : 0.0;
        double atmosphereStrength = IHConfig.ENABLE_ATMOSPHERE.get()
                ? IHConfig.ATMOSPHERE_SYMPTOM_STRENGTH.get() : 0.0;
        double injuryStrength = IHConfig.ENABLE_INJURIES.get() && IHConfig.ENABLE_INTERNAL_BLEEDING.get()
                ? IHConfig.INJURY_SYMPTOM_STRENGTH.get() : 0.0;

        Map<Syndrome, Double> felt = new HashMap<>();

        if (diseaseStrength > 0.0) {
            Ailments ailments = player.getCapability(AilmentsProvider.AILMENTS).orElse(null);
            Host host = hostOf(player);
            if (ailments != null && host != null && !ailments.state().isEmpty()) {
                fold(felt, DiseaseFramework.engine().seededSyndromes(ailments.state(), host),
                        diseaseStrength);
            }
        }
        if (microStrength > 0.0) {
            Host host = deficiencyHost(player);
            if (host != null) {
                fold(felt, DiseaseFramework.engine().deficiencySyndromes(host), microStrength);
            }
        }
        if (atmosphereStrength > 0.0) {
            Respiration respiration = player.getCapability(RespirationProvider.RESPIRATION).orElse(null);
            if (respiration != null && respiration.lungDamage() > 0.0) {
                fold(felt, Map.of(Syndromes.RESPIRATORY, respiration.lungDamage()), atmosphereStrength);
            }
        }
        if (injuryStrength > 0.0) {
            Injury injury = player.getCapability(InjuryProvider.INJURY).orElse(null);
            if (injury != null) {
                double severity = Bleeding.occultSeverity(injury, true);
                if (severity > 0.0) {
                    fold(felt, Map.of(Syndromes.HAEMORRHAGIC, severity), injuryStrength);
                }
            }
        }

        FeltSymptoms symptoms = FeltSymptoms.of(felt);
        IHNetwork.sendSymptoms(serverPlayer, symptoms.fever(), symptoms.pain(), symptoms.fatigue());
    }

    /** Folds one source into the felt map, strongest-wins per syndrome, scaled by its strength. */
    private static void fold(Map<Syndrome, Double> felt, Map<Syndrome, Double> source, double strength) {
        for (Map.Entry<Syndrome, Double> entry : source.entrySet()) {
            felt.merge(entry.getKey(), entry.getValue() * strength, Math::max);
        }
    }

    /**
     * Ticks since the last push, per player rather than global — the per-UUID cadence rationale
     * {@code ThirstEvents} documents for its own sync map.
     */
    private static final Map<UUID, Integer> TICKS_SINCE_SYNC = new ConcurrentHashMap<>();

    private static final int SYNC_INTERVAL_TICKS = 20; // 1 Hz

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        TICKS_SINCE_SYNC.remove(event.getEntity().getUUID());
    }

    /**
     * Turns the body's active syndromes into effect instances.
     *
     * <p><b>Through the ledger, not per syndrome.</b> The syndromes are first folded into their
     * composed debuffs, summed and clamped at 1 ({@link DebuffLedger}, D-060), and only then is each
     * debuff applied once — so five causes of {@code weakness} put one weakness on the body, not
     * five. The debuff owns its ladder; the applier only asks which rungs a summed magnitude reaches.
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
        Map<Debuff, Double> debuffs =
                DebuffLedger.sum(syndromes, DiseaseFramework.engine().syndromeRegistry());
        for (Map.Entry<Debuff, Double> entry : debuffs.entrySet()) {
            DebuffDef definition = Debuffs.find(entry.getKey()).orElse(null);
            if (definition == null) {
                continue;
            }
            MobEffect effect = effectById(definition.effectId());
            if (effect == null) {
                continue;
            }
            for (DebuffTier tier : definition.activeTiers(entry.getValue())) {
                if (!SymptomScaling.applies(strength, tier.amplifier())) {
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
     * The macro-and-micro body view a deficiency disease grades itself from: nutrition and
     * micronutrients, injury neutral.
     *
     * <p>Distinct from {@link #hostOf}: the deficiency pass never reads injury, so requiring it
     * would couple a macro-malnutrition symptom to an injury capability it has no use for. Both
     * required stores must be present, though — a missing nutrition capability would otherwise
     * answer "well fed" and silence a real deficiency, so returning null and skipping is the
     * honest failure.
     */
    private static Host deficiencyHost(Player player) {
        Nutrition nutrition = player.getCapability(NutritionProvider.NUTRITION).orElse(null);
        Micronutrients micronutrients = player.getCapability(MicronutrientProvider.MICRONUTRIENTS).orElse(null);
        BodyComposition composition = player.getCapability(BodyCompositionProvider.BODY_COMPOSITION).orElse(null);
        if (nutrition == null || micronutrients == null || composition == null) {
            return null;
        }
        return Host.of(nutrition, micronutrients, composition);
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
