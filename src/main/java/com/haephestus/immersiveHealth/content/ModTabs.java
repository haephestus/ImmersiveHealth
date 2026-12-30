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
 * <p><b>{@link #HOSPITAL} — working content.</b> The blocks, the buckets, the wound-care and
 * medkit items, and the per-substance medications: everything that places, renders and behaves.
 * This is the tab that survives into the finished mod, so it is the one with a purpose-built
 * icon ({@code textures/gui/tab_hospital.png}) rather than a borrowed item model — a tab icon is
 * load-bearing UI, and tying one to a geo renderer's scale would make a framing tweak break the
 * tab.
 *
 * <p><b>{@link #STAGED} — not yet working.</b> The reagents, empties and instruments that are
 * named and modelled but carry no behaviour yet: the blood samples and needle, the breath mask,
 * the empty and broken containers, the tool kit, the protoplasm intermediates and the two
 * instruments. They live in their own tab so the working tab does not overstate the mod.
 *
 * <p><b>Medications are not staged.</b> The syringes, bottles, pills and powders are real
 * {@code content.medication.MedicationItem}s with use and tooltip behaviour; one item per
 * substance rather than one NBT-driven item. See D-071 and its reversal in
 * {@code .steward/decisions.md}.
 *
 * <p><b>How to promote an item.</b> Move it from {@link #stagedItems()} to {@link #workingItems()}.
 * The two lists are read by both the tabs and {@code IHContentChecks}, so the check verifies the
 * real contents rather than a copy that can drift.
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
            // Purified water loop output.
            ModItems.PURIFIED_WATER_BUCKET.get(),
            ModItems.WATER_BOTTLE.get(),
            ModItems.PURIFIED_WATER_BOTTLE.get(),
            // The two medkits open a filtered medical inventory (see MedkitItem), so they are
            // working content and belong here rather than in the inert STAGED tab.
            ModItems.MEDKIT_BAG.get(),
            ModItems.SURVIVAL_MEDKIT.get(),
            // Wound care — wired to sim.WoundCare. bonefixationbands is the splint; the
            // tourniquet is the mechanical stop-bleeding item (clotting_agent lives with
            // the procoagulant pipeline below, where it is manufactured).
            ModItems.BANDAGE.get(),
            // What the panel's Remove hands back when a used bandage comes off a wound.
            ModItems.BLOODIED_BANDAGE.get(),
            // The cheap single-use dressing: scrapes only, gone after one use.
            ModItems.PLASTER.get(),
            ModItems.BONEFIXATIONBANDS.get(),
            ModItems.TOURNIQUET.get(),
            ModItems.DISINFECTIONTAPES.get(),
            ModItems.ALCOHOL_WIPES.get(),
            // The coagulation pipelines, grouped per drug — powder → solution bucket →
            // filled bottle → drawn syringe → administer. Every stage is wired (see the
            // medication coagulant classes); the pair moved here out of the staged tab.
            // Procoagulant: clotting_agent is this pipeline's filled bottle.
            ModItems.PROCOAGULANT_POWDER.get(),
            ModItems.PROCOAGULANT_SOLUTION.get(),
            ModItems.PROCOAGULANT_SYRINGE.get(),
            ModItems.CONTAMINATED_PROCOAGULANT_SYRINGE.get(),
            ModItems.CLOTTING_AGENT.get(),
            // Anticoagulant: the same pipeline for the opposite drug.
            ModItems.ANTICOAGULANT_POWDER.get(),
            ModItems.ANTICOAGULANT_SOLUTION.get(),
            ModItems.ANTICOAGULANT_SYRINGE.get(),
            ModItems.CONTAMINATED_ANTICOAGULANT_SYRINGE.get(),
            ModItems.ANTICOAGULANT.get(),
            // The containers both pipelines loop through: the empty bottle a filled one
            // empties into, and the dirty sharps a used syringe leaves behind (sterilize
            // by smelting back into emptyhighdosesyringe).
            ModItems.EMPTYHIGHDOSESYRINGE.get(),
            ModItems.EMPTYINJECTIONBOTTLE.get(),
            ModItems.EMPTYMEDICINEBOTTLE.get(),
            ModItems.CONTAMINATEDSYRINGES.get(),
            // Medications — one real item per substance, use/tooltip behaviour in
            // MedicationBehaviour. Grouped per substance: every form of one drug
            // (pill, powder, bottle, syringe) sits together, so a family reads as one
            // block in the tab. Generic containers (emptymedicinebottle, alcohol) carry no
            // specific substance; the rest map to a MedicationType.
            // See MedicationItem/GeoMedicationItem.
            // Broad-spectrum antibiotics.
            ModItems.ANTIBIOTICS.get(),
            ModItems.BROADSPECTRUMANTIBIOTICSINJECTION.get(),
            ModItems.BROADSPECTRUMANTIBIOTICSSYRINGE.get(),
            ModItems.CONTAMINATED_BROADSPECTRUMANTIBIOTICSSYRINGE.get(),
            // Ribavirin, the antiviral.
            ModItems.RIBAVIRININJECTION.get(),
            ModItems.RIBAVIRINSYRINGE.get(),
            ModItems.CONTAMINATEDRIBAVIRINSYRINGES.get(),
            // Festerblocker.
            ModItems.FESTERBLOCKERINJECTION.get(),
            ModItems.FESTERBLOCKERSPRINGE.get(),
            ModItems.CONTAMINATEDFESTERBLOCKERSPRINGE.get(),
            // Radiation treatment.
            ModItems.RADIATIONBOTTLE.get(),
            // The zombification chain — powder, clean and contaminated syringes, and the
            // injection bottle, all reachable so the cure's forms are findable.
            ModItems.ZOMBIEDFLESHPOWDER.get(),
            ModItems.ZOMBICIDEANTISERUMSYRINGE.get(),
            ModItems.CONTAMINATEDZOMBICIDESYRINGES.get(),
            ModItems.ZOMBICIDEANTISERUMINJECTION.get(),
            // Target-protein agent — the protoplasm pipeline's downstream drug.
            ModItems.TARGETAGENT.get(),
            // Analgesics and narcotics.
            ModItems.MORPHINE_HIGHDOSESYRINGE.get(),
            ModItems.CONTAMINATED_MORPHINE_HIGHDOSESYRINGE.get(),
            ModItems.ADRENALINE_HIGHDOSESYRINGE.get(),
            ModItems.CONTAMINATED_ADRENALINE_HIGHDOSESYRINGE.get(),
            // Metronidazole: the antiparasitic course (oral liquid + high-dose syringe).
            ModItems.METRONIDAZOLE_ORALLIQUIDBOTTLE.get(),
            ModItems.METRONIDAZOLE_HIGHDOSESYRINGE.get(),
            ModItems.CONTAMINATED_METRONIDAZOLE_HIGHDOSESYRINGE.get(),
            ModItems.ANTIBIOTICS.get(),
            // Cough suppression.
            ModItems.DEXTROMETHORPHAN.get(),
            ModItems.DEXTROMETHORPHANBOTTLE.get(),
            // Ibuprofen, the NSAID.
            ModItems.IBRU.get(),
            ModItems.IBUPROFEN.get(),
            ModItems.IBUPROFENBOTTLE.get(),
            // Lamivudine, the second antiviral.
            ModItems.LAMIVUDINE.get(),
            ModItems.LAMIVUDINEPOWDER.get(),
            ModItems.LAMIVUDINEBOTTLES.get(),
            // MAO-B inhibitor.
            ModItems.MAOBPOWDER.get(),
            ModItems.MAO_BINHIBITOR.get(),
            ModItems.LMAOBINHIBITORBOTTLE.get(),
            // Cold resistance.
            ModItems.COLDRESIST.get(),
            ModItems.COLDRESISTANTGLYCEROL.get(),
            // Sedatives.
            ModItems.NEROUSSEDATIVE.get(),
            ModItems.PNEROUSSEDATIVE.get(),
            // Refreshing candy — the treat pair.
            ModItems.REFRESHINGCANDY.get(),
            ModItems.REFRESHINGCANDYBOTTLE.get(),
            // Supplements — the nutritional family (MedicationType.isSupplement()). Each
            // supplement is the full presentation set: tablet, powder, refillable bottle,
            // injection bottle, high-dose syringe pair, plus its pourable solution bucket.
            ModItems.MULTIVITAMIN_TABLET.get(),
            ModItems.MULTIVITAMIN_POWDER.get(),
            ModItems.MULTIVITAMIN_BOTTLE.get(),
            ModItems.MULTIVITAMIN_INJECTION.get(),
            ModItems.MULTIVITAMIN_INJECTIONBOTTLE.get(),
            ModItems.MULTIVITAMIN_HIGHDOSE.get(),
            ModItems.CONTAMINATED_MULTIVITAMIN_HIGHDOSE.get(),
            ModItems.MULTIVITAMIN_BUCKET.get(),
            ModItems.MULTIMINERAL_TABLET.get(),
            ModItems.MULTIMINERAL_POWDER.get(),
            ModItems.MULTIMINERAL_BOTTLE.get(),
            ModItems.MULTIMINERAL_INJECTION.get(),
            ModItems.MULTIMINERAL_INJECTIONBOTTLE.get(),
            ModItems.MULTIMINERAL_HIGHDOSE.get(),
            ModItems.CONTAMINATED_MULTIMINERAL_HIGHDOSE.get(),
            ModItems.MULTIMINERAL_BUCKET.get(),
            ModItems.COMPLETE_SUPPLEMENT_TABLET.get(),
            ModItems.COMPLETE_SUPPLEMENT_POWDER.get(),
            ModItems.COMPLETE_SUPPLEMENT_BOTTLE.get(),
            ModItems.COMPLETE_SUPPLEMENT_INJECTION.get(),
            ModItems.COMPLETE_SUPPLEMENT_INJECTIONBOTTLE.get(),
            ModItems.COMPLETE_SUPPLEMENT_HIGHDOSE.get(),
            ModItems.CONTAMINATED_COMPLETE_SUPPLEMENT_HIGHDOSE.get(),
            ModItems.COMPLETE_SUPPLEMENT_BUCKET.get(),
            // Generic containers — no specific substance.
            ModItems.ALCOHOL.get(),
            ModItems.EMPTYMEDICINEBOTTLE.get(),
            ModItems.EMPTYORALLIQUIDBOTTLE.get(),
            ModItems.EMPTYHIGHDOSESYRINGE.get(),
            // Crafting stock for the pipelines above.
            ModItems.SCORCHEDBAMBOO.get(),
            ModItems.SOULSPROUTPOWDER.get());
    }

    /** Registered-but-inert content. See the class comment for how to promote an item. */
    public static List<Item> stagedItems() {
        return List.of(
            // Static-model reagents and empties (vanilla item/generated).
            // Static-model agents. blood_syringe is inert until blood-taking/samples is built.
            // (The anticoagulant, emptyinjectionbottle and contaminatedsyringes moved to the
            // working tab with the coagulant pipeline.)
            ModItems.BLOODSAMPLES.get(),
            ModItems.BLOODTAKINGNEEDLE.get(),
            ModItems.BREATHMASK_HELMET.get(),
            ModItems.CAN.get(),
            ModItems.DP.get(),
            ModItems.EMPTYTUBE.get(),
            ModItems.ENERGYCAN.get(),
            ModItems.LARGETOOLKIT.get(),
            ModItems.OPENEDENERGYCAN.get(),
            ModItems.PROTOPLASMOF_ANTIBIOTIC.get(),
            ModItems.PROTOPLASMOFBLOCKER.get(),
            ModItems.PROTOPLASMOFLUNGPURIFYING.get(),
            ModItems.PROTOPLASMOFTARGETPROTEIN.get(),
            // Geo-model instruments — need a geo renderer, not a sprite.
            ModItems.STATEDETECTOR.get(),
            ModItems.SURGICALINSTRUMENTS.get());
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
