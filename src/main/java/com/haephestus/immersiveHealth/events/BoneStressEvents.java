package com.haephestus.immersiveHealth.events;

import java.util.Random;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.InjuryProvider;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.sim.BoneStress;

import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Using a damaged bone is a gamble, and this class is the house.
 *
 * <p>The sim ({@code sim.BoneStress}) owns the decision and the effect; this class owns
 * the two questions the sim cannot answer: <b>what counts as a use</b>, and <b>which
 * region did the using</b>.
 *
 * <ul>
 *   <li><b>A landed swing uses the arm that swung.</b> Every melee hit the player lands
 *       rolls against the main-hand arm's bone. A cracked or broken arm that keeps
 *       fighting gets worse — a bad roll tears loose the callus, and every use, roll or no
 *       roll, leaks a little inward bleed ({@code accrueStressBleed}).</li>
 *   <li><b>Sprinting uses the legs.</b> One roll per damaged leg per second of sprinting
 *       (every 20 ticks), not per tick — a per-tick roll at these chances would fracture
 *       a cracked leg mid-sprint every few seconds, which is a countdown, not a gamble.
 *       The per-use bleed accrual rides the same cadence.</li>
 * </ul>
 *
 * <p>Both paths are gated on {@code enableInjuries}: no injury pipeline, no bones to
 * worsen. The roll only fires when the bone is already damaged — an intact bone takes
 * the load without ceremony, and the overwhelming majority of use events cost one
 * capability lookup and two comparisons.
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealth.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class BoneStressEvents {

    /** How often sprinting counts as a use event, in ticks. */
    private static final int SPRINT_USE_INTERVAL = 20;

    private static final Random RANDOM = new Random();

    private BoneStressEvents() {}

    /** A landed swing loads the arm that swung it. */
    @SubscribeEvent
    public static void onPlayerLandsHit(LivingHurtEvent event) {
        if (!IHConfig.ENABLE_INJURIES.get()) return;
        if (!(event.getSource().getEntity() instanceof Player player)) return;
        if (player.level().isClientSide) return;

        Injury injury = player.getCapability(InjuryProvider.INJURY).orElse(null);
        if (injury == null) return;

        BodyRegion arm = player.getMainArm() == HumanoidArm.LEFT
                ? BodyRegion.LEFT_ARM : BodyRegion.RIGHT_ARM;
        rollUse(injury, arm);
    }

    /** Sustained sprinting loads the legs. */
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        if (!IHConfig.ENABLE_INJURIES.get()) return;

        Player player = event.player;
        if (player.level().isClientSide) return;
        if (!player.isSprinting()) return;
        // One use event per second of sprinting, not one per tick.
        if (player.tickCount % SPRINT_USE_INTERVAL != 0) return;

        Injury injury = player.getCapability(InjuryProvider.INJURY).orElse(null);
        if (injury == null) return;

        rollUse(injury, BodyRegion.LEFT_LEG);
        rollUse(injury, BodyRegion.RIGHT_LEG);
    }

    /** One use event on one region: roll, and apply whatever the roll says. */
    private static void rollUse(Injury injury, BodyRegion region) {
        Injury.RegionState state = injury.get(region);
        if (state.isBoneIntact()) return; // the overwhelming case: nothing to worsen

        // The bleed is not part of the gamble. Every use of a fractured bone leaks it.
        BoneStress.accrueStressBleed(state);

        BoneStress.Outcome outcome = BoneStress.roll(state,
                IHConfig.BONE_STRESS_CRACK_CHANCE.get(),
                IHConfig.BONE_STRESS_COMPOUND_CHANCE.get(),
                RANDOM.nextDouble());
        if (outcome == BoneStress.Outcome.NONE) return;

        BoneStress.worsen(state, outcome);
    }
}
