package com.haephestus.immersiveHealth.client;

import com.haephestus.immersiveHealth.client.renderer.IHGeoBlockRenderer;
import com.haephestus.immersiveHealth.client.screens.BloodPanelScreen;
import com.haephestus.immersiveHealth.client.menu.BloodPanelMenu;
import com.haephestus.immersiveHealth.client.menu.ContainerMenu;
import com.haephestus.immersiveHealth.client.menu.DiseaseBoardMenu;
import com.haephestus.immersiveHealth.client.menu.MedkitMenu;
import com.haephestus.immersiveHealth.client.menu.NutrientMenu;
import com.haephestus.immersiveHealth.client.menu.StorageMenu;
import com.haephestus.immersiveHealth.client.screens.ContainerPlateScreen;
import com.haephestus.immersiveHealth.client.screens.DiseaseBoardScreen;
import com.haephestus.immersiveHealth.client.screens.MachineScreens;
import com.haephestus.immersiveHealth.client.screens.MedkitScreen;
import com.haephestus.immersiveHealth.client.screens.NutrientScreen;
import com.haephestus.immersiveHealth.client.screens.StorageScreen;
import com.haephestus.immersiveHealth.content.ImmersiveHealthIds;
import com.haephestus.immersiveHealth.content.IHContentChecks;
import com.haephestus.immersiveHealth.content.MenuTypes;
import com.haephestus.immersiveHealth.content.ModBlockEntities;
import com.haephestus.immersiveHealth.content.ModTabs;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Client-only wiring: renderer, screen and HUD overlay registration.
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealthIds.MOD_ID,
        bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {

    private ClientSetup() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            // The working/staged/hidden split is maintained by hand; fail loudly if it
            // drifts (a registered item in no tab, or a tab entry that is not registered).
            IHContentChecks.verifyTabs(ModTabs.workingItems(), ModTabs.stagedItems(),
                    ModTabs.hiddenItems());
            BlockEntityRenderers.register(ModBlockEntities.IH_GEO.get(), IHGeoBlockRenderer::new);
            // The geo container blocks (the two storage boxes, the extractor and the purifier box)
            // are a separate entity type but the same geo renderer: it dispatches on the block,
            // not the entity class.
            BlockEntityRenderers.register(ModBlockEntities.IH_CONTAINER.get(),
                    IHGeoBlockRenderer::new);
            MenuScreens.<NutrientMenu, NutrientScreen>register(
                    MenuTypes.NUTRIENT_MENU.get(), NutrientScreen::new);
            MenuScreens.<BloodPanelMenu, BloodPanelScreen>register(
                    MenuTypes.BLOOD_PANEL_MENU.get(), BloodPanelScreen::new);
            MenuScreens.<StorageMenu, StorageScreen>register(
                    MenuTypes.STORAGE_MENU.get(), StorageScreen::new);
            MenuScreens.<DiseaseBoardMenu, DiseaseBoardScreen>register(
                    MenuTypes.DISEASE_BOARD_MENU.get(), DiseaseBoardScreen::new);
            // One medkit screen for both kits; it picks its texture from the slot count.
            MenuScreens.<MedkitMenu, MedkitScreen>register(
                    MenuTypes.MEDKIT_MENU.get(), MedkitScreen::new);
            // The five machine screens share one class; only the plate/label data differs.
            MenuScreens.<ContainerMenu, ContainerPlateScreen>register(
                    MenuTypes.EXTRACT_MENU.get(),
                    (menu, inv, title) -> new ContainerPlateScreen(menu, inv, title, MachineScreens.EXTRACT));
            MenuScreens.<ContainerMenu, ContainerPlateScreen>register(
                    MenuTypes.THICKENER_MENU.get(),
                    (menu, inv, title) -> new ContainerPlateScreen(menu, inv, title, MachineScreens.THICKENER));
            MenuScreens.<ContainerMenu, ContainerPlateScreen>register(
                    MenuTypes.PURIFY_MENU.get(),
                    (menu, inv, title) -> new ContainerPlateScreen(menu, inv, title, MachineScreens.PURIFY));
            MenuScreens.<ContainerMenu, ContainerPlateScreen>register(
                    MenuTypes.TUBE_MENU.get(),
                    (menu, inv, title) -> new ContainerPlateScreen(menu, inv, title, MachineScreens.TUBE));
            MenuScreens.<ContainerMenu, ContainerPlateScreen>register(
                    MenuTypes.CHAIRBOX_MENU.get(),
                    (menu, inv, title) -> new ContainerPlateScreen(menu, inv, title, MachineScreens.CHAIR));
        });
    }

    /**
     * Anchored above the food bar rather than {@code registerAboveAll}, because the overlay draws
     * directly over the hunger row. Registering it above everything would put it on top of the
     * crosshair, the boss bar and the debug screen as well — all of which draw later and would
     * cover it. Ordering is relative to vanilla's own layers, so this only pins it against the
     * food bar; the overlay still draws beneath anything registered after it.
     */
    @SubscribeEvent
    public static void onRegisterGuiOverlays(RegisterGuiOverlaysEvent event) {
        // Bare path, NOT "immersivehealth:thirst". Forge builds the ResourceLocation itself as
        // new ResourceLocation(activeNamespace, id), so a namespaced string here produces
        // immersivehealth:immersivehealth:thirst and ResourceLocation rejects the second colon
        // as an illegal path character. It compiles fine and only throws at client init.
        event.registerAbove(VanillaGuiOverlay.FOOD_LEVEL.id(), "thirst", new ThirstHudOverlay());
        event.registerAbove(VanillaGuiOverlay.FOOD_LEVEL.id(), "symptom_hud", new SymptomHudOverlay());
        // Hydration in the experience-bar slot. Registered above the vanilla experience bar so it
        // draws on top; ClientVanillaOverlays cancels the vanilla one when showExperienceHud is on.
        event.registerAbove(VanillaGuiOverlay.EXPERIENCE_BAR.id(), "hydration", new HydrationBarOverlay());
    }
}
