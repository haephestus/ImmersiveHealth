package com.haephestus.immersiveHealth.events;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.capabilities.Thirst;
import com.haephestus.immersiveHealth.capabilities.ThirstProvider;
import com.haephestus.immersiveHealth.compat.ColdSweatCompat;
import com.haephestus.immersiveHealth.content.DrinkEffects;
import com.haephestus.immersiveHealth.sim.DrinkDefinition;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.network.IHNetwork;
import com.haephestus.immersiveHealth.sim.BodyVolumes;
import com.haephestus.immersiveHealth.sim.Hydration;
import com.haephestus.immersiveHealth.sim.SymptomScaling;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The THIRST system engine — same three-part lifecycle as KinesisEvents
 * (attach -> keep across death -> tick), plus the optional Cold Sweat hookup.
 *
 * Thirst works completely on its own. Cold Sweat only *modulates* the drain rate
 * via ColdSweatCompat, which returns "neutral" (1.0x) whenever Cold Sweat is not
 * installed. So this system is fully functional as a standalone feature.
 *
 * NOTE: display of the value is handled centrally in DebugHudEvents so the systems
 * don't fight over the single action-bar line. This class only mutates state.
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealth.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class ThirstEvents {

    // All thirst tuning knobs now live in IHConfig (config/immersivehealth-common.toml).

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Player player = event.player;
        if (player.level().isClientSide) return; // server owns the truth
        if (!IHConfig.ENABLE_HYDRATION.get()) return; // hydration system disabled in config

        player.getCapability(ThirstProvider.THIRST).ifPresent(thirst -> {
            // What the body is doing. Fights and airborne movement outrank sprinting, because a
            // player in combat is usually moving too and reporting "sprinting" would understate
            // what the reservoir is paying.
            //
            // "Fighting" is a heuristic and deliberately so: 1.20.1 has no combat flag, and
            // `getLastHurt()` was removed in 1.19.4. The two signals below are the closest
            // honest proxies — having been hurt by a mob recently, or having landed a swing
            // within the attack cooldown. It over-counts a player who runs away and it misses a
            // fight that never lands a hit; both are cheaper here than threading a real combat
            // tracker through the water model for a multiplier between 3.0 and 3.4.
            //
            // The attack-strength read is the one that bites: getAttackStrengthScale runs 0
            // (just swung) to 1 (fully recharged), so the recovery window after a swing is
            // "< 1f", not "> 0f". "> 0f" is true on every tick a player is not literally mid-
            // swing-reset — i.e. effectively always — which classifies everyone as FIGHTING,
            // applies the 3.4x reservoir multiplier permanently, and drains the body dry.
            boolean fighting = player.getLastHurtByMob() != null
                    || player.getAttackStrengthScale(0f) < 1.0f;

            // Sleep is RESTING for the water model too. Vanilla leaves the sprint flag set when
            // a player enters a bed, so without this a sleeping player would be classified
            // SPRINTING and sweat at 3x the resting rate all night — the same stale-flag defect
            // the kinesis tick guards against.
            boolean sleeping = player.isSleeping();

            Hydration.Activity activity = Hydration.Activity.of(
                    !sleeping && fighting,
                    !sleeping && !player.onGround() && !player.isInWater(),
                    !sleeping && player.isSprinting(),
                    !sleeping && player.getDeltaMovement().horizontalDistanceSqr() > 0.001);

            // The *baseline* drain, before the activity multiplier. Hydration.tick applies the
            // activity multiplier itself (see Hydration.hydrationDrain), so multiplying here as
            // well would square it — a sprinter would pay 9x the resting rate instead of 3x,
            // and parkour 20x instead of 4.5x, which empties the reservoir fast enough that the
            // symptom ladder collapses to EXHAUSTED regardless of what the player is actually
            // doing.
            //
            // Cold Sweat, by contrast, *is* applied here: it is an external modifier on top of
            // the model rather than a term inside it, and returns 1.0 when absent.
            double baseDrain = IHConfig.HYDRATION_BASE_DRAIN.get()
                    * ColdSweatCompat.thirstDrainMultiplier(player);

            Hydration.Symptom symptom = Hydration.tick(thirst, activity, baseDrain,
                    new BodyVolumes.Tuning(
                            IHConfig.HYDRATION_SHIFT_RATE.get(),
                            IHConfig.HYDRATION_DIURESIS_RATE.get()),
                    // The gut feeds on the same cadence as the drain, so a drink's relief and the
                    // body's loss are two halves of the same tick. Nothing special-cases sleep:
                    // a sleeping player's gut drains overnight, which is the honest behaviour —
                    // the body processes what was drunk before bed even though the clock skips.
                    IHConfig.GUT_ABSORPTION_LITRES_PER_TICK.get());

            express(symptom, player);
            expressOverhydration(thirst, player);
            syncToClient(player, thirst, symptom);
        });
    }

    /**
     * Pushes the water snapshot to this player on a fixed cadence.
     *
     * <p>Four times a second, and unconditionally within that. The tempting optimisation is to
     * send only when a value has moved enough to matter, and it is wrong: the symptom is derived
     * from the two tiers, so a threshold can be crossed by a movement too small to trigger any
     * per-value delta check, and the player would see the wrong symptom line for up to a full
     * cadence. Nine bytes four times a second is not worth a state that can be quietly stale.
     *
     * <p>Only sent when at least one hydration HUD consumer is enabled. Both the optional
     * thirst bar and the XP-slot hydration bar read this snapshot.
     */
    private static void syncToClient(Player player, Thirst thirst, Hydration.Symptom symptom) {
        if (!IHConfig.SHOW_THIRST_HUD.get() && !IHConfig.SHOW_EXPERIENCE_HUD.get()) return;
        if (!(player instanceof ServerPlayer serverPlayer)) return;

        int since = TICKS_SINCE_SYNC.merge(
                player.getUUID(), 1, Integer::sum);
        if (since < SYNC_INTERVAL_TICKS) return;
        TICKS_SINCE_SYNC.put(player.getUUID(), 0);

        IHNetwork.sendHydration(serverPlayer,
                thirst.getHydrationFraction(),
                // The visible drive, read off the body (D-051): the worse of dehydration and
                // hypovolemia. A wound raises it this tick, because it happens in the vascular
                // compartment the drive reads — no second pool to wait on.
                Hydration.driveFraction(thirst.signals()),
                symptom.ordinal());
    }

    /**
     * Ticks since the last push, per player rather than global.
     *
     * <p>A single static counter would serialise every player's sync onto one tick boundary, which
     * on a busy server means every player receives their packet on the same tick as some other
     * player's and the cadence self-aligns into bursts. Keyed by UUID it stays per-player, and it
     * is cleared on logout for the same reason {@code KinesisEvents} clears its maps.
     */
    private static final Map<UUID, Integer> TICKS_SINCE_SYNC = new ConcurrentHashMap<>();

    private static final int SYNC_INTERVAL_TICKS = 5; // 4 Hz

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        TICKS_SINCE_SYNC.remove(event.getEntity().getUUID());
        // Client-side state is cleared on the client; see ClientHydration.clear.
    }

    /**
     * Turns the modelled symptom into something the player perceives.
     *
     * <p>The symptom is the cause and the vanilla effect is only the delivery mechanism, so the
     * ordering matters: the driest tier wins when several apply, rather than the last one
     * written overwriting an earlier one.
     *
     * <p>Each tier is re-applied for a short window rather than left to time out on its own.
     * A one-shot effect would wear off while the player is still dehydrated, which would let a
     * player out-wait their own symptoms by standing still. Re-applying is what makes dehydration
     * a state you have to fix, not a timer you can sleep through.
     *
     * <p><b>Reading {@link MobEffects#CONFUSION} as nausea.</b> Under this project's Parchment
     * mappings there is no {@code MobEffects.NAUSEA}: {@code CONFUSION} <em>is</em> the effect
     * registered as {@code minecraft:nausea} (packed colour {@code 0x553D80}), verified by
     * disassembling {@code MobEffects}. So the same field is used for the queasiness of falling
     * blood volume and for the sickness of collapse, and "nausea" and "confusion" cannot be two
     * different tiers of the same ladder. Dizziness therefore uses {@link MobEffects#BLINDNESS},
     * which is both the closest vanilla proxy for a spinning head and stronger, so the tiers stay
     * visually distinct.
     *
     * <p><b>Nausea does not start until DIZZY.</b> The mouth tier is a warning, not a
     * punishment — it carries no queasiness at all. Nausea is the symptom players notice and
     * blame on the mod, so it is held back until circulating volume has actually fallen
     * ({@link Hydration#DIZZY_DRIVE}), which is the point at which "the room is spinning" is the
     * physically honest reading. An earlier onset made a merely dry body feel seasick.
     *
     * <p><b>Strength is a threshold, not a scale — this is a real limitation, not a shortcut.</b>
     * {@link MobEffectInstance}'s amplitude is an {@code int} at whole levels: there is no such
     * thing as 40% nausea. Encoding a 0..1 strength by dividing would mean every strength below
     * 1.0 collapses to amplitude 0 and the config does nothing, which is worse than useless. So
     * strength instead decides <em>whether a tier is reached at all</em>, and each effect on the
     * tier has its own floor for how low it can be scaled. The consequence, stated plainly: you
     * can turn symptoms off and you can take them down to amplitude 0, but between those two
     * points the ladder has fewer distinct steps than the slider suggests. Anyone wanting true
     * continuous nausea scaling has to fork the effect, and vanilla offers no partial-amplitude
     * hook for it.
     */
    private static void express(Hydration.Symptom symptom, Player player) {
        // Read once. Two sliders, and both may be 0 while the body is still dehydrated — which is
        // the intended way to turn symptoms off without turning hydration off.
        double ladder = IHConfig.SYMPTOM_STRENGTH.get();
        double nausea = SymptomScaling.nausea(ladder, IHConfig.CONFUSION_STRENGTH.get());
        if (ladder <= 0.0) return;

        switch (symptom) {
            case NONE -> { }

            // Rising concentration, mouth only. Deliberately no effect: a dry throat is a warning
            // on the panel, not a debuff, and it does NOT carry queasiness — see the class note
            // on why nausea is held back to DIZZY. This is the ladder's only cost-free tier; the
            // appetite-loss HUNGER signal that used to sit above it was removed (its green
            // particle swirl was unwanted — diseases keep their own hunger).
            case DRY_THROAT -> { }

            // Falling circulating volume. This is where queasiness starts, and it is finally
            // justified: the darkening/tunnelling of BLINDNESS reads as the room spinning, and
            // confusion-level queasiness at a higher amplitude makes it something the player
            // cannot simply ignore.
            case DIZZY -> {
                nausea(player, nausea, 200, 0);
                scaled(player, MobEffects.BLINDNESS, ladder, 60, 0);
                scaled(player, MobEffects.WEAKNESS, ladder, 120, 0);
            }

            // Empty. Everything above, held until they drink. This is the only tier that
            // genuinely stops play, and it stays reversible for as long as there is water left
            // to lose — the difficulty is getting to water, not surviving the attempt.
            case EXHAUSTED -> {
                // The one tier that keeps its amplitude-1 escalation above a partial strength:
                // severity has to be distinguishable, so EXHAUSTED is the floor that survives
                // any non-zero strength. Set symptomStrength to 0 to remove it entirely.
                nausea(player, nausea, 300, 1);
                scaled(player, MobEffects.BLINDNESS, ladder, 100, 0);
                scaled(player, MobEffects.WEAKNESS, ladder, 200, 1);
                scaled(player, MobEffects.MOVEMENT_SLOWDOWN, ladder, 200, 0);
            }
        }
    }

    /**
     * Applies an effect only if {@code strength} has reached the amplitude it is asking for.
     *
     * <p>This is the whole of the strength behaviour, and it is a threshold on purpose — see the
     * note on {@link #express} about {@link MobEffectInstance} having no partial amplitude. At
     * {@code strength >= 1} every call applies. As strength falls, the amplitude-1 effects drop
     * out first, which is the intended ordering: "severe" loses its worst component before the
     * mild one loses its only component.
     */
    private static void scaled(Player player, MobEffect effect, double strength, int ticks, int amplifier) {
        if (!SymptomScaling.applies(strength, amplifier)) return;
        add(player, effect, ticks, amplifier);
    }

    /**
     * Overhydration/water intoxication consequences.
     *
     * <p>Separate from dehydration tiers: too much water is dilution/overload, not "more hydrated".
     * Triggers when body is already full and player keeps drinking, or on aggressive drinking
     * (large gut backlog) that creates dilution/overload.
     */
    private static void expressOverhydration(com.haephestus.immersiveHealth.capabilities.Thirst thirst, Player player) {
        double ladder = IHConfig.SYMPTOM_STRENGTH.get();
        double nauseaStrength = SymptomScaling.nausea(ladder, IHConfig.CONFUSION_STRENGTH.get());
        if (ladder <= 0.0) return;

        var signals = thirst.signals();
        double overload = Math.max(0.0, signals.overload());
        double dilution = Math.max(0.0, 1.0 - signals.osmolality()); // 0 at normal, grows when dilute
        double severity = Math.max(overload * 1.5, dilution * 2.5);

        boolean bodyFull = signals.totalFraction() >= 0.98;
        boolean aggressiveDrinking = thirst.getGutWater() >= 6.0; // ~1.4 sips queued in gut
        if (!(bodyFull || aggressiveDrinking)) return;
        if (severity < 0.35) return;

        // Mild: nausea/discomfort.
        nausea(player, nauseaStrength, 80, 0);
        if (severity >= 0.75) {
            scaled(player, MobEffects.MOVEMENT_SLOWDOWN, ladder, 80, 0);
            scaled(player, MobEffects.WEAKNESS, ladder, 80, 0);
        }
        if (severity >= 1.20) {
            scaled(player, MobEffects.BLINDNESS, ladder, 60, 0);
        }
    }

    /**
     * Queasiness, gated on the separate nausea slider so it can be turned down on its own.
     *
     * <p>{@code minecraft:nausea} and {@code minecraft:confusion} are the same effect under these
     * mappings, so there is no "confusion but not nausea" configuration to express. What this
     * actually buys is turning the queasiness off while keeping the dizziness and weakness — the
     * two effects that tell the player to go find water.
     */
    private static void nausea(Player player, double strength, int ticks, int amplifier) {
        scaled(player, MobEffects.CONFUSION, strength, ticks, amplifier);
    }

    /** Re-applied with ambient=false so the effect stays visible on the player's effect list. */
    private static void add(Player player, MobEffect effect, int ticks, int amplifier) {
        player.addEffect(new MobEffectInstance(effect, ticks, amplifier, false, false));
    }

    /**
     * DRINKING: anything on the configured drink list is handled here.
     *
     * <p>Previously this was a hard-coded check for "a {@link PotionItem} whose potion is
     * {@link Potions#WATER}", which meant exactly one item could ever restore hydration and no
     * item could carry nutrients or a charge count. Now the list in
     * {@code IHConfig.drinkItems} decides what is a drink, and an item not on it is left entirely
     * to vanilla — the mod does not hijack unrelated consumables.
     *
     * <p>We use LivingEntityUseItemEvent.Finish so it fires once, when the drink animation
     * completes, on the server.
     */
    @SubscribeEvent
    public static void onFinishDrinking(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (player.level().isClientSide) return;

        ItemStack stack = event.getItem();
        // IH mod bottles handle their own consumption/result to avoid event/item result conflicts.
        if (stack.getItem() instanceof com.haephestus.immersiveHealth.content.instinct.PurifiedWaterBottleItem
                || stack.getItem() instanceof com.haephestus.immersiveHealth.content.instinct.WaterBottleItem) return;
        DrinkDefinition def = DrinkEffects.forStack(stack);
        if (def == null) return; // not a configured drink; vanilla owns it

        // Containers carry a charge count on the stack, so they are handled here rather than by
        // vanilla's shrink. A container at 0 charges should never have been drinkable, but if a
        // command or a stale tag puts it in that state, refuse rather than let a player drink
        // negative water.
        if (def.isContainer() && DrinkEffects.charges(stack, def) <= 0) return;

        double purity = DrinkEffects.effectivePurity(stack, def);
        int sipMb = DrinkEffects.sipAmountMb(player, stack, def);
        if (sipMb <= 0) {
            // Body doesn't need water; don't consume.
            event.setCanceled(true);
            return;
        }

        // Volume-based sip: consume what body needs (capped by sip/available), scale legacy hydration proportionally.
        double hydrationUnits = DrinkEffects.hydrationUnitsForSip(def, sipMb);
        DrinkEffects.apply(player, def, IHConfig.DIRTY_WATER_SICKNESS_CHANCE.get(), purity, hydrationUnits);

        if (purity < 1.0) {
            DiseaseEvents.exposeContaminatedDrink(player, 1.0, 1.0 - purity);
        }

        boolean consumed = DrinkEffects.consumeMb(stack, def, player, sipMb);
        if (def.isContainer() && DrinkEffects.isImmersiveGearBottleStack(stack)) {
            event.setResultStack(stack);
        } else if (consumed && def.isContainer()) {
            ItemStack replacement = replacementFor(def);
            if (!replacement.isEmpty()) {
                event.setResultStack(replacement);
            }
        }
    }

    private static ItemStack replacementFor(DrinkDefinition def) {
        if (def.emptiesInto == null || def.emptiesInto.isBlank()) return ItemStack.EMPTY;
        net.minecraft.resources.ResourceLocation next = new net.minecraft.resources.ResourceLocation(def.emptiesInto);
        net.minecraft.world.item.Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(next);
        if (item == null || item == net.minecraft.world.item.Items.AIR) return ItemStack.EMPTY;
        return new ItemStack(item);
    }

    /**
     * DRINK FROM OPEN WATER: sneak + right-click while looking at a water source
     * takes a sip. We handle both the "clicked item" and "clicked block" cases so
     * it works whether or not there's a solid block behind the water. A fluid-aware
     * ray trace confirms you're actually aimed at water.
     */
    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (tryDrinkFromWater(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (tryDrinkFromWater(event.getEntity())) {
            event.setCanceled(true); // we drank; don't also run the block interaction
        }
    }

    private static boolean tryDrinkFromWater(Player player) {
        if (player.level().isClientSide) return false;
        if (!player.isCrouching()) return false; // sneak + right-click = deliberate drink

        // Ray trace INCLUDING fluids so we can actually hit a water surface.
        HitResult hit = player.pick(4.5D, 0f, true);
        if (hit.getType() != HitResult.Type.BLOCK) return false;
        BlockHitResult blockHit = (BlockHitResult) hit;
        if (!player.level().getFluidState(blockHit.getBlockPos()).is(FluidTags.WATER)) return false;

        var thirstOpt = player.getCapability(ThirstProvider.THIRST).resolve();
        if (thirstOpt.isEmpty()) return false;
        var thirst = thirstOpt.get();
        // A body at or above nominal has nothing to gain from a sip. The compartment model has no
        // separate fast pool to leave unsatisfied, so total body water is the whole test.
        if (thirst.getHydrationFraction() >= 1.0) return false;

        Hydration.drink(thirst, IHConfig.OPEN_WATER_HYDRATION.get());
        player.swing(InteractionHand.MAIN_HAND);

        if (player.getRandom().nextFloat() < IHConfig.OPEN_WATER_SICKNESS_CHANCE.get()) {
            // Shared with the item-drink path so one slider governs queasiness everywhere.
            DrinkEffects.applyIllness(player);
        }
        // Offered to the disease model whether or not the queasiness fired: raw water is fully
        // contaminated, and the disease's own seed chance decides if it takes hold.
        DiseaseEvents.exposeContaminatedDrink(player, 1.0, 1.0);
        return true;
    }
}
