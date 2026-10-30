package com.haephestus.immersiveHealth.content.medication;

import java.util.function.Supplier;

import com.haephestus.immersiveHealth.content.ModItems;
import com.haephestus.immersiveHealth.content.medication.ContainerDoses;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;

import java.util.List;

/**
 * A full bucket of dissolved coagulant drug — the pipeline's fluid stage.
 *
 * <p>It is a real {@link BucketItem} carrying a real registered {@link Fluid}, exactly the
 * architecture the five protoplasm fluids use: the fluid gives it dynamic rendering (the
 * bucket icon is the fluid's own texture through Forge's {@code fluid_container} loader), and
 * right-clicking with the bucket on the world places the liquid like vanilla does. That
 * placement is upstream's mechanic, kept intact.
 *
 * <p>On top of it sits the pipeline's own pour: right-click with an empty injection bottle in
 * the off-hand and the bucket empties into a filled bottle ({@code FilledCoagulantBottleItem},
 * four doses) instead of into the ground. Falling back to vanilla placement when the off-hand
 * is not a bottle keeps the fluid free to pick, spill or pour machines without losing any
 * mechanic.
 */
public class CoagulantSolutionItem extends BucketItem {

    private final CoagulantKind kind;

    public CoagulantSolutionItem(Supplier<? extends Fluid> fluid, CoagulantKind kind, Properties properties) {
        super(fluid, properties);
        this.kind = kind;
    }

    public CoagulantKind kind() { return kind; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack bottle = player.getItemInHand(InteractionHand.OFF_HAND);
        if (bottle.getItem() == ModItems.EMPTYINJECTIONBOTTLE.get() && !level.isClientSide) {
            return pourIntoBottle(level, player, hand, bottle);
        }
        // Not a pour: the fluid behaves as the vanilla bucket, placement included.
        return super.use(level, player, hand);
    }

    /**
     * Consumes the bucket's content into one filled bottle: the held stack becomes an empty
     * vanilla bucket, the off-hand bottle becomes this drug's filled bottle with four doses.
     */
    private InteractionResultHolder<ItemStack> pourIntoBottle(Level level, Player player,
                                                              InteractionHand hand, ItemStack bottle) {
        ItemStack bucket = player.getItemInHand(hand);
        ItemStack filled = kind.isProcoagulant()
                ? ModItems.CLOTTING_AGENT.get().getDefaultInstance()
                : ModItems.ANTICOAGULANT.get().getDefaultInstance();
        ContainerDoses.write(filled, FilledCoagulantBottleItem.MAX_DOSES);

        if (!player.getAbilities().instabuild) {
            player.setItemInHand(hand, new ItemStack(net.minecraft.world.item.Items.BUCKET));
        }
        player.setItemInHand(InteractionHand.OFF_HAND, filled);

        level.playSound(null, player.blockPosition(), SoundEvents.BUCKET_FILL,
                SoundSource.PLAYERS, 1.0F, 1.0F);
        player.displayClientMessage(Component.translatable(
                "message.immersivehealth.coagulant.poured"), true);
        return InteractionResultHolder.success(bucket);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.translatable("tooltip.immersivehealth.coagulant.solution")
                .withStyle(ChatFormatting.GRAY));
    }
}
