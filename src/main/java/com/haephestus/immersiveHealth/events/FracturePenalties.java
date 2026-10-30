package com.haephestus.immersiveHealth.events;

import java.util.UUID;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.InjuryProvider;
import com.haephestus.immersiveHealth.config.IHConfig;

import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Broken legs stop being legs that push.
 *
 * <p>A fractured limb already costs the body aggregate (it contributes 0 HP, see
 * {@code BodyMirror}) and needs a splint before it will heal (see {@code BoneHealing}) — but none
 * of that was something you could *feel* mid-walk: a shattered leg ran at full speed. This class
 * is the missing cost, applied where walking actually happens: a {@code MOVEMENT_SPEED}
 * attribute modifier on the Forge bus's PlayerTick.
 *
 * <p><b>Legs only, deliberately.</b> {@code LEFT_LEG}/{@code RIGHT_LEG} read the config penalties
 * (splinted pays a fraction of unsplinted — holding the bone in line is the splint's whole point).
 * Since D-081 a leg can also be <b>maimed</b> — flesh gone, bone intact — and dead flesh cannot
 * push either, so a maimed leg pays the full unsplinted penalty (there is no splint for flesh).
 * An arm fracture or maim should cost attack and mining function instead, which is a different
 * attribute pair and needs its own pass; it is deferred rather than half-built here, so broken
 * arms currently cost healing time only. The details pane still names every fracture.
 * Phase 3 of D-081 adds the held-item consequences for arms.
 *
 * <p><b>Why a second modifier with its own UUID.</b> {@code KinesisEvents} already runs a
 * {@code MOVEMENT_SPEED} modifier for the fuel tier. Taking that slot would couple the two
 * systems; instead this constant composes with it — both are {@code MULTIPLY_BASE}, so the
 * product is exact and order-independent. Transient modifier (not saved to NBT), re-applied only
 * when the value changes, so it does not dirty the attribute every tick — the same discipline as
 * the fuel tier. Config dials at 0.0 leave no modifier at all.
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealth.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class FracturePenalties {

    private static final UUID MODIFIER_UUID =
            UUID.fromString("2a7f1b44-8ce3-4d29-9a5f-6b39e0c4d7f1");

    /** The only regions that apply a walking penalty; arms are a later, different pass. */
    private static final BodyRegion[] LEGS = { BodyRegion.LEFT_LEG, BodyRegion.RIGHT_LEG };

    private FracturePenalties() {}

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Player player = event.player;
        if (player.level().isClientSide) return; // server owns the truth

        Injury injury = player.getCapability(InjuryProvider.INJURY).orElse(null);
        double penalty = 0.0;
        if (injury != null) {
            for (BodyRegion region : LEGS) {
                Injury.RegionState state = injury.get(region);
                if (state.isFractured()) {
                    penalty += state.isSplinted()
                            ? IHConfig.FRACTURE_SPEED_PENALTY_SPLINTED.get()
                            : IHConfig.FRACTURE_SPEED_PENALTY.get();
                } else if (state.isMaimed(region)) {
                    // Flesh gone, bone whole: the leg cannot push, splint or not.
                    penalty += IHConfig.FRACTURE_SPEED_PENALTY.get();
                }
            }
        }
        updateSpeedModifier(player, penalty);
    }

    /**
     * Express the fracture penalty as a {@code MOVEMENT_SPEED} modifier, removing it when it
     * would be a no-op (no fracture, or the dials at zero). Composes multiplicatively with
     * {@code KinesisEvents}' fuel modifier, which uses its own UUID.
     */
    private static void updateSpeedModifier(Player player, double penalty) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;

        double amount = -Math.min(penalty, 0.9);
        AttributeModifier existing = speed.getModifier(MODIFIER_UUID);
        if (existing != null && Math.abs(existing.getAmount() - amount) < 1.0E-6) return;
        if (existing != null) speed.removeModifier(existing);
        if (Math.abs(amount) > 1.0E-6) {
            speed.addTransientModifier(new AttributeModifier(
                    MODIFIER_UUID, "immersivehealth:fracture_speed",
                    amount, AttributeModifier.Operation.MULTIPLY_BASE));
        }
    }
}
