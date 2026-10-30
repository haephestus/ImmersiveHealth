package com.haephestus.immersiveHealth.content.medication;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * A pouch of powdered coagulant drug — the first stage of the injection pipeline.
 *
 * <p>Not consumable by itself: the powder is a raw chemical, and the pipeline's next stage is
 * <em>dissolve into a bucket</em> ({@code CoagulantSolutionItem}). Right-clicking explains that
 * instead of silently doing nothing, because a pouch that appears usable and is not is worse
 * than one that says so. Stackable at 16 — pouches are bought in bulk, not laid out singly.
 */
public class CoagulantPowderItem extends Item {

    private final CoagulantKind kind;

    public CoagulantPowderItem(Properties properties, CoagulantKind kind) {
        super(properties);
        this.kind = kind;
    }

    public CoagulantKind kind() { return kind; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (!level.isClientSide) {
            player.displayClientMessage(Component.translatable(
                    "message.immersivehealth.coagulant.powder_hint"), true);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.translatable("tooltip.immersivehealth.coagulant.powder")
                .withStyle(ChatFormatting.GRAY));
    }
}
