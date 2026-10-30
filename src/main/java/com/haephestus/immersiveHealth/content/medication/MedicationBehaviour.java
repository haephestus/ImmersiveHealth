package com.haephestus.immersiveHealth.content.medication;

import java.util.List;

import com.haephestus.immersiveHealth.content.DiseaseFramework;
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

        boolean responded = deliverable && deliver(player, medication);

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

        Component name = stack.getHoverName();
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
    private static void give(Player player, ItemStack empty) {
        if (empty != null && !player.getInventory().add(empty)) {
            player.drop(empty, false);
        }
    }

    /**
     * The container a spent item leaves behind, keyed by form — the drain model's one mapping.
     *
     * <p>Solid forms ({@code TABLET}, {@code CAPSULE}, {@code POWDER}) leave nothing: they are
     * consumed outright. Every liquid container leaves its empty counterpart: the high-dose
     * syringe (clean or contaminated, syringe or high-dose form), the injection bottle, the
     * oral liquid bottle, and — for the refillable bottles — the empty medicine bottle they
     * are refilled at. A {@code null} return means "no container", the only
     * form-dependent "vanishes entirely" answer, so a tablet never spawns phantom glass.
     */
    private static ItemStack emptyVariant(Form form) {
        return switch (form) {
            case SYRINGE, HIGH_DOSE_INJECTION -> new ItemStack(ModItems.EMPTYHIGHDOSESYRINGE.get());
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
        return DiseaseFramework.treat(player, type.treatmentClass());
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
