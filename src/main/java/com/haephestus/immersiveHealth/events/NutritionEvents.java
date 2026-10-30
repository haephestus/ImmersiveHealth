package com.haephestus.immersiveHealth.events;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.InjuryProvider;
import com.haephestus.immersiveHealth.capabilities.Nutrition;
import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.MicronutrientProvider;
import com.haephestus.immersiveHealth.capabilities.Micronutrients.Micronutrient;
import com.haephestus.immersiveHealth.capabilities.NutritionProvider;
import com.haephestus.immersiveHealth.capabilities.BodyComposition;
import com.haephestus.immersiveHealth.capabilities.BodyCompositionProvider;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.nutrition.NutritionValues;
import com.haephestus.immersiveHealth.sim.TissueRepair;
import com.haephestus.immersiveHealth.sim.Digestion;

import com.haephestus.immersiveHealth.content.DrinkEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.events.BodyMirror;
import com.haephestus.immersiveHealth.sim.BodyDamage;
import com.haephestus.immersiveHealth.sim.BoneHealing;
import com.haephestus.immersiveHealth.sim.DamageProfile;
import com.haephestus.immersiveHealth.sim.Starvation;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

/**
 * Nutrition: the macronutrient pools drain, food refills them, and protein buys tissue
 * repair over time.
 *
 * <p><b>Intake is event-driven.</b> Meals are credited by {@link #onFinishEating} — one
 * {@link LivingEntityUseItemEvent.Finish} per completed eat, with the item that was
 * consumed — mirroring how {@code ThirstEvents} credits drinks. The tick below only
 * drains: pools, micronutrients, composition deficit, starvation, healing.
 *
 * <p><b>No item heals — see D-007.</b> {@link LivingHealEvent} is cancelled flat. That
 * covers natural regeneration and food healing in one place because
 * {@code LivingEntity.heal(float)} is the single funnel for both in Forge 1.20.1-47.3.0.
 * The repair path below writes region health <em>directly</em> and never calls
 * {@code heal}, so it does not cancel itself.
 *
 * <p><b>Healing is gated on protein, and time-based, not instant.</b> A damaged region
 * recovers at a fixed slow rate as long as protein is available; the protein is spent,
 * not merely checked. This is the whole mechanism that replaces every instant-heal item
 * in the game. The arithmetic is {@link TissueRepair}, not this class — see its comment
 * for why.
 *
 * <p><b>Fractures are deliberately NOT healed here.</b> Fracture healing is its own
 * feature with its own real-world-shaped curve; a flat protein-gated tick would make a
 * compound fracture heal as fast as a paper cut. A fractured region stays fractured and
 * contributes nothing to the aggregate until that feature lands.
 *
 * <p><b>D-008 — no starvation death spiral.</b> A player at zero health can always eat
 * to restore protein, and eating is never blocked here. The gate slows recovery, it does
 * not make it unreachable.
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealth.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class NutritionEvents {

    /**
     * D-007: nothing heals through vanilla. Cancelled flat, for both natural
     * regeneration and food, and including any third-party mod that funnels into
     * {@code LivingEntity.heal}.
     */
    @SubscribeEvent
    public static void onLivingHeal(LivingHealEvent event) {
        if (!IHConfig.ENABLE_NUTRITION.get()) return;
        if (!(event.getEntity() instanceof Player)) return;
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Player player = event.player;
        if (player.level().isClientSide) return;
        if (!IHConfig.ENABLE_NUTRITION.get()) return;

        // A dead player's body is finished. The lethal path has already killed them, and the
        // respawn hands back a fresh body (CapabilityEvents#onPlayerClone). Ticking metabolism —
        // and especially the healing pass — on the corpse re-syncs the vanilla mirror and
        // resurrects a player who was just killed: the chest heal of 0.05 per pass drives
        // health back above zero, the next hit zeroes the chest again, and a destroyed vital
        // region becomes an endless hit/heal death loop instead of one death and a respawn.
        if (player.isDeadOrDying()) return;

        Nutrition nutrition = player.getCapability(NutritionProvider.NUTRITION).orElse(null);
        if (nutrition == null) return;

        // Snapshot the fat reserve before the tick's drain; the deficit check later in the tick
        // compares the two (the surplus half lives in creditMeal, credited only by meals). A fasting
        // tick nets negative (adipose spent), a full reserve that keeps receiving food overflows
        // into adipose through creditMeal instead. See D-065.
        double fatBeforeTick = nutrition.getFat();


        // Read per tick rather than cached, so a TOML edit takes effect immediately.
        //
        // Cascading, not parallel: carbohydrate burns first, fat mobilises once glycogen is
        // gone, and muscle is catabolised only when both are exhausted. That ordering is what
        // produces the three starvation phases as a readout (sim.Starvation#phaseOf) instead
        // of three pools falling together with nothing to key effects off.
        //
        // The fuel demand deliberately EXCLUDES protein so that PROTEIN_DRAIN keeps its
        // meaning as baseline muscle turnover and the healing gate — folding it in would hand
        // out free healing to anyone who has eaten. See Nutrition#drainCascading.
        Nutrition.Cascade cascade = nutrition.drainCascading(
                IHConfig.CARBOHYDRATE_DRAIN.get() + IHConfig.FAT_DRAIN.get(),
                IHConfig.PROTEIN_DRAIN.get());

        // Roll the fibre average each tick
        nutrition.tickFibre();

        // Micronutrients are cofactors, not fuel: they have no cascade and no priority order,
        // they just run down on their own schedule. Sodium is in there too, and it is the one
        // that drains whether or not you eat any — see D-031.
        //
        // Each nutrient drains at its own configured rate, one per store, so a config edit to a
        // single nutrient cannot be misread as a different one. This used to be one positional
        // call, and a rearranged argument list silently swapped two stores' drains — which is why
        // the capability now takes one nutrient at a time (see Micronutrients#drain).
        player.getCapability(MicronutrientProvider.MICRONUTRIENTS).ifPresent(micro -> {
            micro.drain(Micronutrient.IRON, IHConfig.IRON_DRAIN.get());
            micro.drain(Micronutrient.FOLATE, IHConfig.FOLATE_DRAIN.get());
            micro.drain(Micronutrient.B12, IHConfig.B12_DRAIN.get());
            micro.drain(Micronutrient.THIAMIN, IHConfig.THIAMIN_DRAIN.get());
            micro.drain(Micronutrient.VITAMIN_C, IHConfig.VITAMIN_C_DRAIN.get());
            micro.drain(Micronutrient.VITAMIN_A, IHConfig.VITAMIN_A_DRAIN.get());
            micro.drain(Micronutrient.VITAMIN_D, IHConfig.VITAMIN_D_DRAIN.get());
            micro.drain(Micronutrient.VITAMIN_E, IHConfig.VITAMIN_E_DRAIN.get());
            micro.drain(Micronutrient.MAGNESIUM, IHConfig.MAGNESIUM_DRAIN.get());
            micro.drain(Micronutrient.POTASSIUM, IHConfig.POTASSIUM_DRAIN.get());
            micro.drain(Micronutrient.CALCIUM, IHConfig.CALCIUM_DRAIN.get());
            micro.drain(Micronutrient.PHOSPHORUS, IHConfig.PHOSPHORUS_DRAIN.get());
            micro.drain(Micronutrient.ZINC, IHConfig.ZINC_DRAIN.get());
            micro.drain(Micronutrient.IODINE, IHConfig.IODINE_DRAIN.get());
            micro.drain(Micronutrient.SODIUM, IHConfig.SODIUM_DRAIN.get());

            // Vitamin D is the one store whose source is not the food table: real UV, or
            // nothing. Credit the sunlight rate while day, open sky and no rain all hold —
            // see Micronutrients.BASE_VITAMIN_D_SUNLIGHT. Night, clouds and ceiling each
            // block the dose, and the store drains the rest of the time.
            if (sunlightReaches(player)) {
                micro.add(Micronutrient.VITAMIN_D, IHConfig.VITAMIN_D_SUNLIGHT.get());
            }
        });

        // The deficit half of body composition: fat the reserve lost over this tick came off the
        // body's adipose, unless the tick was net positive (a meal landed — credited by
        // onFinishEating on the completion tick, not here, so "food refilled the reserve" reads as
        // fatBeforeTick == fatAfterTick on the following one). This is the mirror of the intake
        // surplus in creditMeal — together they are the only two things that move composition,
        // so a body eating at maintenance does not drift. See D-065.
        double fatConsumed = fatBeforeTick - nutrition.getFat();
        if (fatConsumed > 0) {
            player.getCapability(BodyCompositionProvider.BODY_COMPOSITION).ifPresent(composition ->
                    composition.loseAdiposeFromKcal(fatConsumed * BodyComposition.KCAL_PER_GRAM_FAT));
        }

        // Atrophy accumulates only while muscle is being burned for fuel, and death is a
        // consequence of that accumulation rather than a timer. Zero below the threshold, so a
        // hungry player is never in danger.
        double starvationDamage = Starvation.tick(
                nutrition, cascade,
                IHConfig.ATROPHY_RECOVERY_PER_TICK.get(),
                IHConfig.LETHAL_DAMAGE_PER_TICK.get());
        applyStarvationDamage(player, (float) starvationDamage);

        if (player.tickCount % IHConfig.HEAL_INTERVAL_TICKS.get() == 0) {
            healRegions(player, nutrition);
        }
    }

    /**
     * True while real UV reaches the player: daytime, no rain, and open sky overhead. Night,
     * clouds and being indoors are the three blockers. The rain check is the honest one —
     * overcast drizzle delivers almost no D even at noon — and {@code canSeeSky} handles
     * caves, houses and overhangs in one call.
     */
    private static boolean sunlightReaches(Player player) {
        Level level = player.level();
        return level.isDay() && !level.isRaining() && level.canSeeSky(player.blockPosition());
    }

    /**
     * EATING: attribute nutrition intake to the item whose eating animation just completed.
     *
     * <p>This is the load-bearing fix for how meals used to be attributed: intake was detected
     * by a vanilla hunger-cursor increase ({@code FoodData.foodLevel} rising between ticks) and
     * the meal was identified as <em>whatever is in the main hand on that tick</em>. But
     * {@code Item#finishUsingItem} shrinks the stack <em>before</em> the END tick fires, so a
     * meal eaten as the last unit in hand — every single FD serving, bowl stew and feast item —
     * was attributed to {@code Items.AIR}, whose lookup is void, and silently credited
     * nothing. Eating from the offhand was likewise invisible to the cursor.
     *
     * <p>{@link LivingEntityUseItemEvent.Finish} fires from {@code LivingEntity#completeUsingItem}
     * with the item being consumed regardless of hand or remaining count — the same hook the
     * drink path already trusted. One meal, one event, correct item: no cursor to lag, and no
     * attribution-by-guessing.
     *
     * <p>Non-food use-completions (bow draw, ender pearl, shield) never enter the lookup: the
     * vanilla {@code Item#getFoodProperties} gate keeps them out, so the derived-row cache is
     * not polluted with non-food items. Configured drinks are skipped because the hydration
     * path already credits them — a drink that fed both paths would turn one sip into two
     * meals.
     */
    @SubscribeEvent
    public static void onFinishEating(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (player.level().isClientSide) return;
        if (!IHConfig.ENABLE_NUTRITION.get()) return;
        if (player.isDeadOrDying()) return;

        ItemStack stack = event.getItem();
        if (stack.getItem().getFoodProperties() == null) return; // not food; vanilla owns it
        if (DrinkEffects.forStack(stack) != null) return;        // configured drinks: hydration path

        creditMeal(player, stack.getItem());
    }

    /**
     * Credits one meal's macros and micronutrients to the eater.
     *
     * <p>Macros pass through {@link Digestion#absorb} (the D-063 absorption gate, applied in
     * one place so the drink path cannot diverge), and energy past what the pools can hold
     * becomes body fat (D-065). The table or a derived row carries each NaN column as
     * nothing.
     */
    private static void creditMeal(Player player, Item item) {
        Nutrition nutrition = player.getCapability(NutritionProvider.NUTRITION).orElse(null);
        if (nutrition == null) return;

        NutritionValues.Values v = NutritionValues.lookup(item);
        Micronutrients micros = player.getCapability(MicronutrientProvider.MICRONUTRIENTS)
                .orElse(null);
        // Credit a food whenever it models anything — macros, or a fibre estimate. The old
        // macros-only gate dropped a table-less food (macros NaN, fibre estimated from its
        // tag, D-032) before addNutrition could see it. addNutrition credits each NaN column
        // as nothing, so widening the gate cannot invent a macronutrient.
        if (v.protein() > 0 || v.carbohydrate() > 0 || v.fat() > 0 || v.modelsFiber()) {
            double surplusKcal = Digestion.absorb(nutrition, micros, v.protein(),
                    v.carbohydrate(), v.fat(), v.fiberGrams(),
                    IHConfig.MACRO_ABSORPTION_DRAG.get());
            if (surplusKcal > 0) {
                player.getCapability(BodyCompositionProvider.BODY_COMPOSITION).ifPresent(composition ->
                        composition.gainAdiposeFromKcal(surplusKcal));
            }
        }
        addMicronutrients(micros, v);
    }

    /**
     * Credits the micronutrients in a food, skipping any the table does not model.
     *
     * <p>The skip is the point. {@link NutritionValues.Values#NOT_MODELLED} means "we have no
     * data for this food", and crediting it as 0 would both drain a real store by writing
     * nothing to it while claiming the food is a source, and — worse — make an incomplete
     * table indistinguishable from a balanced diet. Every food here is either modelled or
     * silently absent, and the absence is the honest state.
     *
     * <p>Separate from the macronutrient branch above because a food can be worth eating for
     * vitamins while being nutritionally empty (SPIDER_EYE), or vice versa.
     *
     * <p>Deliberately <b>not</b> scaled by D-063's uptake factor, which is why the micronutrient
     * store is passed in rather than looked up again here: a body short of a vitamin has to be
     * able to fix that by eating it, and scaling the credit by the deficiency would make the
     * shortfall self-sealing. The capability may be absent (a body not yet attached), in which
     * case there is nothing to credit and the meal's macros were taken at full value.
     */
    private static void addMicronutrients(@Nullable Micronutrients micro, NutritionValues.Values v) {
        if (micro == null) return;
        if (!v.modelsIron() && !v.modelsFolate() && !v.modelsB12() && !v.modelsThiamin()
                && !v.modelsVitaminC() && !v.modelsVitaminA()
                && !v.modelsVitaminD() && !v.modelsVitaminE()
                && !v.modelsMagnesium() && !v.modelsPotassium() && !v.modelsCalcium()
                && !v.modelsPhosphorus() && !v.modelsZinc() && !v.modelsIodine()
                && !v.modelsSodium()) return;

        if (v.modelsIron()) micro.add(Micronutrient.IRON, v.iron());
        if (v.modelsFolate()) micro.add(Micronutrient.FOLATE, v.folate());
        if (v.modelsB12()) micro.add(Micronutrient.B12, v.b12());
        if (v.modelsThiamin()) micro.add(Micronutrient.THIAMIN, v.thiamin());
        if (v.modelsVitaminC()) micro.add(Micronutrient.VITAMIN_C, v.vitaminC());
        if (v.modelsVitaminA()) micro.add(Micronutrient.VITAMIN_A, v.vitaminA());
        if (v.modelsVitaminD()) micro.add(Micronutrient.VITAMIN_D, v.vitaminD());
        if (v.modelsVitaminE()) micro.add(Micronutrient.VITAMIN_E, v.vitaminE());
        if (v.modelsMagnesium()) micro.add(Micronutrient.MAGNESIUM, v.magnesium());
        if (v.modelsPotassium()) micro.add(Micronutrient.POTASSIUM, v.potassium());
        if (v.modelsCalcium()) micro.add(Micronutrient.CALCIUM, v.calcium());
        if (v.modelsPhosphorus()) micro.add(Micronutrient.PHOSPHORUS, v.phosphorus());
        if (v.modelsZinc()) micro.add(Micronutrient.ZINC, v.zinc());
        if (v.modelsIodine()) micro.add(Micronutrient.IODINE, v.iodine());
        // Grams, via the table's own milligram->gram conversion; the store is metric-grams
        // (D-031) and this is the one place the published mg column enters it.
        if (v.modelsSodium()) micro.add(Micronutrient.SODIUM, v.sodiumGrams());
    }

    /**
     * Spend protein to repair damaged, unfractured regions, then mirror the result.
     *
     * <p>The repair itself is {@link TissueRepair#healPass}. It <em>returns</em> what it
     * healed rather than reporting it through a field, so this method cannot skip the
     * mirror by accident: there is no loop here whose early return could strand the
     * sync. When protein runs dry mid-pass — which it does routinely, that is the whole
     * mechanic — the regions are still mutated and this still has to run.
     *
     * <p>Fractures are repaired by a <em>separate</em> pass,
     * {@link BoneHealing#healPass}, run after this one, from a different store: soft tissue runs
     * on protein, bone on calcium and vitamin D. They are separate passes because a body can be
     * short of one and not the other — a fracture can sit unfilled beside a well-fed,
     * fully-healed-elsewhere body — and because the two write the body at different moments:
     * tissue moves health every pass, a fracture only reports when a bone unites. Both returns
     * are accumulated so one mirror sync covers whichever of them changed something.
     *
     * <p>There is deliberately <b>no protein early-return</b>, even though there was one before:
     * it short-circuited the whole pass, and a player with no protein left but plenty of
     * calcium in the sun would never mend a bone. Each pass turns "nothing to spend" into
     * "nothing done" for itself.
     */
    private static void healRegions(Player player, Nutrition nutrition) {
        Injury injury = player.getCapability(InjuryProvider.INJURY).orElse(null);
        if (injury == null) return;
        if (!IHConfig.ENABLE_INJURIES.get()) return;

        // A body with a vital region at zero is dead (Injury#isDead). Repairing it here would
        // re-sync the mirror above zero and resurrect it — the failure the isDeadOrDying gate on
        // the tick guards against, stated in the model's own terms rather than vanilla health's.
        // The gate is the first line; this is the model's own authority reaching the repair path.
        if (injury.isDead()) return;

        float healed = TissueRepair.healPass(
                injury, nutrition,
                IHConfig.HEAL_HP_PER_PASS.get(),
                IHConfig.PROTEIN_PER_HP.get());

        Micronutrients nutrients = player.getCapability(MicronutrientProvider.MICRONUTRIENTS)
                .orElse(null);
        if (nutrients != null) {
            healed += BoneHealing.healPass(
                    injury, nutrients,
                    IHConfig.FRACTURE_PROGRESS_PER_PASS.get(),
                    IHConfig.FRACTURE_CALCIUM_PER_PROGRESS.get(),
                    IHConfig.FRACTURE_VITAMIN_D_PER_PROGRESS.get());
        }

        if (healed > 0f) {
            BodyMirror.syncAggregate(player, injury);
        }
    }

    /**
     * Applies systemic starvation damage to every region, or hands the kill back to vanilla.
     *
     * <p>Every region, not one: wasting is a whole-body process and landing it on a single
     * region made the constant mean something different depending on which region was
     * picked — see the note on {@link Starvation#LETHAL_DAMAGE_PER_TICK}.
     *
     * <p>{@link DamageProfile#NONE} — no wound — which is the same classification
     * {@code DamageSourceClassifier} already gives starvation. That is what makes the damage
     * repairable by {@code TissueRepair} while any protein remains, and therefore
     * unrepairable exactly when protein is the thing being burned. D-008 holds: a starving
     * player who has food can always eat their way out, and a player who is dying of
     * starvation has none left.
     *
     * <p>Lethal damage is handed to vanilla rather than simulated, so the death sequence,
     * drops and message are the real ones (the same reasoning as {@code DamageEvents}).
     */
    private static void applyStarvationDamage(Player player, float amount) {
        if (amount <= 0f) return;
        Injury injury = player.getCapability(InjuryProvider.INJURY).orElse(null);
        if (injury == null) return;

        for (BodyRegion region : BodyRegion.values()) {
            BodyDamage.apply(injury, region, amount, DamageProfile.NONE);
        }
        BodyMirror.syncAggregate(player, injury);

        // Injury#isDead is the authority: a vital region at zero is fatal however it got there,
        // not only when this pass is the one that emptied it.
        if (injury.isDead()) {
            // The amount comes from the body, not from player.getHealth(): the mirror is a
            // presentation of the aggregate, and reading it back would make vanilla health an
            // input to the decision (D-001). syncAggregate above pinned health to the aggregate,
            // so one past the aggregate is always fatal.
            player.hurt(player.damageSources().starve(), injury.getAggregateHealth() + 1f);
        }
    }
}
