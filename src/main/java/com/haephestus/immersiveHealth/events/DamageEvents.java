package com.haephestus.immersiveHealth.events;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.InjuryProvider;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.damage.DamageSourceClassifier;
import com.haephestus.immersiveHealth.damage.HitLocationResolver;
import com.haephestus.immersiveHealth.sim.Absorption;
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

        // Absorption comes off the hit BEFORE the region does — the reward for training the region,
        // and the reason this lives here rather than inside BodyDamage. BodyDamage is the same path
        // for tourniquet necrosis and starvation, and a trained body cannot soak up its own tissue
        // dying for want of blood or food. Gated by enableMusculature; with it off nothing was ever
        // trained, so every pool reads zero and this is a no-op either way.
        float absorbed = IHConfig.ENABLE_MUSCULATURE.get()
                ? Absorption.absorb(injury.get(region), amount)
                : 0f;
        float remaining = amount - absorbed;

        if (remaining <= 0f) {
            // The pool soaked the whole hit. Nothing about the region changed, so this must NOT
            // reach BodyDamage: that would stamp the profile's wounds onto tissue the blow never
            // opened and report wound exposure to the disease model for a hit that broke no skin.
            // Vanilla still has to be cancelled or it would take the damage itself and leave the
            // mirror disagreeing with a body that correctly took nothing.
            event.setCanceled(true);
            BodyMirror.syncAggregate(player, injury);
            return;
        }

        BodyDamage.Result result = BodyDamage.apply(injury, region, remaining, profile);

        // The bridge to the disease model: the wound this hit just opened is the exposure a wound
        // infection can take hold from. Skipped for a lethal hit inside the call. The exposure is
        // built from the result, so it cannot disagree with the injury that was actually dealt.
        DiseaseEvents.exposeWound(player, result, profile);

        if (injury.isDead()) {
            // A vital region is at zero. Injury#isDead is the authority on death — not this
            // hit's transition and not vanilla health — so the decision is the body's own
            // statement ("a vital region is empty") rather than "did this particular blow
            // empty it". Hand the kill back to vanilla so the death sequence — animation,
            // drops, advancement, death message — is the real one rather than a hand-rolled
            // imitation.
            //
            // The amount comes from the body, never from player.getHealth(): the mirror is a
            // presentation of the aggregate, and reading it back here would make vanilla health
            // an input to the decision (D-001). syncAggregate below pins health to the
            // aggregate, so one past the aggregate is always fatal.
            event.setAmount(injury.getAggregateHealth() + 1f);
            BodyMirror.syncAggregate(player, injury);
            return; // deliberately NOT cancelled — vanilla must run to kill them
        }

        event.setCanceled(true);
        BodyMirror.syncAggregate(player, injury);
    }
}
