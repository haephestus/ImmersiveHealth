package com.haephestus.immersiveHealth.content.medication;

import java.util.List;

import com.haephestus.immersiveHealth.client.item.IHGeoItem;
import com.haephestus.immersiveHealth.content.ModItems;
import com.haephestus.immersiveHealth.content.instinct.Treatment;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * A high-dose syringe charged with one dose of a coagulant drug — the pipeline's trigger.
 *
 * <p>Geo-rendered ({@code inject} model, same as the vanilla-pattern syringe) because the
 * drawn fluid inside the barrel needs the 3D sheet, and the sheets are generated with the
 * drug's own tint by the texture script — {@code inject_procoagulant} /
 * {@code inject_anticoagulant}.
 *
 * <p><b>One use, one dirty syringe.</b> The dose runs through {@link Treatment} exactly like
 * the panel flow does — {@code Treatment::clotting} or the systemic anticoagulant window —
 * through the overload that carries an aftermath: a consumed syringe reappears as
 * {@code contaminatedsyringes}, the mod's reusable sharps, sterilizable by smelting into an
 * empty high-dose syringe. Consumed on <em>any</em> use, like every chemical in the spec: an
 * opened ampoule is gone whether it helped or not.
 *
 * <p>Every administration passes {@link OverdoseGuard#attempt} first — redosing past three
 * doses in ten minutes lands the drug's own complication on top of its clinical effect.
 */
public class FilledCoagulantSyringeItem extends IHGeoItem {

    private final CoagulantKind kind;

    public FilledCoagulantSyringeItem(Properties properties, CoagulantKind kind,
                                      String geo, String texture, String animation, String idleAnimation) {
        super(properties, geo, texture, animation, idleAnimation);
        this.kind = kind;
    }

    public CoagulantKind kind() { return kind; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide) {
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), true);
        }

        boolean overdose = OverdoseGuard.attempt(player, kind);

        InteractionResultHolder<ItemStack> result = kind.isProcoagulant()
                ? Treatment.apply(level, player, hand, Treatment::clotting, true,
                        FilledCoagulantSyringeItem::contaminated)
                : Treatment.apply(level, player, hand, Treatment::anticoagulant, true,
                        FilledCoagulantSyringeItem::contaminated);

        Component line = kind.isProcoagulant()
                ? Component.translatable("message.immersivehealth.coagulant.administered_procoagulant")
                : Component.translatable("message.immersivehealth.coagulant.administered_anticoagulant");
        player.displayClientMessage(line, false);

        if (overdose) {
            OverdoseGuard.punish(player, kind);
        }
        return result;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.translatable("tooltip.immersivehealth.coagulant.syringe")
                .withStyle(kind.isProcoagulant() ? ChatFormatting.RED : ChatFormatting.BLUE));
    }

    /** What a spent syringe leaves in the hand: a dirty sharp, waiting to be sterilized. */
    private static ItemStack contaminated() {
        return ModItems.CONTAMINATEDSYRINGES.get().getDefaultInstance();
    }
}
