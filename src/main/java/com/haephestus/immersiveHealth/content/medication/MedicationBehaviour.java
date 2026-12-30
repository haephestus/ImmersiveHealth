package com.haephestus.immersiveHealth.content.medication;

import java.util.List;

import com.haephestus.immersiveHealth.capabilities.MicronutrientProvider;
import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.Micronutrients.Micronutrient;
import com.haephestus.immersiveHealth.content.DiseaseFramework;
import com.haephestus.immersiveHealth.capabilities.AilmentsProvider;
import com.haephestus.immersiveHealth.sim.disease.Condition;
import com.haephestus.immersiveHealth.content.ModItems;
import com.haephestus.immersiveHealth.sim.disease.TreatmentClass;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The behaviour shared by every per-substance medication item.
 *
 * <p>{@link MedicationItem} and {@link GeoMedicationItem} cannot share a superclass —
 * one extends {@code Item}, the other {@code IHGeoItem} — and an interface {@code default}
 * method cannot override {@code Item}'s concrete {@code use}/{@code appendHoverText}. So the
 * rule lives here as static helpers and both classes are thin delegators, rather than the
 * same body copied twice.
 */
final class MedicationBehaviour {

    private MedicationBehaviour() {
    }

    /**
     * Consume one dose and deliver it to the disease model.
     *
     * <p><b>A dose must be spent to act.</b> Single-dose forms (syringes, injections, oral
     * liquids) are applied and consumed here. Refillable containers ({@code BOTTLE},
     * {@code TUB}, {@code TUBE}) are not consumed: they spend doses of their own through
     * {@link ContainerDoses} instead. The one subtle point is what an <i>absent</i> dose tag
     * means — a medication bottle is created full (shipped, creative-given, recipe output),
     * so {@link ContainerDoses#readOrFull} treats an absent tag as the full count, and an
     * explicitly-drained container reads 0 and acts on nothing. That is what keeps a bottle
     * from being an unlimited cure while still working fresh from the shelf: each use
     * delivers one full-strength treatment and burns one dose, and at zero it turns into a
     * bottle worth refilling.
     *
     * <p>A generic-container medication (a {@code null} type) has no pharmacology — it
     * delivers nothing and never touches a dose count, for both of the same reasons it did
     * not before.
     *
     * <p>The treatment is looked up from {@link MedicationType#treatmentClass()} and handed to
     * {@code DiseaseEngine.treat}, which enforces the class-gate: a substance only touches
     * conditions whose disease lists its class, so an antibiotic given for influenza is a no-op
     * rather than a wrong cure.
     */
    static InteractionResultHolder<ItemStack> use(Medication medication, Level level,
                                                  Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        Form form = medication.form();
        if (level.isClientSide) {
            // The client shows the swing and waits for the server's answer; only the server
            // mutates the capability.
            return InteractionResultHolder.sidedSuccess(stack, true);
        }

        boolean deliverable = medication.type() != null;
        if (form.isRefillable() && deliverable
                && ContainerDoses.readOrFull(stack, ContainerDoses.MEDICATION_CAPACITY) <= 0) {
            // A drained container: nothing to spend, nothing to spend it on.
            player.displayClientMessage(Component.translatable("medication.empty", stack.getHoverName())
                    .withStyle(ChatFormatting.RED), false);
            return InteractionResultHolder.fail(stack);
        }

        boolean oral = form == Form.TABLET || form == Form.CAPSULE || form == Form.POWDER || form == Form.ORAL_LIQUID;
        if (oral && deliverable && oralBlockedBySeverity(player)) {
            player.displayClientMessage(Component.translatable("medication.too_severe_oral", stack.getHoverName())
                    .withStyle(ChatFormatting.RED), false);
            return InteractionResultHolder.fail(stack);
        }

        boolean responded = deliverable && deliver(player, medication);
        Component name = stack.getHoverName().copy(); // capture before shrink (empty stack renders as Air)

        if (form.isRefillable()) {
            if (deliverable) {
                int left = ContainerDoses.decrementOrFull(stack, ContainerDoses.MEDICATION_CAPACITY);
                player.displayClientMessage(Component.translatable("medication.doses_left", left)
                        .withStyle(ChatFormatting.AQUA), false);
                if (left <= 0) {
                    stack.shrink(1);
                    give(player, emptyVariant(form));
                }
            }
        } else {
            stack.shrink(1);
            give(player, emptyVariant(form));
        }

        player.displayClientMessage(
                responded
                        ? Component.translatable("medication.treated", name).withStyle(ChatFormatting.GREEN)
                        : Component.translatable("medication.taken", name).withStyle(ChatFormatting.GOLD),
                false);
        return InteractionResultHolder.success(stack);
    }

