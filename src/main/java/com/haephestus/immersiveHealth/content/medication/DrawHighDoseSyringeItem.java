package com.haephestus.immersiveHealth.content.medication;

import java.util.List;

import com.haephestus.immersiveHealth.client.item.IHGeoItem;
import com.haephestus.immersiveHealth.content.ModItems;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * The empty high-dose syringe — the pipeline's reusable reservoir.
 *
 * <p>Geo-rendered ({@code inject} model over the {@code einject} empty sheet), exactly as it
 * was registered before; only the class changed, from a passive medication to the item that
 * performs the pipeline's draw step: right-click holding it with a filled coagulant bottle in
 * the off-hand, and the syringe fills from the bottle's four doses.
 *
 * <p>The draw is refused when the off-hand holds a <em>stack</em> of syringes or when the
 * bottle is empty or absent — with a message either way, so the pipeline explains its own
 * preconditions. Sterilizing this from its contaminated form after use is the smelt recipe;
 * a syringe never vanishes from the loop.
 */
public class DrawHighDoseSyringeItem extends IHGeoItem {

    public DrawHighDoseSyringeItem(Properties properties, String geo, String texture,
                                   String animation, String idleAnimation) {
        super(properties, geo, texture, animation, idleAnimation);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.sidedSuccess(held, true);
        }

        ItemStack bottle = player.getItemInHand(InteractionHand.OFF_HAND);
        if (!(bottle.getItem() instanceof FilledCoagulantBottleItem filled)) {
            player.displayClientMessage(Component.translatable(
                    "message.immersivehealth.coagulant.bottle_hint"), true);
            return InteractionResultHolder.fail(held);
        }
        if (ContainerDoses.readOrFull(bottle, FilledCoagulantBottleItem.MAX_DOSES) <= 0) {
            player.displayClientMessage(Component.translatable(
                    "message.immersivehealth.coagulant.empty_bottle"), true);
            return InteractionResultHolder.fail(held);
        }
        if (held.getCount() > 1) {
            player.displayClientMessage(Component.translatable(
                    "message.immersivehealth.coagulant.separate_syringes"), true);
            return InteractionResultHolder.fail(held);
        }

        CoagulantKind kind = filled.kind();
        int left = ContainerDoses.decrementOrFull(bottle, FilledCoagulantBottleItem.MAX_DOSES);
        if (left == 0) {
            player.setItemInHand(InteractionHand.OFF_HAND,
                    ModItems.EMPTYINJECTIONBOTTLE.get().getDefaultInstance());
        }
        player.setItemInHand(hand, kind.isProcoagulant()
                ? ModItems.PROCOAGULANT_SYRINGE.get().getDefaultInstance()
                : ModItems.ANTICOAGULANT_SYRINGE.get().getDefaultInstance());

        player.displayClientMessage(Component.translatable(
                "message.immersivehealth.coagulant.drawn", left,
                FilledCoagulantBottleItem.MAX_DOSES), true);
        return InteractionResultHolder.success(player.getItemInHand(hand));
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.translatable("tooltip.immersivehealth.coagulant.empty_syringe")
                .withStyle(ChatFormatting.GRAY));
    }
}
