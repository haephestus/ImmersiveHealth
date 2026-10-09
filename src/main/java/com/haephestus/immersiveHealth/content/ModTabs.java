package com.haephestus.immersiveHealth.content;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import java.util.List;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * Two creative tabs, split by whether the content actually works.
 *
 * <p><b>{@link #HOSPITAL} — working content.</b> The 14 blocks and 5 buckets: everything
 * that places, renders and behaves. This is the tab that survives into the finished mod,
 * so it is the one with a purpose-built icon ({@code textures/gui/tab_hospital.png}) rather
 * than a borrowed item model — a tab icon is load-bearing UI, and tying one to a geo
 * renderer's scale would make a framing tweak break the tab.
 *
 * <p><b>{@link #STAGED} — not yet working.</b> The 61 medicines, syringes, bottles, powders
 * and instruments, registered so upstream's content is reachable but inert. They are
 * registered as plain {@link Item}s (or {@link com.haephestus.immersiveHealth.client.item.IHGeoItem}s
 * where the model needs a geo renderer) with no behaviour, and they live in their own tab
 * so the main tab never implies the mod does more than it does.
 *
 * <p><b>How to promote an item.</b> Add it to the working tab's {@code displayItems} and
 * remove it from the staged one. That is the whole mechanism, and it is intentionally
 * manual: dumping {@code BuiltInRegistries.ITEM} would order contents by registration and
 * silently absorb anything added later, which is precisely the mistake that made "not yet
 * working" content indistinguishable from working content in the first place.
 *
 * <p><b>Lang keys.</b> Both tabs need {@code itemGroup.immersivehealth.*} entries or they
 * render as raw keys — the missing-tab-icon and raw-key symptoms have the same root cause.
 * IHContentChecks does not assert lang keys; it asserts tab membership only.
 *
 * <p>Client-only, hence {@code value = Dist.CLIENT}. The {@code REGISTRY} is still
 * registered from the common entry point: a tab's existence is a registry fact even though
 * its contents are display state.
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealthIds.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ModTabs {

    public static final DeferredRegister<CreativeModeTab> REGISTRY =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ImmersiveHealthIds.MOD_ID);

    /**
     * Working content, in display order.
     *
     * <p>Built once and consumed by both the tab and {@link IHContentChecks}, so the
     * check verifies the actual tab contents rather than a second copy that could drift.
     * Lazy: touching these before the item registry is populated would force an early
     * resolve.
     */
    public static List<Item> workingItems() {
        return List.of(
            // Diagnosis
            ModItems.HEALTHANALYZER.get(),
            ModItems.PATHOLOGICALEXAMINATIONTABLE.get(),
            ModItems.DISEASE_INFORMATION_BOARD.get(),
            // Treatment
            ModItems.IMPLANTCHAIR.get(),
            ModItems.MEDICALBOX.get(),
            ModItems.MEDICALANTICOLLISIONBOX.get(),
            // Processing
            ModItems.ATOMIZING.get(),
            ModItems.EXTRACTOR.get(),
            ModItems.GRINDER.get(),
            ModItems.THICKENER.get(),
            ModItems.PURIFYBOX.get(),
            // Storage
            ModItems.MEDICINETANK.get(),
            ModItems.THERMOSTATICHOOLDER.get(),
            ModItems.CANBLOCK.get(),
            // The five protoplasm fluids are entered by bucket, as upstream does too.
            ModItems.P_ANTIBIOTIC_BUCKET.get(),
            ModItems.PLUNGPURIFYING_BUCKET.get(),
            ModItems.PNEROUS_BUCKET.get(),
            ModItems.PROTOPLASMBLOCKER_BUCKET.get(),
            ModItems.PTARGETPROTEIN_BUCKET.get(),
            // Survival Instinct food — consumable with real nutrition (Foods.*), so it
            // is working content and lives with the rest of the working tab.
            ModItems.CHOCOLATE_BAR.get(),
            ModItems.MILK.get(),
            ModItems.TOMATO_SOUP.get(),
            ModItems.ORANGE.get());
    }

    /** Registered-but-inert content. See the class comment for how to promote an item. */
    public static List<Item> stagedItems() {
        return List.of(
            // --- 39 static-model items (vanilla item/generated) ---
            ModItems.ALCOHOL.get(),
            ModItems.BLOODSAMPLES.get(),
            ModItems.BLOODTAKINGNEEDLE.get(),
            ModItems.BREATHMASK_HELMET.get(),
            ModItems.BROADSPECTRUMANTIBIOTICSINJECTION.get(),
            ModItems.CAN.get(),
            ModItems.COLDRESISTANTGLYCEROL.get(),
            ModItems.DEXTROMETHORPHAN.get(),
            ModItems.DISEASEICON.get(),
            ModItems.DP.get(),
            ModItems.EMPTYINJECTIONBOTTLE.get(),
            ModItems.EMPTYTUBE.get(),
            ModItems.ENERGYCAN.get(),
            ModItems.FESTERBLOCKERINJECTION.get(),
            ModItems.H_1.get(),
            ModItems.H_2.get(),
            ModItems.H_3.get(),
            ModItems.H_4.get(),
            ModItems.H_5.get(),
            ModItems.H_6.get(),
            ModItems.H_7.get(),
            ModItems.IBRU.get(),
            ModItems.IBUPROFEN.get(),
            ModItems.LAMIVUDINE.get(),
            ModItems.LAMIVUDINEPOWDER.get(),
            ModItems.LARGETOOLKIT.get(),
            ModItems.MAO_BINHIBITOR.get(),
            ModItems.MAOBPOWDER.get(),
            ModItems.OPENEDENERGYCAN.get(),
            ModItems.PNEROUSSEDATIVE.get(),
            ModItems.PROTOPLASMOF_ANTIBIOTIC.get(),
            ModItems.PROTOPLASMOFBLOCKER.get(),
            ModItems.PROTOPLASMOFLUNGPURIFYING.get(),
            ModItems.PROTOPLASMOFTARGETPROTEIN.get(),
            ModItems.RADIATIONBOTTLE.get(),
            ModItems.REFRESHINGCANDY.get(),
            ModItems.RIBAVIRININJECTION.get(),
            ModItems.SCORCHEDBAMBOO.get(),
            ModItems.SOULSPROUTPOWDER.get(),
            // --- 22 geo-model items (need a renderer, not a static model) ---
            ModItems.BONEFIXATIONBANDS.get(),
            ModItems.BROADSPECTRUMANTIBIOTICSSYRINGE.get(),
            ModItems.COLDRESIST.get(),
            ModItems.CONTAMINATED_BROADSPECTRUMANTIBIOTICSSYRINGE.get(),
            ModItems.CONTAMINATEDFESTERBLOCKERSPRINGE.get(),
            ModItems.CONTAMINATEDRIBAVIRINSYRINGES.get(),
            ModItems.CONTAMINATEDSYRINGES.get(),
            ModItems.DEXTROMETHORPHANBOTTLE.get(),
            ModItems.DISINFECTIONTAPES.get(),
            ModItems.FESTERBLOCKERSPRINGE.get(),
            ModItems.HIGHDOSESYRINGE.get(),
            ModItems.IBUPROFENBOTTLE.get(),
            ModItems.LAMIVUDINEBOTTLES.get(),
            ModItems.LMAOBINHIBITORBOTTLE.get(),
            ModItems.MEDIBOTTLE.get(),
            ModItems.NEROUSSEDATIVE.get(),
            ModItems.ORALLIQUIDBOTTLE.get(),
            ModItems.REFRESHINGCANDYBOTTLE.get(),
            ModItems.RIBAVIRINSYRINGE.get(),
            ModItems.STATEDETECTOR.get(),
            ModItems.SURGICALINSTRUMENTS.get(),
            ModItems.TARGETAGENT.get(),
            // --- 12 Survival Instinct medical items (real classes, effects not wired) ---
            // Ported with their actual classes rather than plain Items, but still shells:
            // bandages that do not heal and syringes that do not inject are exactly the
            // "not yet working" content STAGED exists for. Promote individually as each
            // gains behaviour.
            ModItems.ANTIBIOTICS.get(),
            ModItems.MORPHINE_SYRINGE.get(),
            ModItems.MORPHINE_INJECTOR.get(),
            ModItems.ADRENALINE_SYRINGE.get(),
            ModItems.ADRENALINE_INJECTOR.get(),
            ModItems.BANDAGE.get(),
            ModItems.HOMEMADE_BANDAGE.get(),
            ModItems.SURVIVAL_MEDKIT.get(),
            ModItems.MEDKIT_BAG.get(),
            ModItems.ANALGESIC.get(),
            ModItems.ALCOHOL_WIPES.get(),
            ModItems.BLOOD_SYRINGE.get());
    }

    /**
     * Registered items that are never meant to be picked up.
     *
     * <p>Currently only the two tab icons, which exist so the tabs have a stable
     * purpose-built icon instead of borrowing an item model. They are registered because a
     * {@code CreativeModeTab} icon is an {@link ItemStack}, and the check must not flag them
     * as "registered but in no tab".
     */
    public static List<Item> hiddenItems() {
        return List.of(
            ModItems.TAB_ICON_HOSPITAL.get(),
            ModItems.TAB_ICON_STAGED.get());
    }

    /** Working content. Survives into the finished mod. */
    public static final RegistryObject<CreativeModeTab> HOSPITAL = REGISTRY.register("hospital",
             () -> CreativeModeTab.builder()
                     .title(Component.translatable("itemGroup.immersivehealth.hospital"))
                     .icon(() -> new ItemStack(ModItems.TAB_ICON_HOSPITAL.get()))
                     .displayItems((params, output) -> workingItems().forEach(output::accept))
                     .build()
     );
    public static final RegistryObject<CreativeModeTab> STAGED = REGISTRY.register("staged",
             () -> CreativeModeTab.builder()
                     .title(Component.translatable("itemGroup.immersivehealth.staged"))
                     .icon(() -> new ItemStack(ModItems.TAB_ICON_STAGED.get()))
                     .displayItems((params, output) -> stagedItems().forEach(output::accept))
                     .build()
     );

    private ModTabs() {
    }

    public static void register(IEventBus bus) {
        REGISTRY.register(bus);
    }
}
