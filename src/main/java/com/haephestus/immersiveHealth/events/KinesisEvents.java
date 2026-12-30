package com.haephestus.immersiveHealth.events;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.capabilities.Endurance;
import com.haephestus.immersiveHealth.capabilities.Fatigue;
import com.haephestus.immersiveHealth.capabilities.FatigueProvider;
import com.haephestus.immersiveHealth.capabilities.KinesisCapabilityProvider;
import com.haephestus.immersiveHealth.capabilities.Musculature;
import com.haephestus.immersiveHealth.capabilities.MusculatureProvider;
import com.haephestus.immersiveHealth.capabilities.Nutrition;
import com.haephestus.immersiveHealth.capabilities.NutritionProvider;
import com.haephestus.immersiveHealth.capabilities.Stamina;
import com.haephestus.immersiveHealth.capabilities.Thirst;
import com.haephestus.immersiveHealth.capabilities.ThirstProvider;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.content.ModSounds;
import com.haephestus.immersiveHealth.physiology.ConditionTracker;
import com.haephestus.immersiveHealth.physiology.ExertionTracker;
import com.haephestus.immersiveHealth.physiology.KinesisDrain;
import com.haephestus.immersiveHealth.physiology.KinesisModifiers;
import com.haephestus.immersiveHealth.sim.Age;
import com.haephestus.immersiveHealth.sim.Kinesis;

