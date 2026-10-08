package com.haephestus.immersiveHealth.content;

import net.minecraft.world.food.FoodProperties;

/**
 * Food definitions for the Survival Instinct medical/health items that
 * have food components (tomato soup, orange, milk, chocolate bar).
 */
public final class Foods {

    public static final FoodProperties TOMATO_SOUP = new FoodProperties.Builder()
            .nutrition(6)
            .saturationMod(0.6f)
            .build();

    public static final FoodProperties ORANGE = new FoodProperties.Builder()
            .nutrition(2)
            .saturationMod(0.4f)
            .build();

    public static final FoodProperties MILK = new FoodProperties.Builder()
            .nutrition(2)
            .saturationMod(0.3f)
            .alwaysEat()
            .build();

    public static final FoodProperties CHOCOLATE_BAR = new FoodProperties.Builder()
            .nutrition(4)
            .saturationMod(0.3f)
            .build();

    private Foods() {}
}