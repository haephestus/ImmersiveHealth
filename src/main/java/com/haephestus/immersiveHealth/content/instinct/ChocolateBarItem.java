package com.haephestus.immersiveHealth.content.instinct;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item.Properties;

public class ChocolateBarItem extends Item {
    public ChocolateBarItem() {
        super(new Properties().food(com.haephestus.immersiveHealth.content.Foods.CHOCOLATE_BAR));
    }
}