    /**
     * Places the spent container in the stack's owner's inventory, dropping it when full.
     * {@code null} (a non-container form — a tablet, a powder) is a no-op: nothing is left over.
     */
    private static boolean oralBlockedBySeverity(Player player) {
        return player.getCapability(AilmentsProvider.AILMENTS)
                .map(a -> {
                    for (Condition c : a.state().conditions()) {
                        if (c.severity() >= c.disease().oralBlockedSeverity()) return true;
                    }
                    return false;
                }).orElse(false);
    }

    private static void give(Player player, ItemStack empty) {
        if (empty != null && !player.getInventory().add(empty)) {
            player.drop(empty, false);
        }
    }

    /**
     * The container a spent item leaves behind, keyed by form — the drain model's one mapping.
     *
     * <p>Solid forms ({@code TABLET}, {@code CAPSULE}, {@code POWDER}) leave nothing: they are
     * consumed outright. Every liquid container leaves its spent counterpart: syringes and
     * high-dose injections leave a contaminated syringe (a dirty sharp, sterilized back into
     * an empty high-dose syringe by smelting), injection bottles leave the empty injection
     * bottle, oral liquids leave the empty oral-liquid bottle, and refillable
     * bottles/tubs/tubes leave their empty containers. A {@code null} return means "no
     * container", so a tablet never spawns phantom glass.
     */
    private static ItemStack emptyVariant(Form form) {
        return switch (form) {
            case SYRINGE, HIGH_DOSE_INJECTION -> new ItemStack(ModItems.CONTAMINATEDSYRINGES.get());
            case INJECTION -> new ItemStack(ModItems.EMPTYINJECTIONBOTTLE.get());
            case ORAL_LIQUID -> new ItemStack(ModItems.EMPTYORALLIQUIDBOTTLE.get());
            case BOTTLE -> new ItemStack(ModItems.EMPTYMEDICINEBOTTLE.get());
            case TUB, TUBE -> new ItemStack(ModItems.EMPTYTUBE.get());
            default -> null;
        };
    }

    /**
     * Hands one full-strength treatment of the substance's class to the disease engine.
     *
     * <p>An ANTIDOTE dose is routed through {@code DiseaseFramework.cureZombification}
     * instead of the bare engine treat, because that cure has a second half the engine cannot
     * see: the Core-side infection clock the packet migration lives on. A bare treat would
     * clear the physique and leave Core counting toward the transformation anyway — the exact
     * "I took the cure and turned that night" horror the cure exists to prevent.
     *
     * @return true if any active condition responded to it
     */
    private static boolean deliver(Player player, Medication medication) {
        MedicationType type = medication.type();
        if (type == null) {
            return false;
        }
        TreatmentClass kind = type.treatmentClass();
        if (kind == TreatmentClass.ANTIDOTE) {
            return DiseaseFramework.cureZombification(player);
        }
        boolean treated = DiseaseFramework.treat(player, kind);

        // Supplements are the nutritional half of the medicine cabinet: they bank into
        // the micronutrient stores the way a meal does. The disease engine's NUTRITIONAL
        // arm only clears stored deficiency conditions — and a no-op is the honest answer
        // when there is none — so without this credit a multivitamin would "work" while
        // the store it tops up stayed empty. Note the credit is silent: the message stays
        // "taken" unless a condition actually responded, same wording rule as every drug.
        if (type.isSupplement()) {
            player.getCapability(MicronutrientProvider.MICRONUTRIENTS).ifPresent(m -> credit(m, type));
        }

        return treated;
    }

