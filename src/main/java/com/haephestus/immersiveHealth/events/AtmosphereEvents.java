package com.haephestus.immersiveHealth.events;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.capabilities.Respiration;
import com.haephestus.immersiveHealth.capabilities.RespirationProvider;
import com.haephestus.immersiveHealth.compat.PollutionCompat;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.sim.RespirationModel;
import com.haephestus.immersivecore.api.CoreApi;
import com.haephestus.immersivecore.api.IBreathing;
import com.haephestus.immersivecore.atmosphere.AirColumn;
import com.haephestus.immersivecore.atmosphere.AirSample;
import com.haephestus.immersivecore.atmosphere.AtmosphereSettings;

/**
 * The body's response to the atmosphere: hypoxia in thin air, lung damage from toxic air, and the
 * bends from a too-fast ascent out of depth.
 *
 * <p><b>Where the inputs come from.</b> This is the seam between three mods that must not depend
 * on each other (D-045). ImmersiveCore publishes the raw air ({@link AirColumn} → {@link AirSample});
 * ImmersiveGear publishes the apparatus ({@link IBreathing} → a filtration and an oxygen-supply
 * fraction); this class is the only thing that turns the gap between those two into a body's
 * outcome. With neither sibling installed, the column still reads and the body simply takes it
 * unprotected — {@code IBreathing.NONE} is "no help", not "no system".
 *
 * <p><b>What it does, and what it does not.</b> This class owns the {@link Respiration} state
 * (how the numbers move) and the acute effects (hypoxia and the bends). It does <em>not</em> apply
 * the lung-damage presentation: that goes through the existing {@code RESPIRATORY} syndrome, which
 * {@code DiseaseEvents} owns as the one place a syndrome becomes a mob effect. So the lung damage
 * accrued here is felt over there, scaled by the same symptom-strength slider every other
 * presentation answers to.
 *
 * <p>Effects are renewed with a fresh fixed duration each tick rather than cleared explicitly —
 * the same shape {@code TemperatureEvents} uses — so recovery is simply the absence of the next
 * re-application.
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealth.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class AtmosphereEvents {

    /** Renewal window for the acute effects; comfortably above one tick so they never flicker. */
    private static final int EFFECT_REFRESH_TICKS = 40;

    /** Below this oxygen deficit nothing is felt: the ceiling boundary must not sting. */
    private static final double HYPOXIA_EFFECT_THRESHOLD = 0.02;

    /**
     * Last sampled Y per player, for the ascent-rate that provokes the bends. Transient like the
     * nitrogen it is measured against: a relog is a fresh dive, so there is nothing to persist and
     * nothing to clean up but the map itself (see {@link #onLogout}).
     */
    private static final Map<UUID, Integer> LAST_Y = new ConcurrentHashMap<>();

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Player player = event.player;
        if (player.level().isClientSide) return;
        if (!IHConfig.ENABLE_ATMOSPHERE.get()) return;

        Respiration respiration = player.getCapability(RespirationProvider.RESPIRATION).orElse(null);
        if (respiration == null) return;

        // The air the head is actually in: a body standing in a gas layer with its face above it
        // is not breathing the gas, so the column is sampled at eye height, not at the feet.
        AirSample air = AirColumn.sample(player.level(), BlockPos.containing(player.getEyePosition()));

        IBreathing breathing = CoreApi.breathing();
        boolean apparatus = breathing.enabledFor(player);
        double oxygenSupply = apparatus ? breathing.oxygenSupply(player) : 0.0;
        double filtration = apparatus ? breathing.toxinFiltration(player) : 0.0;

        // Oxygen: reserve tops up the column. A full tank removes the hypoxia entirely.
        double effectiveOxygen = RespirationModel.effectiveOxygen(air.oxygen(), oxygenSupply);
        // Acclimatization eases what is left: a fully adapted body feels no thin air at all.
        double deficit = RespirationModel.hypoxiaDeficit(effectiveOxygen, respiration.acclimatization());

        // Inhaled toxins: the column's own toxicity plus local pollution, then the mask's cut.
        double pollution = PollutionCompat.pollutionFraction(player);
        double inhaled = RespirationModel.inhaledToxicity(
                air.toxicity(), pollution, IHConfig.POLLUTION_TOXICITY_SCALE.get(), filtration);

        integrateAcclimatization(respiration, air, effectiveOxygen);
        integrateLungDamage(respiration, inhaled);
        // Nitrogen is a property of the air column, not of every dimension: an exempt dimension
        // (the Nether/End by default) has no column, so mining below its sea level must not load
        // the tissues and surfacing must not give the bends. Lung recovery and acclimatization
        // still run everywhere — the air there reads CLEAN, which is exactly "breathe and recover".
        if (AtmosphereSettings.current().appliesTo(player.level().dimension().location())) {
            integrateNitrogen(player, respiration);
        }

        if (IHConfig.ATMOSPHERE_SYMPTOM_STRENGTH.get() > 0.0) {
            applyHypoxia(player, deficit);
            applyDecompression(player, respiration);
        }

        respiration.tickDecompression();
    }

    // --- state ---------------------------------------------------------------------------------

    /**
     * Accrues acclimatization while the body is genuinely breathing thin air, and lets it decay
     * back in breathable air — see {@link RespirationModel#acclimatizationDelta}. The gate is
     * {@code effectiveOxygen < 1.0}, not merely "is at altitude": a tank that tops the oxygen up
     * means the body is not experiencing the altitude and so does not adapt to it, by design.
     */
    private static void integrateAcclimatization(Respiration respiration, AirSample air, double effectiveOxygen) {
        boolean breathingThinAir = air.isThin() && effectiveOxygen < 1.0;
        boolean lungsUnhealthy = respiration.lungDamage() > IHConfig.LUNG_UNHEALTHY_THRESHOLD.get();
        respiration.addAcclimatization(RespirationModel.acclimatizationDelta(
                breathingThinAir,
                lungsUnhealthy,
                IHConfig.ACCLIMATIZE_DAYS_HEALTHY.get(),
                IHConfig.ACCLIMATIZE_DAYS_UNHEALTHY.get(),
                IHConfig.ACCLIMATIZATION_DECAY_PER_TICK.get()));
    }

    /** Toxic air wears the lungs down; clean air lets them clear, at the slower configured rate. */
    private static void integrateLungDamage(Respiration respiration, double inhaled) {
        if (inhaled > 0.0) {
            respiration.addLungDamage(inhaled * IHConfig.TOXIC_LUNG_DAMAGE_PER_TICK.get());
        } else {
            respiration.addLungDamage(-IHConfig.LUNG_RECOVERY_PER_TICK.get());
        }
    }

    /**
     * Loads and off-gasses nitrogen with depth, and provokes the bends on a fast ascent out of a
     * loaded tissue — the maths is {@link RespirationModel#nitrogenDelta} and
     * {@link RespirationModel#provokesBends}. Depth is measured below sea level, so the same code
     * works for a deep mine and for open water. An episode spends half the load.
     */
    private static void integrateNitrogen(Player player, Respiration respiration) {
        int y = player.blockPosition().getY();
        int seaLevel = player.level().getSeaLevel();
        respiration.addNitrogenLoad(RespirationModel.nitrogenDelta(
                y, seaLevel,
                IHConfig.NITROGEN_GAIN_PER_BLOCK_TICK.get(),
                IHConfig.NITROGEN_DECAY_PER_TICK.get()));

        int lastY = LAST_Y.getOrDefault(player.getUUID(), y);
        LAST_Y.put(player.getUUID(), y);
        double ascent = y - lastY;

        if (RespirationModel.provokesBends(
                respiration.decompressionTicks(), ascent,
                IHConfig.DCS_ASCENT_THRESHOLD_BLOCKS_PER_TICK.get(),
                respiration.nitrogenLoad(),
                IHConfig.DCS_NITROGEN_THRESHOLD.get())) {
            respiration.setDecompressionTicks(IHConfig.DCS_DURATION_TICKS.get());
            respiration.setNitrogenLoad(respiration.nitrogenLoad() * 0.5);
        }
    }

    // --- effects -------------------------------------------------------------------------------

    /**
     * Slowness and mining fatigue, both scaled by the oxygen deficit. The two amplifiers are
     * rounded to the nearest whole level, so the effect ramps in steps as the air thins — "much
     * harder lower down", not an on/off switch at the ceiling.
     */
    private static void applyHypoxia(Player player, double deficit) {
        if (deficit < HYPOXIA_EFFECT_THRESHOLD) return;
        double strength = IHConfig.ATMOSPHERE_SYMPTOM_STRENGTH.get();
        int slowness = RespirationModel.amplifier(deficit, IHConfig.HYPOXIA_SLOWNESS_MAX_AMPLIFIER.get(), strength);
        int fatigue = RespirationModel.amplifier(deficit, IHConfig.HYPOXIA_MINING_FATIGUE_MAX_AMPLIFIER.get(), strength);
        add(player, MobEffects.MOVEMENT_SLOWDOWN, slowness);
        add(player, MobEffects.DIG_SLOWDOWN, fatigue);
    }

    /**
     * The bends: nausea and slowness for the duration of the episode, and optional damage. Damage
     * is off by default — the effects are the presentation — and is applied once per second rather
     * than per tick so the config reads in health-per-second.
     */
    private static void applyDecompression(Player player, Respiration respiration) {
        if (respiration.decompressionTicks() <= 0) return;
        add(player, MobEffects.CONFUSION, 0);
        add(player, MobEffects.MOVEMENT_SLOWDOWN, 0);

        double damagePerSecond = IHConfig.DCS_DAMAGE_PER_SECOND.get();
        if (damagePerSecond > 0.0 && player.tickCount % 20 == 0) {
            player.hurt(player.damageSources().generic(), (float) damagePerSecond);
        }
    }

    /** Applies one effect, renewed for {@link #EFFECT_REFRESH_TICKS}, particles off. */
    private static void add(Player player, MobEffect effect, int amplifier) {
        player.addEffect(new MobEffectInstance(
                effect, EFFECT_REFRESH_TICKS, Math.max(0, amplifier), false, false, false));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_Y.remove(event.getEntity().getUUID());
    }
}
