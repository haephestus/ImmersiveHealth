package com.haephestus.immersiveHealth.content.medication;

import java.util.List;

import com.haephestus.immersiveHealth.content.ModItems;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * An injection bottle filled with a dissolved coagulant drug — the pipeline's storage form.
 *
 * <p>Plain {@link Item}, not geo: injection bottles are flat {@code item/generated} items,
 * like every other bottle in the mod's library ({@code emin} family), their content shown by
 * a tinted 16-pixel window in the sprite rather than a 3D model. That split is upstream's
 * decision and it is what the sprite generator encodes.
 *
 * <p><b>The dose state rides on the stack.</b> One bottle holds {@value #MAX_DOSES} draws,
 * counted by {@link ContainerDoses}. Drawing is accepted from both directions — hold the
 * bottle and use an empty syringe from the off-hand, or hold the empty syringe and use a
 * filled bottle from the off-hand — because a pipeline step denies you nothing by picking the
 * hand order for you. At zero doses the stack turns into {@code emptyinjectionbottle}, which
 * is how the empty container loops back into the world as both a reward and a crafting
 * input.
 */
public class FilledCoagulantBottleItem extends Item {

    /** One full bottle fills four high-dose syringes — the capacity the pipeline locks in. */
    public static final int MAX_DOSES = 4;

    private final CoagulantKind kind;

    public FilledCoagulantBottleItem(Properties properties, CoagulantKind kind) {
        super(properties);
        this.kind = kind;
    }

    public CoagulantKind kind() { return kind; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);

        if (level.isClientSide) {
            return InteractionResultHolder.sidedSuccess(held, true);
        }

        ItemStack offhand = player.getItemInHand(InteractionHand.OFF_HAND);
        if (offhand.getItem() == ModItems.EMPTYHIGHDOSESYRINGE.get()) {
            if (offhand.getCount() > 1) {
                // A stack of stray syringes cannot be "the one syringe" — refuse rather than
                // swallow the rest of the stack, which would silently delete items.
                player.displayClientMessage(Component.translatable(
                        "message.immersivehealth.coagulant.separate_syringes"), true);
                return InteractionResultHolder.fail(held);
            }
            if (ContainerDoses.readOrFull(held, MAX_DOSES) <= 0) {
                player.displayClientMessage(Component.translatable(
                        "message.immersivehealth.coagulant.empty_bottle"), true);
                return InteractionResultHolder.fail(held);
            }

            drawnInto(player, hand, offhand);
            return InteractionResultHolder.success(held);
        }

        // No syringe in the other hand: the bottle is not a drug to be swallowed, it is a
        // container — say so instead of pretending the use did something clinical.
        player.displayClientMessage(Component.translatable(
                "message.immersivehealth.coagulant.draw_hint"), true);
        return InteractionResultHolder.pass(held);
    }

    /**
     * Spends one bottle dose, turns the off-hand's empty syringe into this drug's filled one,
     * and empties the bottle into {@code emptyinjectionbottle} when the last dose left.
     */
    private void drawnInto(Player player, InteractionHand hand, ItemStack syringe) {
        ItemStack held = player.getItemInHand(hand);
        int left = ContainerDoses.decrementOrFull(held, MAX_DOSES);
        if (left == 0) {
            player.setItemInHand(hand, ModItems.EMPTYINJECTIONBOTTLE.get().getDefaultInstance());
        }

        ItemStack filled = kind.isProcoagulant()
                ? ModItems.PROCOAGULANT_SYRINGE.get().getDefaultInstance()
                : ModItems.ANTICOAGULANT_SYRINGE.get().getDefaultInstance();
        player.setItemInHand(InteractionHand.OFF_HAND, filled);

        player.level().playSound(null, player.blockPosition(), SoundEvents.ITEM_PICKUP,
                SoundSource.PLAYERS, 0.6F, 1.4F);
        player.displayClientMessage(Component.translatable(
                "message.immersivehealth.coagulant.drawn", left, MAX_DOSES), true);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        int doses = ContainerDoses.readOrFull(stack, MAX_DOSES);
        tooltip.add(Component.translatable("tooltip.immersivehealth.coagulant.doses", doses, MAX_DOSES)
                .withStyle(doses > 0 ? ChatFormatting.GRAY : ChatFormatting.DARK_GRAY));
    }
}
