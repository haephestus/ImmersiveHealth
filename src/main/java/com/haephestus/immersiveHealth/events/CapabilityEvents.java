package com.haephestus.immersiveHealth.events;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.capabilities.BodyTemperatureProvider;
import com.haephestus.immersiveHealth.capabilities.AilmentsProvider;
import com.haephestus.immersiveHealth.capabilities.BodyCompositionProvider;
import com.haephestus.immersiveHealth.capabilities.FatigueProvider;
import com.haephestus.immersiveHealth.capabilities.InjuryProvider;
import com.haephestus.immersiveHealth.capabilities.KinesisCapabilityProvider;
import com.haephestus.immersiveHealth.capabilities.MicronutrientProvider;
import com.haephestus.immersiveHealth.capabilities.MusculatureProvider;
import com.haephestus.immersiveHealth.capabilities.NutritionProvider;
import com.haephestus.immersiveHealth.capabilities.RespirationProvider;
import com.haephestus.immersiveHealth.capabilities.ThirstProvider;
import com.haephestus.immersiveHealth.config.IHConfig;

/**
 * The single place where capabilities are attached to a player and carried across
 * death.
 *
 * This used to be duplicated across KinesisEvents, ThirstEvents and
 * TemperatureEvents — three near-identical {@code onAttachCapabilities} and
 * {@code onPlayerClone} pairs. Adding a fourth capability meant writing a fourth
 * copy, and the copies had already drifted (each only copied the single value it
 * cared about, and the clone handlers each did their own revive/invalidate dance).
 * One class, one list, one lifecycle.
 *
 * IMPORTANT: a dying player is a genuinely different {@code Player} object, so
 * anything we want to survive death has to be copied here explicitly. Anything not
 * listed below silently resets to default on respawn.
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealth.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class CapabilityEvents {

    @SubscribeEvent
    public static void onAttachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        if (!(event.getObject() instanceof Player)) return;
        event.addCapability(
                new ResourceLocation(ImmersiveHealth.MOD_ID, "kinesis"),
                new KinesisCapabilityProvider());
        event.addCapability(
                new ResourceLocation(ImmersiveHealth.MOD_ID, "thirst"),
                new ThirstProvider());
        event.addCapability(
                new ResourceLocation(ImmersiveHealth.MOD_ID, "body_temperature"),
                new BodyTemperatureProvider());
        event.addCapability(
                new ResourceLocation(ImmersiveHealth.MOD_ID, "injury"),
                new InjuryProvider());
        event.addCapability(
                new ResourceLocation(ImmersiveHealth.MOD_ID, "nutrition"),
                new NutritionProvider());
        event.addCapability(
                new ResourceLocation(ImmersiveHealth.MOD_ID, "micronutrients"),
                new MicronutrientProvider());
        event.addCapability(
                new ResourceLocation(ImmersiveHealth.MOD_ID, "ailments"),
                new AilmentsProvider());
        event.addCapability(
                new ResourceLocation(ImmersiveHealth.MOD_ID, "musculature"),
                new MusculatureProvider());
        // Fatigue is attached like the rest but deliberately has NO clone handler:
        // it is transient session state (D-049 -- standing still must not clear it; a
        // respawn is a fresh session), so death and relog both reset it by construction.
        event.addCapability(
                new ResourceLocation(ImmersiveHealth.MOD_ID, "fatigue"),
                new FatigueProvider());
        event.addCapability(
                new ResourceLocation(ImmersiveHealth.MOD_ID, "respiration"),
                new RespirationProvider());
        event.addCapability(
                new ResourceLocation(ImmersiveHealth.MOD_ID, "body_composition"),
                new BodyCompositionProvider());
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath()) return; // also fires on dimension change; only copy on death

        event.getOriginal().reviveCaps();
        // Named for what it is. This was `oldPlayer`, which is the opposite of the truth and
        // made every copy below read as though it were writing into the dead player.
        Player newPlayer = event.getEntity();

        event.getOriginal().getCapability(KinesisCapabilityProvider.STAMINA).ifPresent(oldStamina ->
                newPlayer.getCapability(KinesisCapabilityProvider.STAMINA).ifPresent(newStamina ->
                        newStamina.setStamina(oldStamina.getStamina())));

        event.getOriginal().getCapability(KinesisCapabilityProvider.ENDURANCE).ifPresent(oldEndurance ->
                newPlayer.getCapability(KinesisCapabilityProvider.ENDURANCE).ifPresent(newEndurance ->
                        newEndurance.setEndurance(oldEndurance.getEndurance())));

        // All compartments copy together via copyFrom. This line has been wrong twice: it once
        // copied only hydration, was fixed to copy both old pools, and now carries the three
        // (vascular/tissue/solute) as one unit — which is why copyFrom exists rather than a setter
        // per field. A partial copy would silently reset the rest on every respawn.
        event.getOriginal().getCapability(ThirstProvider.THIRST).ifPresent(oldThirst ->
                newPlayer.getCapability(ThirstProvider.THIRST).ifPresent(newThirst ->
                        newThirst.copyFrom(oldThirst)));

        event.getOriginal().getCapability(BodyTemperatureProvider.BODY_TEMPERATURE).ifPresent(oldTemp ->
                newPlayer.getCapability(BodyTemperatureProvider.BODY_TEMPERATURE).ifPresent(newTemp ->
                        newTemp.setTemperature(oldTemp.getTemperature())));

        // Nutrition carries across death, unlike Injury. It is a metabolic state, not a
        // wound: a body does not respawn with a full nutrient store. Letting it reset would
        // also make death a free refill of the exact resource that gates repair, so a
        // player out of protein and out of food could simply die and come back able to
        // heal — a D-008 dead end reachable by pressing the respawn button.
        //
        // The food-loss side of this is the obvious objection and it is the same shape as
        // thirst: dying drops your food, so you wake up at zero protein. Protein is
        // animals and crops, not a one-visit cache, so that is a bad twenty minutes rather
        // than a dead end. It has NOT been playtested — see decision D-024.
        event.getOriginal().getCapability(NutritionProvider.NUTRITION).ifPresent(oldNutrition ->
                newPlayer.getCapability(NutritionProvider.NUTRITION).ifPresent(newNutrition ->
                        newNutrition.copyFrom(oldNutrition)));

        // Micronutrients carry across death for the same reason (D-024): respawning full
        // would be a free refill of every deficiency, and a player can die of starvation, so
        // dying would be the cure.
        event.getOriginal().getCapability(MicronutrientProvider.MICRONUTRIENTS).ifPresent(oldMicro ->
                newPlayer.getCapability(MicronutrientProvider.MICRONUTRIENTS).ifPresent(newMicro ->
                        newMicro.copyFrom(oldMicro)));

        // Whether injuries carry across death is a config decision, not a hardcoded
        // one. Default false (D-006): a respawn heals every region, clears fractures
        // and closes wounds, so dying is a real reset. Set
        // `injuriesPersistOnDeath = true` for a permadeath-leaning mode where a
        // broken leg follows you through the respawn screen.
        if (IHConfig.INJURIES_PERSIST_ON_DEATH.get()) {
            event.getOriginal().getCapability(InjuryProvider.INJURY).ifPresent(oldInjury ->
                    newPlayer.getCapability(InjuryProvider.INJURY).ifPresent(newInjury ->
                            newInjury.copyFrom(oldInjury)));
        }

        // Disease is copied through a filter, not a config flag: each disease decides whether it
        // survives death (retainedOnDeath). Everything modelled so far says no, so a respawn is a
        // fresh body — matching the default injury behaviour — and this line copies nothing today.
        // It is here so a future chronic disease persists by flipping its own method rather than by
        // editing this handler.
        event.getOriginal().getCapability(AilmentsProvider.AILMENTS).ifPresent(oldAilments ->
                newPlayer.getCapability(AilmentsProvider.AILMENTS).ifPresent(newAilments ->
                        newAilments.copyFrom(oldAilments)));

        // Musculature is a life-story stat, not a session wound: training is earned over game-days
        // and must survive a respawn, otherwise death is a free reset of the one thing the player
        // has to invest real time in. Mirrors Nutrition/Micronutrients, not Injury.
        event.getOriginal().getCapability(MusculatureProvider.MUSCULATURE).ifPresent(oldMusculature ->
                newPlayer.getCapability(MusculatureProvider.MUSCULATURE).ifPresent(newMusculature ->
                        newMusculature.copyFrom(oldMusculature)));

        // Respiration is split, and copyFrom carries only the half death should keep. Acclimatization
        // is a life-story stat like musculature — the days an expedition spent earning it must not be
        // wiped by one bad fall, or the whole point of the climb is gone. Lung damage is a wound and
        // nitrogen is a session, so both stay behind in copyFrom's deliberately-partial body: you
        // respawn with adapted lungs but clean, un-loaded tissue and no bends.
        event.getOriginal().getCapability(RespirationProvider.RESPIRATION).ifPresent(oldRespiration ->
                newPlayer.getCapability(RespirationProvider.RESPIRATION).ifPresent(newRespiration ->
                        newRespiration.copyFrom(oldRespiration)));

        // Body composition is a life-story state like musculature: the shape a body earned over
        // game-days must not be wiped by a respawn, and dying should not be a free way to reset
        // to the well-fed baseline.
        event.getOriginal().getCapability(BodyCompositionProvider.BODY_COMPOSITION).ifPresent(oldComposition ->
                newPlayer.getCapability(BodyCompositionProvider.BODY_COMPOSITION).ifPresent(newComposition ->
                        newComposition.copyFrom(oldComposition)));

        event.getOriginal().invalidateCaps();
    }
}
