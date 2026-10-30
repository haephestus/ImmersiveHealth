package com.haephestus.immersiveHealth.content.instinct;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * A bandage that has been used. It is not a dressing — it is a dirty cloth — so it has no
 * treatment of its own and the only thing it is good for is washing.
 *
 * <p>Right-click a wash station (see {@link WashStations}) with one in hand and it comes back
 * clean: the stack loses one bloodied bandage and one clean bandage drops at the player's
 * feet. In the air it just says what the item wants, so the gesture is discoverable.
 */
public class BloodiedBandageItem extends Item {

    public BloodiedBandageItem() {
        super(new Item.Properties());
    }

    public BloodiedBandageItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        Level level = context.getLevel();
        if (player == null) {
            return InteractionResult.PASS;
        }
        if (!WashStations.isWashStation(level.getBlockState(context.getClickedPos()))) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!WashStations.wash(context.getItemInHand(), player)) {
            return InteractionResult.PASS;
        }
        WashStations.playWashFeedback(level, player);
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.displayClientMessage(
                Component.translatable("message.immersivehealth.wash.not_a_station")
                        .withStyle(net.minecraft.ChatFormatting.DARK_GRAY), true);
        return InteractionResultHolder.pass(player.getItemInHand(hand));
    }
}
