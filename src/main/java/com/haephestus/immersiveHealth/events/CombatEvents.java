package com.haephestus.immersiveHealth.events;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.capabilities.KinesisCapabilityProvider;
import com.haephestus.immersiveHealth.capabilities.Musculature;
import com.haephestus.immersiveHealth.capabilities.MusculatureProvider;
import com.haephestus.immersiveHealth.capabilities.Stamina;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.physiology.ExertionTracker;
import com.haephestus.immersiveHealth.physiology.KinesisDrain;
import com.haephestus.immersiveHealth.sim.Age;
import com.haephestus.immersiveHealth.sim.CombatForce;

/**
 * COMBAT drains your Stamina (and then Endurance). Built on vanilla Forge events,
 * so it works with OR without Better Combat installed (Better Combat routes its
 * attacks through these same events). Your Stamina is the single source of truth.
 *
 * Rules (from the design):
 *   - Each landed MELEE hit costs stamina, scaled by the damage dealt -> light swings are
 *     cheap, heavy weapons and crits cost more ("light vs heavy" for free). Projectile
 *     and gunfire damage costs nothing here: an arrow or a TACZ round is not the body's
 *     effort, and a landed-hit event would be the wrong hook for a draw cost anyway.
 *   - A landed MELEE hit does more damage the stronger your ARMS are; an untrained
 *     body swings at baseline. This is the return half of the training loop —
 *     musculature fed on landed hits now feeds back (see sim.CombatForce).
 *   - Blocking a hit with a shield also costs stamina, scaled by damage blocked.
 *   - When stamina is empty (you're running on endurance / exhausted):
 *       * your MELEE attacks are WEAKENED (reduced damage), and
 *       * the cost drains from ENDURANCE instead.
 *   - A shield guard also falters (lets more through) when you're exhausted — but a
 *     spent guard that fought anything off still plays the block sound, so the
 *     falter is felt in the damage, not in the audio.
 *
 * NOT covered here: draining on a swing that MISSES — that needs Better Combat's
 * own attack callback (see compat/BetterCombatCompat). Everything else is here.
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealth.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class CombatEvents {

    // ---- tuning knobs ----
    private static final double ATTACK_BASE_COST = 5.0;
    private static final double ATTACK_COST_PER_DAMAGE = 1.5;
    private static final double BLOCK_BASE_COST = 4.0;
    private static final double BLOCK_COST_PER_DAMAGE = 1.0;
    private static final float EXHAUSTED_DAMAGE_MULT = 0.5f; // your hits do half damage when exhausted
    private static final float EXHAUSTED_BLOCK_MULT = 0.5f;  // your shield blocks less when exhausted

    /**
     * TACZ's own damage-type tag, so its "pretend melee" hook is not read as a swung fist.
     *
     * <p>TACZ normally fights with a custom {@code tacz:bullet} damage type whose direct entity is
     * the bullet (an {@code EntityKineticBullet}, a {@link Projectile}), so the melee test below
     * already rejects it. But TACZ is data-driven: a pack can tag a target entity with
     * {@code tacz:pretend_melee_damage_on}, and on those the direct entity becomes the shooter's
     * {@link Player}. Without this tag check that bullet would cost melee stamina, train ARMS, and
     * halve the round's damage while the shooter is exhausted — decompiled from the TACZ jar,
     * {@code EntityKineticBullet#createDamageSources}. The tag lookup is safe when TACZ is absent
     * (untagged entries everywhere read false), and covers all four TACZ bullet types.
     */
    private static final TagKey<DamageType> TACZ_BULLET_TAG =
            TagKey.create(Registries.DAMAGE_TYPE, new ResourceLocation("tacz", "bullets"));

    /** A player landed a melee hit. */
    @SubscribeEvent
    public static void onPlayerAttack(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof Player player)) return;
        if (player.level().isClientSide) return;
        if (!IHConfig.ENABLE_STAMINA.get()) return;

        // Melee means the player's own hand: any projectile (arrow, trident, a TACZ bullet in
        // flight, or — via TACZ's pretend-melee tag, above — a bullet presenting the shooter as
        // its direct entity) is NOT the body's effort, and this handler has nothing to do with it.
        // A melee hit is charged against the body that swung it; a gun or a bow pays elsewhere:
        // the honest cost of a missile weapon is the draw or the trigger discipline, which is its
        // own separate slice and must not be smuggled into a landed-hit event. The charge here is
        // strictly the swing cost, on the base damage on purpose — see sim.CombatForce.
        if (isProjectileHit(event.getSource())) return;

        double damage = event.getAmount();
        double cost = ATTACK_BASE_COST + damage * ATTACK_COST_PER_DAMAGE;
        double stamina = currentStamina(player);
        boolean exhausted = stamina <= 0;

        // Outgoing damage: strength raises it, exhaustion halves it, and both are applied exactly
        // ONCE, here — and only to the body's own swing (the projectile gate above guarantees it).
        // The cost is charged on the BASE damage on purpose — a strong player spends the same
        // effort for a swing, not a bigger one, so strength is a reward rather than a tax on the
        // reward.
        event.setAmount(CombatForce.meleeDamage((float) damage,
                meleeStrength(player),
                IHConfig.ENABLE_MUSCULATURE.get() ? IHConfig.MUSCULATURE_DAMAGE_BONUS.get() : 0.0,
                exhausted, EXHAUSTED_DAMAGE_MULT));

        KinesisDrain.spend(player, cost);
        ExertionTracker.markExertion(player); // fighting is strenuous -> delays endurance regen

        // Hitting things is how arms get stronger. Strength is earned in combat,
        // not by jogging (see Musculature), and only by swinging — not by shooting.
        if (IHConfig.ENABLE_MUSCULATURE.get()) {
            Musculature musc = player.getCapability(MusculatureProvider.MUSCULATURE)
                    .resolve().orElse(null);
            if (musc != null) {
                // The age ceiling applies to arms exactly as it does to legs (sim.Age): a body
                // cannot fight its way past what its age allows it to build.
                double ceiling = Age.musculatureCeiling(
                        IHConfig.AGE_YEARS.get(), IHConfig.ENABLE_AGE.get());
                musc.train(Musculature.Group.ARMS, 0.0,
                        IHConfig.MUSCULATURE_STRENGTH_GAIN_PER_HIT.get(), ceiling);
            }
        }
    }

    /** A player blocked an incoming hit with a shield. */
    @SubscribeEvent
    public static void onShieldBlock(ShieldBlockEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (player.level().isClientSide) return;
        if (!IHConfig.ENABLE_STAMINA.get()) return;

        double blocked = event.getBlockedDamage();
        double cost = BLOCK_BASE_COST + blocked * BLOCK_COST_PER_DAMAGE;

        // Guard falters when exhausted: let some of the blocked damage through.
        //
        // The faltered guard must not be silent. Vanilla attaches the block sound to a
        // FULL block only (decompiled LivingEntity#hurt: the SHIELD_BLOCK entity event
        // rides the flag that the hit left nothing behind), so a halved block otherwise
        // plays only the hurt sound and a successful-but-fumbling guard is
        // indistinguishable from taking the hit whole. A guard that fought anything off
        // is a success the player should hear, so this speaks the same sound vanilla's
        // entity-event handler would, at the same volume and randomised pitch window.
        if (currentStamina(player) <= 0) {
            event.setBlockedDamage(event.getBlockedDamage() * EXHAUSTED_BLOCK_MULT);
            if (event.getBlockedDamage() > 0.0f) {
                player.playSound(SoundEvents.SHIELD_BLOCK, 1.0f,
                        0.8f + player.level().random.nextFloat() * 0.4f);
            }
        }

        KinesisDrain.spend(player, cost);
    }

    // ---- helpers ----

    /**
     * True when the damage was delivered by a projectile, not the player's own hand.
     *
     * <p>Two signals, because one alone leaves a hole. {@code getDirectEntity() instanceof
     * Projectile} catches the normal case (arrow, trident, a TACZ bullet in flight) and is ammo
     * from a gun mod independent — TACZ's {@code EntityKineticBullet extends Projectile}. But
     * TACZ's {@code pretend_melee_damage_on} entity tag flips the direct entity to the shooter,
     * which would read as a swung fist — so the source is also checked against TACZ's own
     * {@code tacz:bullets} tag, which labels all four of its damage types and resolves false when
     * TACZ is not installed. See {@link #TACZ_BULLET_TAG}.
     */
    private static boolean isProjectileHit(DamageSource source) {
        Entity direct = source.getDirectEntity();
        return direct instanceof Projectile || source.is(TACZ_BULLET_TAG);
    }

    private static double currentStamina(Player player) {
        return player.getCapability(KinesisCapabilityProvider.STAMINA)
                .resolve().map(Stamina::getStamina).orElse(100.0);
    }

    /** An untrained body reads 0, which is baseline damage rather than a penalty. */
    private static double meleeStrength(Player player) {
        return player.getCapability(MusculatureProvider.MUSCULATURE)
                .resolve().map(Musculature::meleeStrength).orElse(0.0);
    }
}
