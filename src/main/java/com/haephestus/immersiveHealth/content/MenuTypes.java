package com.haephestus.immersiveHealth.content;

import com.haephestus.immersiveHealth.client.menu.BloodPanelMenu;
import com.haephestus.immersiveHealth.client.menu.ContainerMenu;
import com.haephestus.immersiveHealth.client.menu.DiseaseBoardMenu;
import com.haephestus.immersiveHealth.client.menu.MachineLayouts;
import com.haephestus.immersiveHealth.client.menu.MedkitMenu;
import com.haephestus.immersiveHealth.client.menu.NutrientMenu;
import com.haephestus.immersiveHealth.client.menu.StorageMenu;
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

    /**
     * Shared by both storage boxes. {@code StorageMenu} decides its own slot layout from
     * the container size, so one menu type serves the 36-slot box and the 9-slot one.
     */
    public static final RegistryObject<MenuType<StorageMenu>> STORAGE_MENU =
            REGISTRY.register("storage_menu",
                    () -> IForgeMenuType.create(StorageMenu::new));

    /**
     * The disease information board. Zero slots and no client payload: the screen reads the
     * disease and syndrome registries, which both sides build identically.
     */
    public static final RegistryObject<MenuType<DiseaseBoardMenu>> DISEASE_BOARD_MENU =
            REGISTRY.register("disease_board_menu",
                    () -> IForgeMenuType.create(DiseaseBoardMenu::new));

    /**
     * Shared by both medkits. Unlike the storage boxes, the container is an item stack's NBT
     * rather than a block entity, so there is no position to send — instead the open-screen
     * packet carries the slot count, and one menu type serves the 4-slot bag and the 8-slot
     * survival kit. See {@link MedkitMenu}.
     */
    public static final RegistryObject<MenuType<MedkitMenu>> MEDKIT_MENU =
            REGISTRY.register("medkit_menu",
                    () -> IForgeMenuType.create(MedkitMenu::new));

    // ------------------------------------------------------------------
    // The five machine menus. One {@link ContainerMenu} class serves all of them; each type
    // hands it its own layout so the client can rebuild the right slot table. The self-reference
    // to MenuTypes.EXTRACT_MENU (etc.) inside the factory lambda is resolved at menu-open time,
    // after registration — see ContainerMenu.
    // ------------------------------------------------------------------

    public static final RegistryObject<MenuType<ContainerMenu>> EXTRACT_MENU =
            REGISTRY.register("extract_menu",
                    () -> IForgeMenuType.create((id, inv, buf) ->
                            new ContainerMenu(MenuTypes.EXTRACT_MENU.get(), MachineLayouts.EXTRACT,
                                    id, inv, buf)));

    public static final RegistryObject<MenuType<ContainerMenu>> THICKENER_MENU =
            REGISTRY.register("thickener_menu",
                    () -> IForgeMenuType.create((id, inv, buf) ->
                            new ContainerMenu(MenuTypes.THICKENER_MENU.get(), MachineLayouts.THICKENER,
                                    id, inv, buf)));

    public static final RegistryObject<MenuType<ContainerMenu>> PURIFY_MENU =
            REGISTRY.register("purify_menu",
                    () -> IForgeMenuType.create((id, inv, buf) ->
                            new ContainerMenu(MenuTypes.PURIFY_MENU.get(), MachineLayouts.PURIFY,
                                    id, inv, buf)));

    public static final RegistryObject<MenuType<ContainerMenu>> TUBE_MENU =
            REGISTRY.register("tube_menu",
                    () -> IForgeMenuType.create((id, inv, buf) ->
                            new ContainerMenu(MenuTypes.TUBE_MENU.get(), MachineLayouts.TUBE,
                                    id, inv, buf)));

    public static final RegistryObject<MenuType<ContainerMenu>> CHAIRBOX_MENU =
            REGISTRY.register("chairbox_menu",
                    () -> IForgeMenuType.create((id, inv, buf) ->
                            new ContainerMenu(MenuTypes.CHAIRBOX_MENU.get(), MachineLayouts.CHAIRBOX,
                                    id, inv, buf)));

    private MenuTypes() {}

    public static void register(IEventBus bus) {
        REGISTRY.register(bus);
    }
}
