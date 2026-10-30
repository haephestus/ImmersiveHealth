package com.haephestus.immersiveHealth.content.medication;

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
 * A per-substance medication item rendered from a static item model.
 *
 * <p>One item per substance, the way upstream shipped them: the item identity says which
 * medication this is, so there is no stack tag and no shared registry to resolve it through.
 * {@link MedicationType} is attached where the substance has one and is {@code null} for the
 * generic containers ({@code emptymedicinebottle}, {@code alcohol}); {@link Form} is always known from
 * the item itself. Stack size is 1 — these stand for discrete vials, ampoules and boxes.
 *
 * <p>{@link GeoMedicationItem} is the geo-rendered twin for the shapes a flat sprite cannot
 * represent (syringes, bottles, droppers); both delegate their behaviour to
 * {@link MedicationBehaviour}.
 */
public class MedicationItem extends Item implements Medication {

    private final MedicationType type;
    private final Form form;

    public MedicationItem(Properties properties, MedicationType type, Form form) {
        super(properties);
        this.type = type;
        this.form = form;
    }

    @Override
    public MedicationType type() {
        return type;
    }

    @Override
    public Form form() {
        return form;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return MedicationBehaviour.use(this, level, player, hand);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        MedicationBehaviour.appendTooltip(this, stack, tooltip);
    }
}
