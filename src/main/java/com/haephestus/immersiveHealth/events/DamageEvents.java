package com.haephestus.immersiveHealth.events;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.InjuryProvider;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.damage.DamageSourceClassifier;
import com.haephestus.immersiveHealth.damage.HitLocationResolver;
import com.haephestus.immersiveHealth.sim.BodyDamage;
import com.haephestus.immersiveHealth.sim.DamageProfile;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The regional damage pipeline: every hit on a player becomes damage to one
 * {@link BodyRegion}, and vanilla health becomes a readout of the total.
 *
 * <p><b>Why {@link LivingDamageEvent} and not {@code LivingHurtEvent}.</b> The spec
 * originally said LivingHurtEvent. That is wrong, and it would have been a quiet
 * balance catastrophe. LivingHurtEvent fires with the <em>incoming</em> amount, before
 * any mitigation. Routing through it and cancelling would mean armour, resistance and
 * absorption never applied to a single point of damage — a netherite chestplate would
 * stop protecting the chest entirely, and every hit would hurt exactly as much as a bare
 * player took.
 *
 * <p>LivingDamageEvent fires from {@code LivingEntity#actuallyHurt} and
 * {@code Player#actuallyHurt} with the <em>final</em> amount: armour, potion effects and
 * absorption have all been applied, and armour durability and absorption hearts have
 * already been spent. Forge's own javadoc states this. Hooking there means the six
 * regions inherit the whole vanilla mitigation model for free, and the body simply
 * decides <em>where</em> the damage lands rather than <em>how much</em> it is.
 *
 * <p><b>Vanilla is a mirror, never an input.</b> We cancel the vanilla hit and write the
 * aggregate back. Nothing reads {@code player.getHealth()} to decide anything.
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealth.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class DamageEvents {

    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent event) {
        if (!IHConfig.ENABLE_INJURIES.get()) return;
        if (!(event.getEntity() instanceof Player player)) return;

        Injury injury = player.getCapability(InjuryProvider.INJURY).orElse(null);
        if (injury == null) return;

        float amount = event.getAmount();
        if (amount <= 0f) return;

        DamageSource source = event.getSource();
        Entity attacker = source.getEntity();

        BodyRegion region = HitLocationResolver.resolve(player, source);
        DamageProfile profile = DamageSourceClassifier.classify(source, attacker);

        BodyDamage.Result result = BodyDamage.apply(injury, region, amount, profile);

        // The bridge to the disease model: the wound this hit just opened is the exposure a wound
        // infection can take hold from. Skipped for a lethal hit inside the call. The exposure is
        // built from the result, so it cannot disagree with the injury that was actually dealt.
        DiseaseEvents.exposeWound(player, result, profile);

        if (result.isLethal()) {
            // A vital region hit zero. Hand the kill back to vanilla so the death
            // sequence — animation, drops, advancement, death message — is the real one
            // rather than a hand-rolled imitation. Inflate the amount past whatever
            // vanilla health currently reads so it cannot survive a hit that has already
            // been accounted for in the body.
            event.setAmount(Math.max(event.getAmount(), player.getHealth()) + 1f);
            BodyMirror.syncAggregate(player, injury);
            return; // deliberately NOT cancelled — vanilla must run to kill them
        }

        event.setCanceled(true);
        BodyMirror.syncAggregate(player, injury);
    }
}
