package com.haephestus.immersiveHealth.events;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.InjuryProvider;
import com.haephestus.immersiveHealth.capabilities.Nutrition;
import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.MicronutrientProvider;
import com.haephestus.immersiveHealth.capabilities.Micronutrients.Micronutrient;
import com.haephestus.immersiveHealth.capabilities.NutritionProvider;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.nutrition.NutritionValues;
import com.haephestus.immersiveHealth.sim.NutritionSyndromes;
import com.haephestus.immersiveHealth.sim.SymptomScaling;
import com.haephestus.immersiveHealth.sim.TissueRepair;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.events.BodyMirror;
import com.haephestus.immersiveHealth.sim.BodyDamage;
import com.haephestus.immersiveHealth.sim.DamageProfile;
import com.haephestus.immersiveHealth.sim.Starvation;
import net.minecraftforge.fml.common.Mod;

/**
 * Nutrition: the macronutrient pools drain, food refills them, and protein buys tissue
 * repair over time.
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

        Nutrition nutrition = player.getCapability(NutritionProvider.NUTRITION).orElse(null);
        if (nutrition == null) return;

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

            applyMicronutrientSymptoms(player, micro);
        });

        detectIntake(player, nutrition);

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
     * Express micronutrient deficiency syndromes as effect amplitude, mirroring
     * ThirstEvents: any effect that would have lapsed this tick is renewed with a
     * fresh fixed duration, and a body that recovers simply stops being re-applied —
     * no explicit clearing needed.
     *
     * <p>Strength 0.0 skips the whole pass up front, so disabling the slider turns
     * the effects off without touching the drains or the panel rows (the same
     * promise {@code symptomStrength} makes for thirst). The {@code symptomStrength}
     * threshold rules apply unchanged — any positive strength keeps the amplifier-0
     * tier, amplifier 1 needs full strength (see {@link SymptomScaling}).
     *
     * <p>Effects are applied with particles visible: like thirst, the amber WEAKNESS
     * cloud is the honest warning that the body is failing, not flavour to suppress.
     */
    private static void applyMicronutrientSymptoms(Player player, Micronutrients micro) {
        double strength = IHConfig.MICRONUTRIENT_SYMPTOM_STRENGTH.get();
        if (strength <= 0.0) {
            return;
        }
        for (NutritionSyndromes.Syndrome syndrome : NutritionSyndromes.Syndrome.values()) {
            double severity = syndrome.severity(micro);
            if (severity <= 0.0) {
                continue;
            }
            int amplifier = syndrome.amplifier(severity);
            if (!SymptomScaling.applies(strength, amplifier)) {
                continue;
            }
            player.addEffect(new MobEffectInstance(
                    syndrome.effect(), syndrome.ticks(), amplifier, false, false, false));
        }
    }

    /**
     * Attribute nutrition intake to the item just eaten.
     *
     * <p>Vanilla raises {@code FoodData.foodLevel} on the tick eating completes, and
     * fires no event, so the cursor is that level. An increase means a meal landed;
     * the item in the active hand is the one that caused it. A decrease (starvation
     * drain) is not a meal and is ignored.
     */
    private static void detectIntake(Player player, Nutrition nutrition) {
        int foodLevel = player.getFoodData().getFoodLevel();
        int previous = nutrition.getLastFoodLevel();

        if (previous == -1) {
            // First observation for this player — record, do not credit a phantom meal.
            nutrition.setLastFoodLevel(foodLevel);
            return;
        }

        if (foodLevel > previous) {
            NutritionValues.Values v = NutritionValues.lookup(player.getMainHandItem().getItem());
            if (v.protein() > 0 || v.carbohydrate() > 0 || v.fat() > 0) {
                nutrition.addNutrition(v.protein(), v.carbohydrate(), v.fat(), v.fiberGrams());
            }
            addMicronutrients(player, v);
        }
        nutrition.setLastFoodLevel(foodLevel);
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
     */
    private static void addMicronutrients(Player player, NutritionValues.Values v) {
        if (!v.modelsIron() && !v.modelsFolate() && !v.modelsB12() && !v.modelsThiamin()
                && !v.modelsVitaminC() && !v.modelsVitaminA()
                && !v.modelsVitaminD() && !v.modelsVitaminE()
                && !v.modelsMagnesium() && !v.modelsPotassium() && !v.modelsCalcium()
                && !v.modelsPhosphorus() && !v.modelsZinc() && !v.modelsIodine()) return;

        player.getCapability(MicronutrientProvider.MICRONUTRIENTS).ifPresent(micro -> {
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
        });
    }

    /**
     * Spend protein to repair damaged, unfractured regions, then mirror the result.
     *
     * <p>The repair itself is {@link TissueRepair#healPass}. It <em>returns</em> what it
     * healed rather than reporting it through a field, so this method cannot skip the
     * mirror by accident: there is no loop here whose early return could strand the
     * sync. When protein runs dry mid-pass — which it does routinely, that is the whole
     * mechanic — the regions are still mutated and this still has to run.
     */
    private static void healRegions(Player player, Nutrition nutrition) {
        if (nutrition.getProtein() <= 0) return;

        Injury injury = player.getCapability(InjuryProvider.INJURY).orElse(null);
        if (injury == null) return;
        if (!IHConfig.ENABLE_INJURIES.get()) return;

        float healed = TissueRepair.healPass(
                injury, nutrition,
                IHConfig.HEAL_HP_PER_PASS.get(),
                IHConfig.PROTEIN_PER_HP.get());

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

        boolean lethal = false;
        for (BodyRegion region : BodyRegion.values()) {
            BodyDamage.Result result = BodyDamage.apply(injury, region, amount, DamageProfile.NONE);
            lethal |= result.isLethal();
        }
        BodyMirror.syncAggregate(player, injury);

        if (lethal) {
            // Inflate past whatever vanilla health currently reads, so it cannot survive a
            // region that has already been accounted for in the body.
            player.hurt(player.damageSources().starve(), player.getHealth() + 1f);
        }
    }
}