    /**
     * Banks one dose of a supplement into the micronutrient stores, one dose being one
     * day's RDA — which is exactly one full store, since every store here is RDA-sized and
     * drains to empty across the ~3 in-game days of {@code 72000} ticks. So a dose of any
     * single-nutrient supplement refills its store from empty, and a compound tops up all
     * of its modeled constituents at once.
     *
     * <p>The table is a switch rather than fields on {@link MedicationType} because the
     * amounts are sim-layer data (microgram-scale B12, gram-scale sodium) that don't belong
     * in a display/content enum — the same reason {@code NutritionValues} is its own table
     * rather than a per-item field.
     *
     * <p>Nutrients with no modeled store are simply absent from the table, following the
     * food-table rule that an unmodeled column credits nothing rather than zero: a
     * riboflavin tablet is a truthful "no store touched" rather than a fiction.
     */
    private static void credit(Micronutrients micros, MedicationType type) {
        switch (type) {
            case VITAMIN_A -> micros.add(Micronutrient.VITAMIN_A, 0.9);
            case VITAMIN_B1 -> micros.add(Micronutrient.THIAMIN, 1.2);
            case VITAMIN_B9 -> micros.add(Micronutrient.FOLATE, 0.4);
            case VITAMIN_B12 -> micros.add(Micronutrient.B12, 0.0024);
            case VITAMIN_C -> micros.add(Micronutrient.VITAMIN_C, 90.0);
            case VITAMIN_D -> micros.add(Micronutrient.VITAMIN_D, 0.015);
            case VITAMIN_E -> micros.add(Micronutrient.VITAMIN_E, 15.0);

            case CALCIUM -> micros.add(Micronutrient.CALCIUM, 1000.0);
            case IRON -> micros.add(Micronutrient.IRON, 18.0);
            case MAGNESIUM -> micros.add(Micronutrient.MAGNESIUM, 400.0);
            case ZINC -> micros.add(Micronutrient.ZINC, 11.0);
            case POTASSIUM -> micros.add(Micronutrient.POTASSIUM, 3400.0);
            case PHOSPHORUS -> micros.add(Micronutrient.PHOSPHORUS, 700.0);
            case IODINE -> micros.add(Micronutrient.IODINE, 0.15);

            case MULTIVITAMIN -> {
                micros.add(Micronutrient.VITAMIN_A, 0.9);
                micros.add(Micronutrient.THIAMIN, 1.2);
                micros.add(Micronutrient.FOLATE, 0.4);
                micros.add(Micronutrient.B12, 0.0024);
                micros.add(Micronutrient.VITAMIN_C, 90.0);
                micros.add(Micronutrient.VITAMIN_D, 0.015);
                micros.add(Micronutrient.VITAMIN_E, 15.0);
            }
            case MULTIMINERAL -> {
                micros.add(Micronutrient.IRON, 18.0);
                micros.add(Micronutrient.MAGNESIUM, 400.0);
                micros.add(Micronutrient.POTASSIUM, 3400.0);
                micros.add(Micronutrient.CALCIUM, 1000.0);
                micros.add(Micronutrient.PHOSPHORUS, 700.0);
                micros.add(Micronutrient.ZINC, 11.0);
                micros.add(Micronutrient.IODINE, 0.15);
            }
            case MULTIVITAMIN_MINERAL, BONE_HEALTH -> {
                micros.add(Micronutrient.VITAMIN_A, 0.9);
                micros.add(Micronutrient.THIAMIN, 1.2);
                micros.add(Micronutrient.FOLATE, 0.4);
                micros.add(Micronutrient.B12, 0.0024);
                micros.add(Micronutrient.VITAMIN_C, 90.0);
                micros.add(Micronutrient.VITAMIN_D, 0.015);
                micros.add(Micronutrient.VITAMIN_E, 15.0);
                micros.add(Micronutrient.IRON, 18.0);
                micros.add(Micronutrient.MAGNESIUM, 400.0);
                micros.add(Micronutrient.POTASSIUM, 3400.0);
                micros.add(Micronutrient.CALCIUM, 1000.0);
                micros.add(Micronutrient.PHOSPHORUS, 700.0);
                micros.add(Micronutrient.ZINC, 11.0);
                micros.add(Micronutrient.IODINE, 0.15);
            }
            // The modeled B vitamins only — B2, B3, B5, B6, B7 have no stores.
            case B_COMPLEX -> {
                micros.add(Micronutrient.THIAMIN, 1.2);
                micros.add(Micronutrient.FOLATE, 0.4);
                micros.add(Micronutrient.B12, 0.0024);
            }
            // C, E, Se, Zn per the label; selenium has no store.
            case ANTIOXIDANT_COMPLEX -> {
                micros.add(Micronutrient.VITAMIN_C, 90.0);
                micros.add(Micronutrient.VITAMIN_E, 15.0);
                micros.add(Micronutrient.ZINC, 11.0);
            }
            // Na, K, Mg, Ca per the label; sodium is a grams-column store.
            case ELECTROLYTE_BALANCE -> {
                micros.add(Micronutrient.SODIUM, 1.8);
                micros.add(Micronutrient.POTASSIUM, 3400.0);
                micros.add(Micronutrient.MAGNESIUM, 400.0);
                micros.add(Micronutrient.CALCIUM, 1000.0);
            }
            // C, D, Zn, Se per the label; selenium has no store.
            case IMMUNE_SUPPORT -> {
                micros.add(Micronutrient.VITAMIN_C, 90.0);
                micros.add(Micronutrient.VITAMIN_D, 0.015);
                micros.add(Micronutrient.ZINC, 11.0);
            }
            // B-Complex, Fe, Mg per the label; only the modeled Bs count.
            case ENERGY_METABOLISM -> {
                micros.add(Micronutrient.THIAMIN, 1.2);
                micros.add(Micronutrient.FOLATE, 0.4);
                micros.add(Micronutrient.B12, 0.0024);
                micros.add(Micronutrient.IRON, 18.0);
                micros.add(Micronutrient.MAGNESIUM, 400.0);
            }

            // No modeled store: B2, B3, B5, B6, B7, K, copper, selenium, chromium,
            // manganese, molybdenum, boron, silicon, vanadium. Truthful no-ops.
            case VITAMIN_B2, VITAMIN_B3, VITAMIN_B5, VITAMIN_B6, VITAMIN_B7, VITAMIN_K,
                 COPPER, SELENIUM, CHROMIUM, MANGANESE, MOLYBDENUM, BORON, SILICON, VANADIUM -> {
            }
        }
    }

    /** Substance name and physical form, plus the dose count a refillable container holds. */
    static void appendTooltip(Medication medication, ItemStack stack, List<Component> tooltip) {
        MedicationType type = medication.type();
        String line = type == null
                ? medication.form().getLabel()
                : type.getDisplayName() + " - " + medication.form().getLabel();
        tooltip.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
        if (type != null && medication.form().isRefillable()) {
            // A drained bottle and a full one look identical otherwise; the dose count is the
            // only thing a shelf inspection can go on.
            tooltip.add(Component.translatable("medication.doses_of",
                    ContainerDoses.readOrFull(stack, ContainerDoses.MEDICATION_CAPACITY),
                    ContainerDoses.MEDICATION_CAPACITY).withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
