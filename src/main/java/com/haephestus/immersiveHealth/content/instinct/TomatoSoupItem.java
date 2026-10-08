package com.haephestus.immersiveHealth.content.instinct;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item.Properties;

public class TomatoSoupItem extends Item {
    public TomatoSoupItem() {
        super(new Properties().food(com.haephestus.immersiveHealth.content.Foods.TOMATO_SOUP));
    }
}
