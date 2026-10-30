package com.haephestus.immersiveHealth.events;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.InjuryProvider;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.sim.WoundCare;

import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The two ongoing costs of the medical items, ticked each player tick: a tourniquet kills the
 * limb it holds, and exertion knocks bandages off.
 *
 * <p>This is the integration half of {@link WoundCare} — it reads the capability and the two
 * config rates and hands the pure model what it needs, nothing more. Both effects are costs
 * <em>of state that already exists</em>, so there is no item here, only the passage of time
 * and the player's own movement.
 *
 * <p><b>Why exertion and not a damage event.</b> The spec's line is "the wound re-bleeds if
 * you resume activity" — the trigger is the player choosing to run or swim, not taking a hit.
 * Reading {@code isSprinting}/{@code isSwimming} on the tick is the honest way to see that;
 * an event would only fire on the <em>transition</em> into exertion, which is not the same
 * thing as exertion persisting.
 *
 * <p>Gated on {@code enableInjuries}: with the regional pipeline off no wound can exist to
 * bandage, so there is nothing to disrupt or keep a tourniquet on.
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealth.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class WoundCareEvents {

    private static final int TICKS_PER_SECOND = 20;

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Player player = event.player;
        if (player.level().isClientSide) return; // server owns the truth
        if (!IHConfig.ENABLE_INJURIES.get()) return;

        // Never touch a corpse. The tourniquet pass re-syncs the vanilla mirror, which would
        // drive a just-killed player's health back above zero and undo the death — the same
        // resurrection failure as the nutrition healing pass.
        if (player.isDeadOrDying()) return;

        Injury injury = player.getCapability(InjuryProvider.INJURY).orElse(null);
        if (injury == null) return;

        // Exertion knocks bandages off before the ischemia pass, so a player who both runs and
        // wears a tourniquet still pays the tourniquet's price this tick. Side effect only —
        // a dressing is not part of the vanilla health mirror, so there is nothing to sync; the
        // effect the player feels is the bleed resuming, which BleedingEvents picks up next tick.
        if (player.isSprinting() || player.isSwimming()) {
            WoundCare.disruptBandages(injury);
        }

        if (player.tickCount % TICKS_PER_SECOND == 0) {
            double damage = IHConfig.TOURNIQUET_DAMAGE_PER_SECOND.get();
            float lost = WoundCare.tickTourniquets(injury, (float) damage);
            if (lost > 0f) {
                // Only when the limb actually lost HP: a tourniquet on an emptied limb, or with
                // the rate dialled to zero, must not churn a mirror packet every second.
                BodyMirror.syncAggregate(player, injury);
            }
        }
    }
}
