package com.haephestus.immersiveHealth.content;

import com.haephestus.immersiveHealth.client.menu.BloodPanelMenu;
import com.haephestus.immersiveHealth.client.menu.NutrientMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Registry holder for the mod's container menus.
 */
public final class MenuTypes {

    public static final DeferredRegister<MenuType<?>> REGISTRY =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, ImmersiveHealthIds.MOD_ID);

    public static final RegistryObject<MenuType<BloodPanelMenu>> BLOOD_PANEL_MENU =
            REGISTRY.register("blood_panel_menu",
                    () -> IForgeMenuType.create(BloodPanelMenu::new));

    public static final RegistryObject<MenuType<NutrientMenu>> NUTRIENT_MENU =
            REGISTRY.register("nutrient_menu",
                    () -> IForgeMenuType.create(NutrientMenu::new));

    private MenuTypes() {}

    public static void register(IEventBus bus) {
        REGISTRY.register(bus);
    }
}
