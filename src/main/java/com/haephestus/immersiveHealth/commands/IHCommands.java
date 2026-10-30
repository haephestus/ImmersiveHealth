package com.haephestus.immersiveHealth.commands;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.capabilities.Ailments;
import com.haephestus.immersiveHealth.capabilities.AilmentsProvider;
import com.haephestus.immersiveHealth.capabilities.BodyTemperatureProvider;
import com.haephestus.immersiveHealth.capabilities.FatigueProvider;
import com.haephestus.immersiveHealth.capabilities.InjuryProvider;
import com.haephestus.immersiveHealth.capabilities.KinesisCapabilityProvider;
import com.haephestus.immersiveHealth.capabilities.MicronutrientProvider;
import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.Musculature;
import com.haephestus.immersiveHealth.capabilities.MusculatureProvider;
import com.haephestus.immersiveHealth.capabilities.NutritionProvider;
import com.haephestus.immersiveHealth.capabilities.ThirstProvider;
import com.haephestus.immersiveHealth.events.BodyMirror;
import com.haephestus.immersiveHealth.sim.BodyVolumes;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.LiteralCommandNode;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Operator commands. Currently one: putting a body back to a healthy baseline without
 * reseeding the world.
 *
 * <p><b>Testing affordance, not gameplay.</b> Every value this command touches is normally
 * reached by eating, drinking, healing or waiting; the simulation has no "reset" verb of its
 * own. That is deliberate — a player-facing reset would be a way to erase a deficiency, a
 * bleed or a dose at will, which is exactly the state the sim exists to make consequential.
 * So the whole tree is gated at permission level 2 and is not surfaced to ordinary players.
 *
 * <p><b>Why it resets rather than setting fields to zero.</b> "Healthy" is not zero for most
 * of these capabilities: a rested body is at <em>full</em> stamina, a fed one at full
 * macros, and thirst is a nominal volume, not an empty one. The command therefore asks each
 * capability for its own healthy baseline — {@link BodyVolumes} for hydration,
 * {@code getMax*} for the stores — rather than inventing numbers here. The one thing it must
 * get right on its own is order: {@link BodyMirror} is re-synced immediately after the
 * injury reset so vanilla health reflects the healed body in the same tick.
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealth.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class IHCommands {

    private IHCommands() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();

        LiteralCommandNode<CommandSourceStack> root = dispatcher.register(
                Commands.literal("immersivehealth")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("reset")
                                .executes(context -> reset(context.getSource(),
                                        context.getSource().getPlayerOrException()))
                                .then(Commands.argument("target", EntityArgument.player())
                                        .executes(context -> reset(context.getSource(),
                                                EntityArgument.getPlayer(context, "target"))))));

        // Short alias, so the common case is `/ih reset [target]`.
        dispatcher.register(Commands.literal("ih").redirect(root));
    }

    /**
     * Returns the given player's body to a healthy baseline.
     *
     * @return 1 on success, so the command counts as having changed state
     */
    private static int reset(CommandSourceStack source, ServerPlayer target) {
        // Hydration: a nominal body, not an empty one.
        target.getCapability(ThirstProvider.THIRST).ifPresent(thirst -> thirst.setState(new BodyVolumes.State(
                BodyVolumes.VASCULAR_SETPOINT, BodyVolumes.TISSUE_SETPOINT, BodyVolumes.NOMINAL_SOLUTE)));

        // Nutrition: every store full, no atrophy, and no fibre history — which also clears a
        // fibre average that a NaN-bearing food entry may have poisoned.
        target.getCapability(NutritionProvider.NUTRITION).ifPresent(nutrition -> {
            nutrition.setProtein(nutrition.getMaxProtein());
            nutrition.setCarbohydrate(nutrition.getMaxCarbohydrate());
            nutrition.setFat(nutrition.getMaxFat());
            nutrition.setAtrophy(0.0);
            nutrition.setFibreGramsPerDay(0.0);
        });

        // Micronutrients: every pool at its ceiling, so the body is neither deficient nor toxic.
        target.getCapability(MicronutrientProvider.MICRONUTRIENTS).ifPresent(micro -> {
            for (Micronutrients.Micronutrient nutrient : Micronutrients.Micronutrient.values()) {
                micro.set(nutrient, micro.getMax(nutrient));
            }
        });

        // Injury: all regions full and clean, and no un-metabolised absorbed dose.
        target.getCapability(InjuryProvider.INJURY).ifPresent(injury -> {
            injury.healAll();
            injury.setAbsorbedDose(0.0);
            BodyMirror.syncAggregate(target, injury);
        });

        target.getCapability(AilmentsProvider.AILMENTS).ifPresent(Ailments::clear);
        target.getCapability(FatigueProvider.FATIGUE).ifPresent(fatigue -> fatigue.setFatigue(0.0));
        target.getCapability(MusculatureProvider.MUSCULATURE).ifPresent(musculature -> {
            for (Musculature.Group group : Musculature.Group.values()) {
                musculature.set(group, Musculature.Development.NONE);
            }
        });
        target.getCapability(BodyTemperatureProvider.BODY_TEMPERATURE)
                .ifPresent(temperature -> temperature.setTemperature(0.0));
        target.getCapability(KinesisCapabilityProvider.STAMINA)
                .ifPresent(stamina -> stamina.setStamina(stamina.getMaxStamina()));
        target.getCapability(KinesisCapabilityProvider.ENDURANCE)
                .ifPresent(endurance -> endurance.setEndurance(endurance.getMaxEndurance()));

        source.sendSuccess(() -> Component.translatable(
                "commands.immersivehealth.reset.success", target.getDisplayName()), true);
        return 1;
    }
}