/**
 * The tick engine of the kinesis vertical slice.
 *
 * <p>Everything on the FORGE bus; the server is the single source of truth (the HUD syncs the
 * values to the client).
 *
 * <h2>The fuel model (see {@code sim.Kinesis})</h2>
 * Two fuels, one speed readout:
 * <ul>
 *   <li><b>Stamina</b> — the fast anaerobic pool. Sprinting, jumping, combat and parkour spend it.
 *       While any remains, {@link Kinesis.Fuel#ANAEROBIC} holds full sprint speed.</li>
 *   <li><b>Endurance</b> — the long aerobic reserve. When stamina is dry the ceiling drops to a
 *       jog, and every step is paid from endurance at a <em>duration-matched</em> rate: the tank
 *       is sized so it lasts {@code enduranceSeconds} of continuous jog, which conditioning
 *       stretches from the unfit to the elite endpoint. This is what makes it minutes-to-a-day,
 *       not "stamina bar #2".</li>
 * </ul>
 * The speed readout is a {@code MOVEMENT_SPEED} attribute modifier, not a potion: precise, no
 * icon, and it cannot fight other movement effects (see {@link #updateSpeedModifier}).
 *
 * <p>Recovery is additive, never gated: stamina regen is rest <em>plus</em> water <em>plus</em>
 * glucose (each its own config knob), all suppressed by breath/fatigue. Endurance recovery was
 * already additive — rest, eating and sleeping each contribute.
 *
 * <p>Musculature trains by use and decays by disuse: sustained jogging (aerobic) trains
 * {@code CHEST} + {@code LEGS}, sprinting trains {@code LEGS}, and each group decays every tick.
 * Melee strength training lives in {@code CombatEvents}; this class owns locomotion conditioning.
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealth.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class KinesisEvents {

    /** Horizontal move (blocks/tick, squared) above which we count you as "walking". */
    private static final double WALK_THRESHOLD_SQ = 0.0004; // ~0.02 blocks/tick

    /** Our own speed modifier; a fixed UUID so it never collides with vanilla or other mods. */
    private static final UUID SPEED_MODIFIER_UUID = UUID.fromString("7d2e0c4a-9f3b-4a1c-8e6d-0b2a5c8f1e64");

    /** Jump fatigue pulse, on the 0..100 scale (the old ConditionTracker pulse of 0.005 of 1.0). */
    private static final double JUMP_FATIGUE_PULSE = 0.5;

    /** Per-player cooldown for low-stamina breathing sound, in ticks. */
    private static final Map<UUID, Integer> BREATH_SOUND_COOLDOWN = new ConcurrentHashMap<>();
    private static final int BREATH_SOUND_INTERVAL_TICKS = 60;

    /**
     * Per-player movement snapshot from last tick, used to detect walking and jumps
     * SERVER-SIDE from synced position (Forge's LivingJumpEvent fires client-only for
     * players, so we can't rely on it). Cleared on logout.
     */
    private static final Map<UUID, double[]> LAST_STATE = new ConcurrentHashMap<>();
    // index layout: [0]=x [1]=y [2]=z [3]=onGround(1/0)

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Player player = event.player;
        if (player.level().isClientSide) return; // server owns the truth
        if (!IHConfig.ENABLE_STAMINA.get()) return; // stamina system disabled in config

        var staminaCap = player.getCapability(KinesisCapabilityProvider.STAMINA).resolve();
        var enduranceCap = player.getCapability(KinesisCapabilityProvider.ENDURANCE).resolve();
        if (staminaCap.isEmpty() || enduranceCap.isEmpty()) return;

        Stamina stamina = staminaCap.get();
        Endurance endurance = enduranceCap.get();

        ExertionTracker.tick(player); // advance the "time since strenuous activity" clock

        // Figure out how the player moved this tick from synced position.
        double[] prev = LAST_STATE.get(player.getUUID());
        double x = player.getX(), y = player.getY(), z = player.getZ();
        boolean onGround = player.onGround();
        double dx = prev == null ? 0 : x - prev[0];
        double dz = prev == null ? 0 : z - prev[2];
        double horizontalSq = dx * dx + dz * dz;
        boolean wasOnGround = prev == null || prev[3] != 0;
        boolean rose = prev != null && y > prev[1] + 0.02;

        // A SLEEPING body is RESTING, whatever contradictory state the entity still carries.
        // Vanilla does not clear the sprint flag when a player enters a bed, and the sleep
        // position is pinned, so the horizontal check cannot vouch that the body is still. Left
        // unguarded the classifier reads a player who lay down while sprinting as sprinting all
        // night: stamina drains continuously, spills into endurance, and the standing-still regen
        // branch below is never reached. Force every movement signal off while asleep.
        boolean sleeping = player.isSleeping();
        boolean jumped = !sleeping && wasOnGround && !onGround && rose; // ground -> air while rising
        LAST_STATE.put(player.getUUID(), new double[]{x, y, z, onGround ? 1 : 0});

        boolean sprinting = !sleeping && player.isSprinting();
        boolean walking  = !sleeping && onGround && horizontalSq > WALK_THRESHOLD_SQ;
        boolean moving   = sprinting || walking;

        // Advance breath debt and fatigue for this tick BEFORE reading them, so the
        // current tick's drain sees the current tick's body state.
        double activity =
                sprinting ? ConditionTracker.ACTIVITY_SPRINT
              : walking   ? ConditionTracker.ACTIVITY_WALK
              :             ConditionTracker.ACTIVITY_IDLE;
        ConditionTracker.tick(player, activity);
        updateFatigue(player, activity, moving, sleeping, jumped);

        double drainMult = KinesisModifiers.staminaDrainMultiplier(player);
        double regenMult = KinesisModifiers.staminaRegenMultiplier(player);

        // Conditioning + musculature training/decay. Decay applies every tick the system is on
        // (a body at rest loses fitness); the movement paths below add their gains to whatever
        // they exercise. Gain > decay by design, so training still nets up.
        Musculature musculature = musculatureOf(player);
        boolean train = musculature != null && IHConfig.ENABLE_MUSCULATURE.get();
        // The age ceiling on potential (sim.Age). Read once per tick and threaded through every
        // gain below, so a body cannot train past what its age allows; cap() also brings down a
        // group that was trained above a ceiling the config has since lowered.
        double ceiling = train
                ? Age.musculatureCeiling(IHConfig.AGE_YEARS.get(), IHConfig.ENABLE_AGE.get())
                : Musculature.MAX;
        if (train) {
            for (Musculature.Group group : Musculature.Group.values()) {
                musculature.decay(group, IHConfig.MUSCULATURE_CONDITIONING_DECAY_PER_TICK.get(), 0.0);
                musculature.cap(group, ceiling);
            }
        }
        double conditioning = train ? musculature.runningConditioning() : 0.0;

        // --- one-off jump cost (jumping is strenuous) ---
        if (jumped) {
            KinesisDrain.spend(stamina, endurance, IHConfig.JUMP_COST.get() * drainMult);
            ConditionTracker.jumpPulse(player);
            ExertionTracker.markExertion(player);
            if (train) musculature.train(Musculature.Group.LEGS,
                    IHConfig.MUSCULATURE_CONDITIONING_GAIN_PER_TICK.get(), 0.0, ceiling);
        }

        // --- which fuel is carrying the body, and what that means for speed ---
        double enduranceLevel = IHConfig.ENABLE_ENDURANCE.get() ? endurance.getEndurance() : 0.0;
        Kinesis.Fuel fuel = Kinesis.fuelOf(stamina.getStamina(), enduranceLevel);
        updateSpeedModifier(player, fuel, conditioning);

        // --- continuous movement cost / regen ---
        if (moving && fuel == Kinesis.Fuel.AEROBIC) {
            // Stamina is dry and the body is moving: the aerobic reserve carries it, and the
            // ceiling is a jog (see updateSpeedModifier). Endurance drains at the duration-matched
            // rate so the tank lasts exactly enduranceSeconds of continuous movement — the number
            // that conditioning stretches from unfit to elite.
            double seconds = Kinesis.enduranceSeconds(conditioning,
                    IHConfig.ENDURANCE_UNFIT_SECONDS.get(),
                    IHConfig.ENDURANCE_ELITE_SECONDS.get(),
                    IHConfig.ENDURANCE_MAX_SECONDS.get());
            double perTick = endurance.getMaxEndurance() / Math.max(1.0, seconds * 20.0);
            endurance.setEndurance(endurance.getEndurance() - perTick);
            ExertionTracker.markExertion(player);
            // Sustained sub-maximal work is exactly what builds cardiorespiratory + leg fitness.
            if (train) {
                double gain = IHConfig.MUSCULATURE_CONDITIONING_GAIN_PER_TICK.get();
                musculature.train(Musculature.Group.CHEST, gain, 0.0, ceiling);
                musculature.train(Musculature.Group.LEGS, gain, 0.0, ceiling);
            }
        } else if (sprinting) {
            KinesisDrain.spend(stamina, endurance, IHConfig.SPRINT_DRAIN.get() * drainMult);
            ExertionTracker.markExertion(player); // running is strenuous
            if (train) musculature.train(Musculature.Group.LEGS,
                    IHConfig.MUSCULATURE_CONDITIONING_GAIN_PER_TICK.get(), 0.0, ceiling);
        } else if (walking) {
            // Walking is a NET rate: regen minus cost. A fresh walker is net-positive
            // (walking recovers); a winded or fatigued walker is net-negative. Both
            // halves are individually scaled by condition, so the crossover happens
            // smoothly as breath/fatigue accumulate -- no threshold check required here.
            //
            // Walking is light activity: it does NOT call ExertionTracker.markExertion,
            // so a walker's endurance rest timer is not reset by their own walk.
            double walkCost  = IHConfig.WALK_BASE_COST.get() * drainMult;
            double walkRegen = IHConfig.WALK_REGEN.get()      * regenMult;
            double walkDelta = walkRegen - walkCost;
            if (walkDelta >= 0.0) {
                stamina.setStamina(stamina.getStamina() + walkDelta);
            } else {
                KinesisDrain.spend(stamina, endurance, -walkDelta);
            }
            // Endurance recovery -- at a reduced rate. Active recovery is real recovery.
            recoverEndurance(player, stamina, endurance,
                    IHConfig.ENDURANCE_WALK_RECOVERY_FACTOR.get());
        } else {
            // Standing still: STAMINA refills from THREE additive inputs -- rest, water and
            // glucose -- never gated on any single one. All of it suppressed by breath debt
            // and fatigue via regenMult, so a winded body still cannot recover at full rate.
            double rest    = IHConfig.STAMINA_REGEN.get();
            double water   = IHConfig.STAMINA_WATER_REGEN.get() * hydrationFraction(player);
            double glucose = IHConfig.STAMINA_GLUCOSE_REGEN.get() * carbohydrateFraction(player);
            stamina.setStamina(stamina.getStamina() + (rest + water + glucose) * regenMult);

            // Endurance recovery -- at the full resting rate.
            recoverEndurance(player, stamina, endurance, 1.0);
        }

        maybePlayLowStaminaBreath(player, stamina, endurance, moving, sprinting);
    }

    /**
     * Basic SLEEP QUALITY (0.1..1.0): sleeping while hungry, dehydrated, or at an
     * uncomfortable body temperature gives poorer endurance recovery. See
     * docs/PHYSIOLOGY_PLAN.md for the fuller planned model (whole-night accrual,
     * wake bonus, safety/comfort).
     *
     * <p>Reads nutrition from the mod's fuel pools ({@link Nutrition}), not from
     * vanilla {@code FoodData}, per D-069.
     */
    private static double sleepQuality(Player player) {
        double q = 1.0;

        // Food component: average of macro fractions, clamped to 0.3..1.0.
        // A well-fed body (all macros > 0) gets 1.0; a starving body gets 0.3.
        double foodFraction = 1.0;
        var nutCap = player.getCapability(NutritionProvider.NUTRITION).resolve();
        if (nutCap.isPresent()) {
            Nutrition nutrition = nutCap.get();
            double p = nutrition.getMaxProtein() <= 0 ? 1.0 : nutrition.getProteinFraction();
            double c = nutrition.getMaxCarbohydrate() <= 0 ? 1.0 : nutrition.getCarbohydrateFraction();
            double f = nutrition.getMaxFat() <= 0 ? 1.0 : nutrition.getFatFraction();
            foodFraction = (p + c + f) / 3.0;
        }
        q *= clamp(foodFraction, 0.3, 1.0);

        // Hydration component: from mod Thirst capability.
        double hydration = player.getCapability(ThirstProvider.THIRST).resolve()
                .map(Thirst::getHydrationFraction).orElse(1.0);
        q *= clamp(hydration, 0.3, 1.0);

        // Body temperature component.
        double bodyTemp = TemperatureEvents.getEffectiveBodyTemperature(player).orElse(0.0);
        if (Math.abs(bodyTemp) > 40) q *= 0.5; // too hot/cold to sleep well
        return clamp(q, 0.1, 1.0);
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** Free the per-player state when they leave, so the maps can't grow. */
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_STATE.remove(event.getEntity().getUUID());
        BREATH_SOUND_COOLDOWN.remove(event.getEntity().getUUID());
        ExertionTracker.clear(event.getEntity());
        ConditionTracker.clear(event.getEntity());
    }

    /**
     * Low-stamina/exertion breathing cue.
     * Plays a vanilla breath sound when stamina is low during exertion. Mod sound is optional.
     */
    private static void maybePlayLowStaminaBreath(Player player, Stamina stamina, Endurance endurance,
                                                  boolean moving, boolean sprinting) {
        if (!moving && !sprinting) return;
        double staminaFrac = stamina.getStaminaFraction();
        double enduranceFrac = endurance.getEnduranceFraction();
        boolean exhausted = staminaFrac <= 0.25 || enduranceFrac <= 0.20;
        boolean exerting = sprinting || staminaFrac <= 0.40;
        if (!exhausted && !exerting) return;

        int cd = BREATH_SOUND_COOLDOWN.getOrDefault(player.getUUID(), 0);
        if (cd > 0) {
            BREATH_SOUND_COOLDOWN.put(player.getUUID(), cd - 1);
            return;
        }

        float volume = exhausted ? 0.6f : 0.35f;
        float pitch = exhausted ? 0.9f : 1.0f;
        net.minecraft.sounds.SoundEvent sound = com.haephestus.immersiveHealth.content.ModSounds.HEAVY_BREATHING.get();
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                sound, net.minecraft.sounds.SoundSource.PLAYERS, volume, pitch);
        BREATH_SOUND_COOLDOWN.put(player.getUUID(), exhausted ? 60 : 100); // ticks
    }

    /**
     * Express the fuel tier as a {@code MOVEMENT_SPEED} modifier, and remove it when it would be
     * a no-op.
     *
     * <p>The tiers: {@link Kinesis.Fuel#ANAEROBIC} = full speed (no modifier), {@link
     * Kinesis.Fuel#AEROBIC} = a jog whose ceiling eases from 0.85 to 0.97 as conditioning rises,
     * {@link Kinesis.Fuel#DEPLETED} = 0.70. This replaces the old Slowness potion: the modifier is
     * precise, has no icon, does not stack with other Slowness sources, and is exactly "your body
     * cannot produce sprint power on fat" made mechanical. The modifier is only re-applied when
     * the value actually changes, so it does not dirty the attribute every tick.
     *
     * @param conditioning 0..1 running conditioning (CHEST+LEGS); clamps inside {@code Kinesis}
     */
    private static void updateSpeedModifier(Player player, Kinesis.Fuel fuel, double conditioning) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;

        double multiplier = Kinesis.speedMultiplier(fuel, conditioning);
        double amount = multiplier - 1.0;

        AttributeModifier existing = speed.getModifier(SPEED_MODIFIER_UUID);
        if (existing != null && Math.abs(existing.getAmount() - amount) < 1.0E-6) return;
        if (existing != null) speed.removeModifier(existing);
        if (Math.abs(amount) > 1.0E-6) {
            speed.addTransientModifier(new AttributeModifier(
                    SPEED_MODIFIER_UUID, "immersivehealth:fuel_speed",
                    amount, AttributeModifier.Operation.MULTIPLY_BASE));
        }
    }

    /**
     * Advance the central fatigue bucket (D-049).
     *
     * <p>Sources: sustained exertion (same activity scalar as breath debt) and dehydration
     * (a dehydrated body tires whether or not it moves); a jump adds a one-off pulse.
     *
     * <p>Recovery: sleeping is the real reset; resting-but-awake bleeds off almost nothing;
     * moving clears nothing at all. This is the D-049 rule "does not clear by standing
     * still" — an afk player cannot idle their way out of an hour of movement.
     *
     * <p>Sleep-debt accumulation (the per-day "you haven't slept enough" side) is deferred
     * to the Better Days-aware slept-tick item; this drives the debuff via
     * {@code KinesisModifiers}.
     */
    private static void updateFatigue(Player player, double activity, boolean moving,
                                      boolean sleeping, boolean jumped) {
        if (!IHConfig.ENABLE_FATIGUE.get()) return;
        Fatigue fatigue = player.getCapability(FatigueProvider.FATIGUE).resolve().orElse(null);
        if (fatigue == null) return;

        double gain = activity * IHConfig.FATIGUE_GAIN.get()
                + IHConfig.FATIGUE_DEHYDRATION_GAIN_PER_TICK.get() * (1.0 - hydrationFraction(player));
        if (jumped) gain += JUMP_FATIGUE_PULSE;
        fatigue.add(gain);

        if (sleeping) {
            fatigue.add(-IHConfig.FATIGUE_SLEEP_RECOVER_PER_TICK.get());
        } else if (!moving) {
            fatigue.add(-IHConfig.FATIGUE_REST_RECOVER_PER_TICK.get());
        }
    }

    /** Hydration fraction for the water recovery input; a disabled hydration system reads full. */
    private static double hydrationFraction(Player player) {
        if (!IHConfig.ENABLE_HYDRATION.get()) return 1.0;
        return player.getCapability(ThirstProvider.THIRST).resolve()
                .map(Thirst::getHydrationFraction).orElse(1.0);
    }

    /** Carbohydrate fraction for the glucose recovery input; a disabled nutrition system reads full. */
    private static double carbohydrateFraction(Player player) {
        if (!IHConfig.ENABLE_NUTRITION.get()) return 1.0;
        return player.getCapability(NutritionProvider.NUTRITION).resolve()
                .map(n -> n.getCarbohydrateFraction()).orElse(1.0);
    }

    /** The player's musculature, or null when the capability is missing. */
    private static Musculature musculatureOf(Player player) {
        return player.getCapability(MusculatureProvider.MUSCULATURE).resolve().orElse(null);
    }

    /**
     * Endurance recovery, shared by the WALKING and STANDING-STILL branches.
     *
     * The reserve rebuilds in two parts:
     *
     *   (a) a passive trickle that applies whenever stamina has reached its
     *       ceiling -- you are not spending short-term energy, so the deep
     *       reserve creeps back.
     *
     *   (b) real recovery from SLEEP / REST / EATING -- only once enough time
     *       has passed since the last strenuous activity. Scaled by
     *       {@code activityFactor}: 1.0 for a body at full rest,
     *       {@link IHConfig#ENDURANCE_WALK_RECOVERY_FACTOR} for one that is
     *       walking.
     *
     * Finally scaled by {@link KinesisModifiers#enduranceRegenMultiplier}, which
     * is where musculature and accumulated fatigue apply.
     */
    private static void recoverEndurance(Player player, Stamina stamina, Endurance endurance,
                                         double activityFactor) {
        if (!IHConfig.ENABLE_ENDURANCE.get()) return;

        double eRate = 0.0;

        // (a) Passive slow trickle whenever stamina is topped up.
        if (stamina.getStamina() >= stamina.getMaxStamina()) {
            eRate += IHConfig.ENDURANCE_FULL_STAMINA_TRICKLE.get();
        }

        // (b) Rest / sleep / eat recovery -- gated on the exertion timer, scaled
        //     by how restful the current activity is.
        if (ExertionTracker.ticksSinceExertion(player) >= IHConfig.REST_DELAY_TICKS.get()) {
            double restRate;
            if (player.isSleeping()) {
                restRate = IHConfig.ENDURANCE_SLEEP_REGEN.get() * sleepQuality(player);
            } else {
                restRate = IHConfig.ENDURANCE_REST_REGEN.get();
                // Digesting bonus: reads the mod's Nutrition pools (D-069) rather than
                // vanilla saturation level, which is a separate mechanic.
                var nutCap = player.getCapability(NutritionProvider.NUTRITION).resolve();
                if (nutCap.isPresent()) {
                    Nutrition nutrition = nutCap.get();
                    double p = nutrition.getMaxProtein() <= 0 ? 1.0 : nutrition.getProteinFraction();
                    double c = nutrition.getMaxCarbohydrate() <= 0 ? 1.0 : nutrition.getCarbohydrateFraction();
                    double f = nutrition.getMaxFat() <= 0 ? 1.0 : nutrition.getFatFraction();
                    double avgFraction = (p + c + f) / 3.0;
                    if (avgFraction > 0) {
                        restRate += IHConfig.ENDURANCE_EAT_BONUS.get();
                    }
                }
            }
            eRate += restRate * activityFactor;
        }

        eRate *= KinesisModifiers.enduranceRegenMultiplier(player);

        if (eRate > 0) {
            endurance.setEndurance(endurance.getEndurance() + eRate);
        }
    }
}