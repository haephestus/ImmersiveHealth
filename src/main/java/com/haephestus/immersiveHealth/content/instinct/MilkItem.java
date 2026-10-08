package com.haephestus.immersiveHealth.content.instinct;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item.Properties;

public class MilkItem extends Item {
    public MilkItem() {
        super(new Properties().food(com.haephestus.immersiveHealth.content.Foods.MILK));
    }
}
