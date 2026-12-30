package com.haephestus.immersiveHealth.events;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.InjuryProvider;
import com.haephestus.immersiveHealth.capabilities.Thirst;
import com.haephestus.immersiveHealth.capabilities.ThirstProvider;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.sim.Bleeding;
import com.haephestus.immersiveHealth.sim.Hemorrhage;
import com.haephestus.immersiveHealth.sim.ShockSpend;
import com.haephestus.immersiveHealth.sim.WoundCare;

import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Per-tick blood/fluid loss drain plus the hypovolemic-shock ladder.
 *
 * <p>Open wounds remove circulating volume from the body ({@link Bleeding}). Severe
 * dehydration can also collapse circulating volume because water loss and poor refill leave
 * the vascular compartment under-filled. Either way, once enough vascular volume is gone the
 * body enters hypovolemic shock and begins to fail.
 *
 * <p><b>Why this lives here rather than in {@code sim.Bleeding}.</b> Bleeding is a property
 * of the injury (pure); deciding that a volume deficit kills the player is an integration
 * rule that reads capabilities and writes them back, which is what an event class is for.
 *
 * <p><b>The two halves.</b> {@code Bleeding.tick} moves volume from the compartments at
 * Phase.START, before ThirstEvents compensates from the tissue reservoir; this class then
 * reads the resulting vascular deficit and routes the shock class's rate to the regions doing
 * the bleeding, proportionally to their effective bleed, spilling to the chest and head only
 * for what they cannot take ({@code sim.ShockSpend}, rates from {@code sim.Hemorrhage}).
 * When there is no active bleed but the vascular space is still critically under-filled
 * (e.g. severe dehydration), the vital organs pay instead. The spend goes through
 * {@code BodyDamage} so the regional pools stay the single source of truth that
 * {@code BodyMirror} writes back to vanilla health, and {@code Injury#isDead} stays the
 * authority on whether the heart has stopped — exactly the starvation idiom in
 * {@code NutritionEvents}.
 *
 * <p><b>Why it can kill at all now.</b> Before this the model drained blood forever but
 * nothing spent health on the way down: a body could be empty and still walking. The ladder
 * fixes that. Class I (to 15% lost) is free by design — the body compensates — and every
 * class above it spends health proportional to how deep into shock the body is. A graze or
 * mild dehydration is an annoyance; untreated blood loss or severe dehydration is a countdown
 * the player can race against with treatment, fluids, and time to absorb them.
 *
 * <p>Gated on {@code enableInjuries}: the regional damage pools are the authority used to
 * apply shock damage.
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealth.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class BleedingEvents {

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;

        Player player = event.player;
        if (player.level().isClientSide) return; // server owns the truth
        // The ladder never spends on a corpse. Before this gate the shock spend kept draining
        // the dying player every tick while the respawn screen was up — and because the
        // vanilla kill short-circuits on a body at zero, all it did was keep the mirrored
        // health pinned and the death screen running without ever completing the death.
        if (player.isDeadOrDying()) return;
        if (!IHConfig.ENABLE_INJURIES.get()) return;

        double rate = IHConfig.BLEED_RATE_LITRES_PER_TICK.get();
        double naturalClotPerTick = IHConfig.NATURAL_CLOT_PER_TICK.get();
        boolean internalBleeding = IHConfig.ENABLE_INTERNAL_BLEEDING.get();

        // Cheap early-out: read the injury first, and only reach for the thirst capability
        // when there is actually blood to lose. The overwhelming majority of ticks have no
        // bleeding region, and this keeps them to a single capability lookup.
        Injury injury = player.getCapability(InjuryProvider.INJURY).orElse(null);
        if (injury == null) return;
        // The drug window counts down even while nothing bleeds — and even when the drain
        // itself is configured off — so the early-out must not sit in front of the decrement.
        WoundCare.tickAnticoagulation(injury);
        if (rate <= 0.0) {
            Bleeding.naturalClot(injury, internalBleeding, naturalClotPerTick);
            return;
        }
        if (Bleeding.lossPerTick(injury, rate, internalBleeding) <= 0.0) {
            // Nothing is draining this tick, but occult bleeding may still clot naturally.
            Bleeding.naturalClot(injury, internalBleeding, naturalClotPerTick);
            shockSpend(player, injury, internalBleeding);
            return;
        }
        player.getCapability(ThirstProvider.THIRST).ifPresent(thirst ->
                Bleeding.tick(injury, thirst, rate, internalBleeding, naturalClotPerTick));
        shockSpend(player, injury, internalBleeding);
    }

    /**
     * Spends the hypovolemic-shock class's rate on the body for this tick.
     *
     * <p>The ladder reads the vascular compartment against its 5 L setpoint. That is the
     * clinically relevant "circulating volume" signal for hypovolemic shock: blood loss causes
     * it directly, and severe dehydration can also cause it when the body cannot keep the
     * vascular compartment filled.
     *
     * <p>The charge goes where active bleeding is — distributed across bleeding regions by
     * effective bleed ({@link ShockSpend}), spilling to the chest and head only for the share a
     * region cannot take. If there is no active bleed, the chest and head pay instead. The vital
     * pools remain the kill mechanism ({@link Injury#isDead}); only the path the HP loss takes moved.
     */
    private static void shockSpend(Player player, Injury injury, boolean internalBleeding) {
        if (!IHConfig.HEMORRHAGE_MORTALITY.get()) return;

        player.getCapability(ThirstProvider.THIRST).ifPresent(thirst -> {
            // Hypovolemic shock is driven by circulating volume (vascular compartment), not by
            // total body-water percentage. Severe dehydration is allowed to cause it because low
            // total water plus limited refill can leave vascular volume critically low.
            Hemorrhage.Stage stage = Hemorrhage.stageForVascular(thirst.state().vascular());
            double perSecond = Hemorrhage.damagePerSecond(stage,
                    IHConfig.HEMORRHAGE_CLASS_II_DAMAGE_PER_SECOND.get(),
                    IHConfig.HEMORRHAGE_CLASS_III_DAMAGE_PER_SECOND.get(),
                    IHConfig.HEMORRHAGE_CLASS_IV_DAMAGE_PER_SECOND.get());
            if (perSecond <= 0.0) return;

            ShockSpend.charge(injury, (float) (perSecond / 20.0), internalBleeding);

            // The regional pools are the truth; the bar is just the mirror.
            BodyMirror.syncAggregate(player, injury);

            // A vital region at zero is fatal however it got there; hand the death to
            // vanilla so the sequence, drops and message are the real ones.
            if (injury.isDead()) {
                player.hurt(player.damageSources().generic(),
                        injury.getAggregateHealth() + 1.0f);
            }
        });
    }

}
