package com.haephestus.immersiveHealth.events;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.InjuryProvider;
import com.haephestus.immersiveHealth.capabilities.Musculature;
import com.haephestus.immersiveHealth.capabilities.MusculatureProvider;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.sim.Absorption;
import com.haephestus.immersiveHealth.sim.Age;

import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The slow recovery half of absorption: a region's spent pool creeps back toward the ceiling its
 * musculature justifies (D-010).
 *
 * <p>This is the only writer of capacity — the damage pipeline only ever <em>spends</em>, so
 * {@link Absorption#tick} is called from exactly one place and the ceiling cannot be granted two
 * different ways. Both halves read musculature through this class because only here do the two
 * capabilities that make absorption real sit in the same frame: the injury that holds the pool and
 * the musculature that bounds it.
 *
 * <p><b>Runs at {@link TickEvent.Phase#END}</b> — recovery passes in this mod sit at END
 * ({@code ThirstEvents}, {@code NutritionEvents}), and the pass that can <em>spend</em> the pool
 * runs from the damage event, which is outside the tick entirely. START would be harmless but has
 * no ordering requirement to honour, and END keeps recovery grouped with recovery.
 *
 * <p>Gated on {@code enableMusculature} first: with musculature off nothing was ever trained, so a
 * pool cannot exist and there is nothing to reconcile. The cap and the refill rate come from
 * {@code physicalDevelopment.*}, and a cap of 0 disables absorption without touching the rest.
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealth.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class AbsorptionEvents {

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Player player = event.player;
        if (player.level().isClientSide) return; // server owns the truth
        if (!IHConfig.ENABLE_MUSCULATURE.get()) return;
        if (!IHConfig.ENABLE_INJURIES.get()) return; // no injury capability to hold a pool

        // Cheap early-out on the configuration before any capability lookup: a server that has
        // disabled absorption or set it to never refill does not need two lookups a tick per player.
        float cap = IHConfig.ABSORPTION_CAPACITY_CAP.get().floatValue();
        if (cap <= 0f) return;

        // Age slows the refill (sim.Age). It is a factor on the RATE only, never on the ceiling: an
        // old body still banks the pool its musculature justifies, it just takes longer to get it
        // back. With age gating off — or anywhere inside the peak window, which is the default —
        // this is exactly 1.0 and the regen is unchanged.
        double regen = IHConfig.ABSORPTION_REGEN_PER_SECOND.get()
                * Age.regenFactor(IHConfig.AGE_YEARS.get(), IHConfig.ENABLE_AGE.get());

        Injury injury = player.getCapability(InjuryProvider.INJURY).orElse(null);
        if (injury == null) return;

        Musculature musculature = player.getCapability(MusculatureProvider.MUSCULATURE).orElse(null);
        if (musculature == null) return;

        float base = IHConfig.ABSORPTION_CAPACITY_BASE.get().floatValue();
        float perToughness = IHConfig.ABSORPTION_CAPACITY_PER_TOUGHNESS.get().floatValue();

        // Every region, every tick, deliberately. The whole pass is six clamped float adds, and
        // skipping a region whose pool looks settled is how a fallen ceiling would go unclamped —
        // a body that lost its conditioning would keep banking a pool it no longer has the right
        // to, until someone refilled it. The early-outs that are worth their cost (the config
        // gates above) are already paid before any per-region work.
        for (BodyRegion region : BodyRegion.values()) {
            Absorption.tick(injury.get(region),
                    capacityOf(musculature, region, base, perToughness, cap),
                    (float) regen);
        }
    }

    /** The derived ceiling for one region: {@code Absorption.capacity} over this body's own group. */
    private static float capacityOf(Musculature musculature, BodyRegion region, float base,
                                    float perToughness, float cap) {
        Musculature.Group group = Absorption.groupFor(region);
        double toughness = group == null ? 0.0 : musculature.toughness(group);
        return Absorption.capacity(base, toughness, perToughness, cap);
    }
}
