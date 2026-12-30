package com.haephestus.immersiveHealth.content.instinct;

import java.util.Locale;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.InjuryProvider;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.content.DiseaseFramework;
import com.haephestus.immersiveHealth.sim.WoundCare;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The adapter shared by the five medical items: run a {@link WoundCare} operation against the
 * player's injury, report the outcome, and consume the item by the rule the outcome earns.
 *
 * <p><b>Why one helper and not five {@code use} bodies.</b> Every item here does the same
 * five things — server-only guard, capability lookup, apply, message, consume — and differs
 * only in <em>which</em> operation runs. Five copies of the boilerplate is five places for the
 * consume rule to drift, and the consume rule is the only subtle part. The items keep their
 * own class (so the registry reads normally and behaviour stays next to the item), but the
 * mechanism is here, written once.
 *
 * <p><b>The consume rule is not uniform, and that is deliberate.</b> A bandage, tourniquet or
 * splint is only spent when it actually sticks ({@code APPLIED}); fumbling it at a clean
 * region costs nothing, because you still have the item in hand. A clotting agent is consumed
 * on <em>any</em> use — the spec's "wrong wound wastes it" — because a chemical you have
 * already poured out is gone whether or not it helped. That is the one flag this takes.
 *
 * <p><b>Region targeting is interim.</b> The spec's eventual UI is a per-body-part treatment
 * menu; until that exists, each operation picks the worst region it can act on
 * ({@link WoundCare#worstBandageableRegion} and friends). When the menu lands, only the
 * function passed in changes — the mechanism does not.
 */
public final class Treatment {

    private Treatment() {}

    /**
     * @param treatment       the operation to run against the injury, returning its outcome
     * @param consumeOnAnyUse true for a consumable that is spent even when it does nothing
     *                        (the clotting agent); false for a reusable dressing or splint
     */
    public static InteractionResultHolder<ItemStack> apply(Level level, Player player,
                                                            InteractionHand hand,
                                                            Function<Injury, WoundCare.Outcome> treatment,
                                                            boolean consumeOnAnyUse) {
        return core(level, player, hand, treatment, consumeOnAnyUse);
    }

    /**
     * The same adapter, with an optional item that replaces the spent stack — what a used
     * syringe leaves behind.
     *
     * <p>{@link #apply} consumes by shrinking the held stack, which turns it into an empty
     * slot. An aftermath does not go there by vanilla mechanics: a syringe used on yourself is
     * not garbage, it is a dirty sharp you must sterilize before reuse, so the slot must end up
     * holding {@code contaminatedsyringes}, not air. The swap only fires when the stack actually
     * emptied (a stack of two syringes still has one left; nothing is swapped) and only on a
     * consumed use — a refused treatment leaves the syringe full and clean.
     */
    public static InteractionResultHolder<ItemStack> apply(Level level, Player player,
                                                            InteractionHand hand,
                                                            Function<Injury, WoundCare.Outcome> treatment,
                                                            boolean consumeOnAnyUse,
                                                            Supplier<ItemStack> aftermath) {
        InteractionResultHolder<ItemStack> result = core(level, player, hand, treatment, consumeOnAnyUse);
        if (aftermath != null && !level.isClientSide
                && result.getObject().isEmpty()) {
            ItemStack leftover = aftermath.get();
            player.setItemInHand(hand, leftover);
            // Return the aftermath as the result object so ServerPlayerGameMode does not
            // overwrite the hand with the consumed (empty) stack.
            return result.getResult().consumesAction()
                    ? InteractionResultHolder.success(leftover)
                    : InteractionResultHolder.consume(leftover);
        }
        return result;
    }

    /**
     * The mechanism without the aftermath: run, message, consume by shrink.
     */
    private static InteractionResultHolder<ItemStack> core(Level level, Player player,
                                                            InteractionHand hand,
                                                            Function<Injury, WoundCare.Outcome> treatment,
                                                            boolean consumeOnAnyUse) {
        ItemStack held = player.getItemInHand(hand);
        if (level.isClientSide) {
            // The client shows the swing and waits for the server's answer; only the server
            // writes the capability.
            return InteractionResultHolder.sidedSuccess(held, true);
        }

        Injury injury = player.getCapability(InjuryProvider.INJURY).orElse(null);
        WoundCare.Outcome outcome = injury == null
                ? WoundCare.Outcome.NOTHING_TO_TREAT
                : treatment.apply(injury);

        boolean applied = outcome == WoundCare.Outcome.APPLIED;
        boolean consume = applied || consumeOnAnyUse;
        if (consume && !player.getAbilities().instabuild) {
            held.shrink(1);
        }

        player.displayClientMessage(
                Component.translatable("message.immersivehealth.treatment."
                        + outcome.name().toLowerCase(Locale.ROOT)), true);

        // A refused treatment is a FAIL so the client does not predict a use that did not
        // happen; the item is still in hand either way.
        return applied
                ? InteractionResultHolder.success(held)
                : InteractionResultHolder.fail(held);
    }

    // ---- the operations, choosing the region (interim, see the class comment) ----

    public static WoundCare.Outcome bandage(Injury injury) {
        BodyRegion region = WoundCare.worstBandageableRegion(injury);
        return region == null
                ? WoundCare.Outcome.NOTHING_TO_TREAT
                : WoundCare.applyBandage(injury, region);
    }

    public static WoundCare.Outcome clotting(Injury injury) {
        BodyRegion region = WoundCare.worstBleedingRegion(injury);
        return region == null
                ? WoundCare.Outcome.NOTHING_TO_TREAT
                : WoundCare.applyClotting(injury, region, IHConfig.ENABLE_INTERNAL_BLEEDING.get());
    }

    /**
     * A plaster only holds a scrape: no region light enough for one means nothing to treat,
     * not a bandage forced onto a wound it cannot close.
     */
    public static WoundCare.Outcome plaster(Injury injury) {
        BodyRegion region = WoundCare.worstPlasterRegion(injury);
        return region == null
                ? WoundCare.Outcome.NOTHING_TO_TREAT
                : WoundCare.applyPlaster(injury, region);
    }

    public static WoundCare.Outcome tourniquet(Injury injury) {
        BodyRegion region = WoundCare.worstTourniquetableRegion(injury);
        return region == null
                ? WoundCare.Outcome.NOTHING_TO_TREAT
                : WoundCare.applyTourniquet(injury, region);
    }

    /**
     * Sets or refreshes the systemic anticoagulant window — the operation with no region.
     *
     * <p>Every other operation here first asks "which region needs me?" and reports
     * NOTHING_TO_TREAT when none does; the anticoagulant has no such question. A drug that
     * thins the blood volume applies to a healthy body exactly as it applies to a bleeding
     * one — that is precisely what makes it dangerous, and it is why it is always APPLIED.
     * The overdose clamp ({@code OverdoseGuard}) lives on the item using this, not here:
     * refusal-by-limit is a dosage rule, not a treatment outcome.
     */
    public static WoundCare.Outcome anticoagulant(Injury injury) {
        WoundCare.applyAnticoagulant(injury);
        return WoundCare.Outcome.APPLIED;
    }

    /**
     * Splints the worst bone injury needing attention — a fracture, or a dislocation.
     *
     * <p>Takes the {@link Player} because a dislocation reaches the disease model: on success it
     * calls {@link DiseaseFramework#resolveDislocation}, reducing a dislocation on the held region
     * (a fracture is handled entirely by {@link WoundCare}). This is why the item passes a lambda
     * over the player rather than a bare method reference, exactly like {@link #disinfect}.
     */
    public static WoundCare.Outcome splint(Player player, Injury injury) {
        BodyRegion region = firstSplintRegion(player, injury);
        return region == null
                ? WoundCare.Outcome.NOTHING_TO_TREAT
                : splint(player, injury, region);
    }

    /**
     * Disinfects the worst region needing attention, then prevents a wound infection there.
     *
     * <p>Takes the {@link Player} because cleaning a wound reaches the disease model: on success
     * it calls {@link DiseaseFramework#preventWoundInfection}, which cancels a wound infection
     * still incubating on the cleaned region. This is why the item passes a lambda over the player
     * rather than a bare method reference — the operation is no longer a pure
     * {@code Injury -> Outcome} function.
     */
    public static WoundCare.Outcome disinfect(Player player, Injury injury) {
        BodyRegion region = disinfectRegion(injury);
        return region == null
                ? WoundCare.Outcome.NOTHING_TO_TREAT
                : disinfect(player, injury, region);
    }

    /**
     * Disinfects a specific region and prevents a wound infection there.
     *
     * <p>The panel flow names the region itself, so it lands here rather than on the regionless
     * form. The disease-model step runs only on {@code APPLIED}: if there was nothing to clean,
     * nothing was disinfected and there is no prevention to credit.
     */
    public static WoundCare.Outcome disinfect(Player player, Injury injury, BodyRegion region) {
        WoundCare.Outcome outcome = WoundCare.applyDisinfect(injury, region);
        if (outcome == WoundCare.Outcome.APPLIED) {
            DiseaseFramework.preventWoundInfection(player, region);
        }
        return outcome;
    }

    /**
     * The region a regionless disinfect would clean: worst bleeding, else first fracture, else the
     * first region already carrying a dressing, so the item still has a defined target.
     */
    private static BodyRegion disinfectRegion(Injury injury) {
        BodyRegion region = WoundCare.worstBleedingRegion(injury);
        if (region == null) {
            region = WoundCare.firstFracturedRegion(injury);
        }
        if (region == null) {
            for (BodyRegion r : BodyRegion.values()) {
                if (injury.get(r).isDressed()) {
                    return r;
                }
            }
        }
        return region;
    }


    public static InteractionResultHolder<ItemStack> applyToRegion(Level level, Player player,
                                                                   InteractionHand hand,
                                                                   BodyRegion region,
                                                                   BiFunction<Injury, BodyRegion, WoundCare.Outcome> treatment,
                                                                   boolean consumeOnAnyUse) {
        ItemStack held = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.sidedSuccess(held, true);
        }

        Injury injury = player.getCapability(InjuryProvider.INJURY).orElse(null);
        WoundCare.Outcome outcome = injury == null || region == null
                ? WoundCare.Outcome.NOTHING_TO_TREAT
                : treatment.apply(injury, region);

        boolean applied = outcome == WoundCare.Outcome.APPLIED;
        boolean consume = applied || consumeOnAnyUse;
        if (consume && !player.getAbilities().instabuild) {
            held.shrink(1);
        }

        player.displayClientMessage(
                Component.translatable("message.immersivehealth.treatment."
                        + outcome.name().toLowerCase(Locale.ROOT)), true);

        return applied ? InteractionResultHolder.success(held) : InteractionResultHolder.fail(held);
    }

    // ---- region-aware operation forms, for when the caller already knows the region ----

    public static WoundCare.Outcome bandage(Injury injury, BodyRegion region) {
        BodyRegion target = region != null ? region : WoundCare.worstBandageableRegion(injury);
        return target == null ? WoundCare.Outcome.NOTHING_TO_TREAT : WoundCare.applyBandage(injury, target);
    }

    public static WoundCare.Outcome clotting(Injury injury, BodyRegion region) {
        BodyRegion target = region != null ? region : WoundCare.worstBleedingRegion(injury);
        return target == null ? WoundCare.Outcome.NOTHING_TO_TREAT
                : WoundCare.applyClotting(injury, target, IHConfig.ENABLE_INTERNAL_BLEEDING.get());
    }

    public static WoundCare.Outcome tourniquet(Injury injury, BodyRegion region) {
        BodyRegion target = region != null ? region : WoundCare.worstTourniquetableRegion(injury);
        return target == null ? WoundCare.Outcome.NOTHING_TO_TREAT : WoundCare.applyTourniquet(injury, target);
    }

    /**
     * Splints a specific region — a fracture and/or a dislocation there.
     *
     * <p>The dislocation step runs only on {@code APPLIED}, mirroring {@link #disinfect}: if the
     * splint did not go on (no bone injury, already held, still bleeding), nothing was reduced.
     */
    public static WoundCare.Outcome splint(Player player, Injury injury, BodyRegion region) {
        BodyRegion target = region != null ? region : firstSplintRegion(player, injury);
        if (target == null) {
            return WoundCare.Outcome.NOTHING_TO_TREAT;
        }
        boolean dislocated = DiseaseFramework.hasDislocation(player, target);
        WoundCare.Outcome outcome = WoundCare.applySplint(injury, target, dislocated,
                IHConfig.ENABLE_INTERNAL_BLEEDING.get());
        if (outcome == WoundCare.Outcome.APPLIED && dislocated) {
            DiseaseFramework.resolveDislocation(player, target);
        }
        return outcome;
    }

    /**
     * The region a regionless splint would hold: the first fracture, else the first dislocated
     * limb, so a dislocation with no fracture still has a target.
     */
    private static BodyRegion firstSplintRegion(Player player, Injury injury) {
        BodyRegion region = WoundCare.firstFracturedRegion(injury);
        if (region != null) {
            return region;
        }
        for (BodyRegion r : BodyRegion.values()) {
            if (DiseaseFramework.hasDislocation(player, r)) {
                return r;
            }
        }
        return null;
    }

}