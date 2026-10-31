package com.haephestus.immersiveHealth.events;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.InjuryProvider;
import com.haephestus.immersiveHealth.capabilities.Thirst;
import com.haephestus.immersiveHealth.capabilities.ThirstProvider;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.sim.Bleeding;
import com.haephestus.immersiveHealth.sim.BodyDamage;
import com.haephestus.immersiveHealth.sim.DamageProfile;
import com.haephestus.immersiveHealth.sim.Hemorrhage;
import com.haephestus.immersiveHealth.sim.WoundCare;

import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The per-tick bleed drain plus the haemorrhage ladder: open wounds remove circulating
 * volume from the body, and once enough volume has gone the body itself begins to spend.
 *
 * <p><b>Why this lives here rather than in {@code sim.Bleeding}.</b> Bleeding is a property
 * of the injury (pure); deciding that a volume deficit kills the player is an integration
 * rule that reads capabilities and writes them back, which is what an event class is for.
 *
 * <p><b>The two halves.</b> {@code Bleeding.tick} moves volume from the compartments at
 * Phase.START, before ThirstEvents compensates from the tissue reservoir; this class then
 * reads the resulting deficit and spends regional health at the haemorrhage class rate
 * (see {@code sim.Hemorrhage}). The spend goes through {@code BodyDamage} so the regional
 * pools stay the single source of truth that {@code BodyMirror} writes back to vanilla
 * health, and {@code Injury#isDead} stays the authority on whether the heart has stopped
 * — exactly the starvation idiom in {@code NutritionEvents}.
 *
 * <p><b>Why it can kill at all now.</b> Before this the model drained blood forever but
 * nothing spent health on the way down: a body could be empty and still walking. The ladder
 * fixes that. Class I (to 15% lost) is free by design — the body compensates — and every
 * class above it spends health proportional to how deep into shock the body is, so a
 * graze is an annoyance and an untreated arterial wound is a countdown the player can see
 * on the panel and race against with a bandage and a drink.
 *
 * <p>Gated on {@code enableInjuries}: if the regional damage pipeline is off, no wound can
 * exist to bleed, so there is nothing to do.
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealth.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class BleedingEvents {

    /** Regions the shock spend hits first — the heart and head go before the limbs. */
    private static final BodyRegion[] VITALS_FIRST = {
            BodyRegion.CHEST, BodyRegion.HEAD
    };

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

        // Cheap early-out: read the injury first, and only reach for the thirst capability
        // when there is actually blood to lose. The overwhelming majority of ticks have no
        // bleeding region, and this keeps them to a single capability lookup.
        Injury injury = player.getCapability(InjuryProvider.INJURY).orElse(null);
        if (injury == null) return;
        // The drug window counts down even while nothing bleeds — and even when the drain
        // itself is configured off — so the early-out must not sit in front of the decrement.
        WoundCare.tickAnticoagulation(injury);
        if (rate <= 0.0) return;
        if (Bleeding.lossPerTick(injury, rate) <= 0.0) {
            // Nothing is bleeding this tick. A stabilised body still spends down its
            // deficit via the ladder below (it does not gain back blood on its own), so
            // the thirst lookup is still worth paying.
            shockSpend(player, injury, rate);
            return;
        }

        player.getCapability(ThirstProvider.THIRST).ifPresent(thirst ->
                Bleeding.tick(injury, thirst, rate));
        shockSpend(player, injury, rate);
    }

    /** Spends regional health at the current haemorrhage class rate, if any class is reached. */
    private static void shockSpend(Player player, Injury injury, double bleedRate) {
        if (!IHConfig.HEMORRHAGE_MORTALITY.get()) return;

        player.getCapability(ThirstProvider.THIRST).ifPresent(thirst -> {
            // The ladder reads the vascular compartment — the blood — against its 5 L
            // setpoint, because the classes are clinical bands of blood volume lost. Total
            // body water is the thirst system's denominator and must not reach this ladder:
            // keying shock off the 42 L tank read ordinary thirst as Class IV hemorrhage
            // ("dying constantly", the D-08x death loop — CapabilityEvents.clamp javadoc).
            // Bleeding is the drain that depletes vascular faster than redistribute defends
            // it, so "shock only fires when actually bleeding" falls out of the physics
            // rather than being enforced by a wound flag here.
            Hemorrhage.Stage stage = Hemorrhage.stageForVascular(thirst.state().vascular());
            double perSecond = Hemorrhage.damagePerSecond(stage,
                    IHConfig.HEMORRHAGE_CLASS_II_DAMAGE_PER_SECOND.get(),
                    IHConfig.HEMORRHAGE_CLASS_III_DAMAGE_PER_SECOND.get(),
                    IHConfig.HEMORRHAGE_CLASS_IV_DAMAGE_PER_SECOND.get());
            if (perSecond <= 0.0) return;

            float perTick = (float) (perSecond / 20.0);
            for (BodyRegion region : VITALS_FIRST) {
                // Overkill on a region is not redistributed to the next one — a blow that
                // empties an arm wastes the rest on the arm, and shock spends the same way.
                BodyDamage.apply(injury, region, perTick, DamageProfile.NONE);
            }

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
