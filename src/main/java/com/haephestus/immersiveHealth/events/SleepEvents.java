package com.haephestus.immersiveHealth.events;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerWakeUpEvent;
import net.minecraftforge.event.entity.player.SleepingTimeCheckEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.capabilities.FatigueProvider;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.InjuryProvider;
import com.haephestus.immersiveHealth.capabilities.KinesisCapabilityProvider;
import com.haephestus.immersiveHealth.capabilities.Nutrition;
import com.haephestus.immersiveHealth.capabilities.NutritionProvider;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.events.BodyMirror;
import com.haephestus.immersiveHealth.sim.TissueRepair;

/**
 * SLEEP mechanics: allowing naps, and paying the recovery a REAL night is worth.
 *
 * <h2>Sleep anytime</h2>
 * Vanilla only lets a player start sleeping at night or during a thunderstorm. Forge fires
 * {@link SleepingTimeCheckEvent} at exactly that gate, with a result: {@code DEFAULT} falls
 * through to the vanilla "is it night?" check, {@code ALLOW} lets the player sleep regardless
 * of time. We allow it (config-gated by {@link IHConfig#ALLOW_DAYTIME_SLEEP}) so a player can
 * nap between expeditions.
 *
 * <h2>Threshold recovery (per the Physiology Plan: "accrue across the whole night, grant a
 * wake bonus")</h2>
 * The per-tick sleep recovery in {@code KinesisEvents} (fatigue bleed-off, endurance regen)
 * is the accrual. This class counts the ACTUAL ticks a player spends asleep and, on waking,
 * pays the completion bonus — a full night resets fatigue and tops up endurance. The catch is
 * that vanilla's instant night-skip leaves a player "asleep" for a handful of ticks, so actual
 * ticks alone would make a vanilla night worthless. The discriminator Forge gives us for free:
 * {@code PlayerWakeUpEvent.wakeImmediately()} is {@code false} when the night completed (the
 * bed held you) and {@code true} when you hopped out. So:
 * <ul>
 *   <li>Night completed → full night, whatever the tick count. (Vanilla path.)</li>
 *   <li>Hopped out with actual slept ticks ≥ {@code sleepThresholdTicks} → full night.
 *       (Better Days path: long real-time nights accrue.)</li>
 *   <li>Hopped out below the threshold → a nap. Only the per-tick accrual applies; no reset,
 *       no bonus.</li>
 * </ul>
 * This needs no Better Days API: the cases are distinguished by the vanilla wake flag and the
 * duration actually spent in bed.
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealth.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class SleepEvents {

    /** Actual ticks asleep since the last wake, per player. Session state; cleared on logout. */
    private static final Map<UUID, Integer> SLEEP_TICKS = new ConcurrentHashMap<>();

    private SleepEvents() {}

    @SubscribeEvent
    public static void onSleepingTimeCheck(SleepingTimeCheckEvent event) {
        if (IHConfig.ALLOW_DAYTIME_SLEEP.get()) {
            event.setResult(Event.Result.ALLOW);
        }
    }

    /** Count actual asleep ticks on the server; waking evaluates them (see {@link #onWake}). */
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Player player = event.player;
        if (player.level().isClientSide) return;
        if (player.isSleeping()) {
            SLEEP_TICKS.merge(player.getUUID(), 1, Integer::sum);
        }
    }

    /**
     * Pays the wake bonus when the sleep was a real night, per the discriminator in the class
     * doc. A nap gets nothing here — the accrual already happened tick-by-tick in
     * {@code KinesisEvents}; this is the completion payment only.
     */
    @SubscribeEvent
    public static void onWake(PlayerWakeUpEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) return;

        Integer sleptRaw = SLEEP_TICKS.remove(player.getUUID());
        int slept = sleptRaw == null ? 0 : sleptRaw;
        boolean nightCompleted = !event.wakeImmediately();
        boolean fullNight = nightCompleted || slept >= IHConfig.SLEEP_THRESHOLD_TICKS.get();
        if (!fullNight) return;

        // D-049: sleep is the real fatigue reset, and a full night of endurance recovery is
        // worth a lump on top of the per-tick accrual. Both are config-gated like the per-tick
        // paths so a server that disabled a system cannot be surprised by this handler.
        if (IHConfig.ENABLE_FATIGUE.get()) {
            player.getCapability(FatigueProvider.FATIGUE)
                    .resolve()
                    .ifPresent(f -> f.setFatigue(0.0));
        }
        if (IHConfig.ENABLE_ENDURANCE.get()) {
            player.getCapability(KinesisCapabilityProvider.ENDURANCE).resolve()
                    .ifPresent(e -> e.setEndurance(
                            e.getEndurance() + IHConfig.SLEEP_WAKE_ENDURANCE_BONUS.get()));
        }

        // Overnight wound compression. Vanilla's night-skip runs no player ticks while it
        // jumps the clock, so the flesh pools would otherwise stay frozen across the very
        // hours that make "take days to heal" survivable. This pays one repair pass worth
        // a night's passive rate (see sleepHealHpPerRegion) — through the same TissueRepair
        // pass the awake path uses, so the protein bill, the recoverable-deficit bound and
        // the wounds-clear-on-fill rule are all the real ones. Bone is deliberately not
        // advanced here: its union is already a multi-day clock and one night should not
        // cover a fracture, which is the whole reason splints and the consolidation
        // slowdown exist.
        if (IHConfig.ENABLE_INJURIES.get() && IHConfig.SLEEP_HEAL_HP_PER_REGION.get() > 0.0) {
            Injury injury = player.getCapability(InjuryProvider.INJURY).orElse(null);
            Nutrition nutrition = player.getCapability(NutritionProvider.NUTRITION).orElse(null);
            if (injury != null && nutrition != null && !injury.isDead()) {
                float healed = TissueRepair.healPass(injury, nutrition,
                        IHConfig.SLEEP_HEAL_HP_PER_REGION.get().floatValue(),
                        IHConfig.PROTEIN_PER_HP.get());
                if (healed > 0f) {
                    BodyMirror.syncAggregate(player, injury);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SLEEP_TICKS.remove(event.getEntity().getUUID());
    }
}