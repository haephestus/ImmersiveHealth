package com.haephestus.immersiveHealth.content;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.haephestus.immersiveHealth.client.item.IHGeoBlockGeoItem;
import com.haephestus.immersiveHealth.client.item.IHGeoItem;
import com.haephestus.immersiveHealth.content.instinct.AdrenalineInjectorItem;
import com.haephestus.immersiveHealth.content.instinct.AdrenalineSyringeItem;
import com.haephestus.immersiveHealth.content.instinct.AlcoholWipesItem;
import com.haephestus.immersiveHealth.content.instinct.AnalgesicItem;
import com.haephestus.immersiveHealth.content.instinct.AntibioticsItem;
import com.haephestus.immersiveHealth.content.instinct.BandageItem;
import com.haephestus.immersiveHealth.content.instinct.BloodSyringeItem;
import com.haephestus.immersiveHealth.content.instinct.ChocolateBarItem;
import com.haephestus.immersiveHealth.content.instinct.HomemadeBandageItem;
import com.haephestus.immersiveHealth.content.instinct.MedkitBagItem;
import com.haephestus.immersiveHealth.content.instinct.MilkItem;
import com.haephestus.immersiveHealth.content.instinct.MorphineInjectorItem;
import com.haephestus.immersiveHealth.content.instinct.MorphineSyringeItem;
import com.haephestus.immersiveHealth.content.instinct.OrangeItem;
import com.haephestus.immersiveHealth.content.instinct.SurvivalMedkitItem;
import com.haephestus.immersiveHealth.content.instinct.TomatoSoupItem;

import java.util.function.Supplier;

/**
 * A {@link BlockItem} for each of the 14 non-fluid blocks, plus a bucket for each of the 5
 * protoplasm fluids.
 *
 * <p><b>Names mirror the upstream registry names exactly</b> — including
 * {@code medicalanticollisionbox}, {@code p_antibiotic} and {@code pnerous} — rather than
 * being tidied up. That keeps the namespace rewrite mechanically reversible and the lang
 * file's {@code block.immersivehealth.*} keys valid.
 *
 * <p><b>Why the 5 fluid blocks get a bucket and not a {@code BlockItem}.</b> Upstream
 * gives them no item model and no {@code BlockItem}; they are obtained with a bucket, and
 * upstream ships {@code models/item/<name>_bucket.json} parenting {@code forge:item/bucket_drip}
 * for exactly that. Handing them a {@code BlockItem} instead would point at a model that
 * does not exist, which logs "Unable to load model" five times at boot.
 *
 * <p><b>The remaining 50 gameplay items are not here yet</b> — the diseases and treatments.
 * Their models and textures are staged in the asset tree, but an item that does nothing
 * but sit in a creative tab is worse than an absent one, and what each one should do is
 * Phase 3 work. See D-020. 16 Survival Instinct medical items are ported with their real
 * classes (see {@code content.instinct}); the four food items carry real nutrition, the
 * rest are functional shells awaiting their effect wiring.
 */
public final class ModItems {

    public static final DeferredRegister<Item> REGISTRY =
            com.haephestus.immersivecore.registry.ImmersiveIds.register(ImmersiveHealthIds.MOD_ID, ForgeRegistries.ITEMS);

    private static RegistryObject<Item> blockItem(String name, Supplier<? extends Block> block) {
        return REGISTRY.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
    }

    /**
     * A {@link BlockItem} for a GeckoLib block, rendered from its geo model.
     *
     * <p>The geo/texture/animation names are read off the block rather than repeated here,
     * so the item and the block can never disagree about which model they render. The
     * animation file is keyed by geo name, matching the convention the block renderer and
     * {@code IHGeoModel} already use.
     *
     * <p>See {@link IHGeoBlockGeoItem} for why these cannot use a static item model.
     */
    /**
     * Registers one of the 61 staged items.
     *
     * <p>Plain {@link Item} with default properties and no behaviour. The name is
     * registered verbatim from upstream so {@code item.immersivehealth.<name>} resolves;
     * see the block comment above for why these exist at all.
     *
     * <p>Deliberately <em>not</em> a subclass with an {@code unimplemented} override. An
     * item that throws on use would be worse than one that does nothing, and a marker
     * class per item would imply behaviour scaffolding that does not exist.
     */
    private static RegistryObject<Item> staged(String name) {
        return REGISTRY.register(name, () -> new Item(new Item.Properties()));
    }

    /**
     * Registers one of the 16 ported Survival Instinct items with its real class.
     * Unlike {@link #staged}, these entries instantiate {@code content.instinct}
     * subclasses, so the four food items carry real nutrition and the medical
     * items are actual shells for the effect wiring that later slices add.
     */
    private static RegistryObject<Item> instinct(String name, Supplier<? extends Item> item) {
        return REGISTRY.register(name, item);
    }

    /**
     * Registers one of the 22 staged items whose model is a geo model rather than a static
     * one — the syringes, bottles and instruments.
     *
     * <p><p>{@code geo} and {@code texture} are separate because upstream ships one geo
     * <em>shape</em> per family but many texture variants: {@code geo/bottle.geo.json} with
     * {@code textures/item/bottle2..bottle7.png}, and likewise {@code inject} with
     * {@code inject2..inject8}, {@code oral} with {@code oral2}/{@code oral3}. Their item
     * models reference the numbered name as if it were a geo file, but no such geo exists —
     * so the shape has to be named explicitly here or GeckoLib throws on a missing file.
     *
     * @param animation base name of the animation file, or {@code null} when this shape
     *                  ships none. Only {@code bottle}, {@code inject}, {@code bengdai} and
     *                  {@code surg} do.
     */
    private static RegistryObject<Item> geoItem(String name, String geo, String texture,
                                                String animation) {
        return REGISTRY.register(name, () -> new IHGeoItem(
                new Item.Properties(), geo, texture, animation, null));
    }

    private static RegistryObject<Item> geoItem(String name, Supplier<? extends IHGeoBlock> block) {
        return REGISTRY.register(name, () -> {
            IHGeoBlock geo = block.get();
            return new IHGeoBlockGeoItem(geo, geo.getGeo(), geo.getTexture(),
                    geo.getGeo(), geo.getIdleAnimation());
        });
    }

    // --- 4 single-model vanilla blocks ---
    public static final RegistryObject<Item> ATOMIZING = blockItem("atomizing", ModBlocks.ATOMIZING);
    public static final RegistryObject<Item> DISEASE_INFORMATION_BOARD =
            blockItem("disease_information_board", ModBlocks.DISEASE_INFORMATION_BOARD);
    public static final RegistryObject<Item> IMPLANTCHAIR = blockItem("implantchair", ModBlocks.IMPLANTCHAIR);
    public static final RegistryObject<Item> THICKENER = blockItem("thickener", ModBlocks.THICKENER);

    // --- 3 multi-variant vanilla blocks (the variants are block states, not items) ---
    public static final RegistryObject<Item> CANBLOCK = blockItem("canblock", ModBlocks.CANBLOCK);
    public static final RegistryObject<Item> MEDICINETANK = blockItem("medicinetank", ModBlocks.MEDICINETANK);
    public static final RegistryObject<Item> THERMOSTATICHOOLDER =
            blockItem("thermostaticholder", ModBlocks.THERMOSTATICHOOLDER);

    // --- 7 geo blocks ---
    //
    // These are NOT plain BlockItems. Their textures are Blockbench sprite sheets, not cube
    // nets, so a cube_all icon samples empty regions and renders as scrambled geometry. Each
    // is an IHGeoBlockGeoItem (a BlockItem that is also a GeoAnimatable) so GeckoLib renders
    // the real geo model. Item names are unchanged, so the lang keys still resolve.
    public static final RegistryObject<Item> EXTRACTOR = geoItem("extractor", ModBlocks.EXTRACTOR);
    public static final RegistryObject<Item> GRINDER = geoItem("grinder", ModBlocks.GRINDER);
    public static final RegistryObject<Item> HEALTHANALYZER = geoItem("healthanalyzer", ModBlocks.HEALTHANALYZER);
    public static final RegistryObject<Item> MEDICALANTICOLLISIONBOX =
            geoItem("medicalanticollisionbox", ModBlocks.MEDICALANTICOLLISIONBOX);
    public static final RegistryObject<Item> MEDICALBOX = geoItem("medicalbox", ModBlocks.MEDICALBOX);
    public static final RegistryObject<Item> PATHOLOGICALEXAMINATIONTABLE =
            geoItem("pathologicalexaminationtable", ModBlocks.PATHOLOGICALEXAMINATIONTABLE);
    public static final RegistryObject<Item> PURIFYBOX = geoItem("purifybox", ModBlocks.PURIFYBOX);
    // --- Survival Instinct medical items (ported to ImmersiveHealth) ---
    public static final RegistryObject<Item> ANTIBIOTICS = instinct("antibiotics", AntibioticsItem::new);
    public static final RegistryObject<Item> MORPHINE_SYRINGE = instinct("morphine_syringe", MorphineSyringeItem::new);
    public static final RegistryObject<Item> MORPHINE_INJECTOR = instinct("morphine_injector", MorphineInjectorItem::new);
    public static final RegistryObject<Item> ADRENALINE_SYRINGE = instinct("adrenaline_syringe", AdrenalineSyringeItem::new);
    public static final RegistryObject<Item> ADRENALINE_INJECTOR = instinct("adrenaline_injector", AdrenalineInjectorItem::new);
    public static final RegistryObject<Item> BANDAGE = instinct("bandage", BandageItem::new);
    public static final RegistryObject<Item> HOMEMADE_BANDAGE = instinct("homemade_bandage", HomemadeBandageItem::new);
    public static final RegistryObject<Item> SURVIVAL_MEDKIT = instinct("survival_medkit", SurvivalMedkitItem::new);
    public static final RegistryObject<Item> MEDKIT_BAG = instinct("medkit_bag", MedkitBagItem::new);
    public static final RegistryObject<Item> ANALGESIC = instinct("analgesic", AnalgesicItem::new);
    public static final RegistryObject<Item> ALCOHOL_WIPES = instinct("alcohol_wipes", AlcoholWipesItem::new);
    public static final RegistryObject<Item> BLOOD_SYRINGE = instinct("blood_syringe", BloodSyringeItem::new);

    // Food items (medical consumables with nutrition)
    public static final RegistryObject<Item> CHOCOLATE_BAR = instinct("chocolate_bar", ChocolateBarItem::new);
    public static final RegistryObject<Item> MILK = instinct("milk", MilkItem::new);
    public static final RegistryObject<Item> TOMATO_SOUP = instinct("tomato_soup", TomatoSoupItem::new);
    public static final RegistryObject<Item> ORANGE = instinct("orange", OrangeItem::new);

    // ---------------------------------------------------------------------
    // 61 staged items: registered and visible, but not yet functional.
    //
    // These are upstream's medicines, syringes, bottles, powders and
    // instruments. Every model and lang key already exists and resolves
    // (all 61 use vanilla item/generated, no geo), so registering them is
    // purely mechanical and makes the ported content reachable.
    //
    // They live in their own "not yet working" tab rather than being mixed
    // in with the blocks. That is deliberate: a syringe you can pick up but
    // cannot inject is incomplete content, and burying that in the main tab
    // would misrepresent what the mod does. As each item gains behaviour,
    // move it — one line here plus one in ModTabs — into the working tab.
    //
    // Naming mirrors upstream exactly (including the misspelled
    // `contaminatedfesterblockerspringe` and the `springe` suffix) so the
    // lang keys stay valid and the namespace rewrite stays reversible.
    // ---------------------------------------------------------------------
    public static final RegistryObject<Item> ALCOHOL = staged("alcohol");
    public static final RegistryObject<Item> BLOODSAMPLES = staged("bloodsamples");
    public static final RegistryObject<BloodTakingNeedleItem> BLOODTAKINGNEEDLE =
            REGISTRY.register("bloodtakingneedle",
                    () -> new BloodTakingNeedleItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> BONEFIXATIONBANDS =
            geoItem("bonefixationbands", "bonefix", "bonefix", "bonefix");
    public static final RegistryObject<Item> BREATHMASK_HELMET = staged("breathmask_helmet");
    public static final RegistryObject<Item> BROADSPECTRUMANTIBIOTICSINJECTION = staged("broadspectrumantibioticsinjection");
    public static final RegistryObject<Item> BROADSPECTRUMANTIBIOTICSSYRINGE =
            geoItem("broadspectrumantibioticssyringe", "inject", "broad-spectrum_antibiotics", "inject");
    public static final RegistryObject<Item> CAN = staged("can");
    public static final RegistryObject<Item> COLDRESIST =
            geoItem("coldresist", "bottle", "bottle7", null);
    public static final RegistryObject<Item> COLDRESISTANTGLYCEROL = staged("coldresistantglycerol");
    public static final RegistryObject<Item> CONTAMINATED_BROADSPECTRUMANTIBIOTICSSYRINGE =
            geoItem("contaminated_broadspectrumantibioticssyringe", "inject", "broad-spectrum_antibiotics_2", null);
    public static final RegistryObject<Item> CONTAMINATEDFESTERBLOCKERSPRINGE =
            geoItem("contaminatedfesterblockerspringe", "inject", "radiation2", null);
    public static final RegistryObject<Item> CONTAMINATEDRIBAVIRINSYRINGES =
            geoItem("contaminatedribavirinsyringes", "inject", "inject2.5", null);
    public static final RegistryObject<Item> CONTAMINATEDSYRINGES =
            geoItem("contaminatedsyringes", "inject", "broken", null);
    public static final RegistryObject<Item> DEXTROMETHORPHAN = staged("dextromethorphan");
    public static final RegistryObject<Item> DEXTROMETHORPHANBOTTLE =
            geoItem("dextromethorphanbottle", "bottle", "bottle2", null);
    public static final RegistryObject<Item> DISEASEICON = staged("diseaseicon");
    public static final RegistryObject<Item> DISINFECTIONTAPES =
            geoItem("disinfectiontapes", "bengdai", "bengdai", "bengdai");
    public static final RegistryObject<Item> DP = staged("dp");
    public static final RegistryObject<Item> EMPTYINJECTIONBOTTLE = staged("emptyinjectionbottle");
    public static final RegistryObject<Item> EMPTYTUBE = staged("emptytube");
    public static final RegistryObject<Item> ENERGYCAN = staged("energycan");
    public static final RegistryObject<Item> FESTERBLOCKERINJECTION = staged("festerblockerinjection");
    public static final RegistryObject<Item> FESTERBLOCKERSPRINGE =
            geoItem("festerblockerspringe", "inject", "radiation", null);
    public static final RegistryObject<Item> H_1 = staged("h_1");
    public static final RegistryObject<Item> H_2 = staged("h_2");
    public static final RegistryObject<Item> H_3 = staged("h_3");
    public static final RegistryObject<Item> H_4 = staged("h_4");
    public static final RegistryObject<Item> H_5 = staged("h_5");
    public static final RegistryObject<Item> H_6 = staged("h_6");
    public static final RegistryObject<Item> H_7 = staged("h_7");
    public static final RegistryObject<Item> HIGHDOSESYRINGE =
            geoItem("highdosesyringe", "inject", "einject", "inject");
    public static final RegistryObject<Item> IBRU = staged("ibru");
    public static final RegistryObject<Item> IBUPROFEN = staged("ibuprofen");
    public static final RegistryObject<Item> IBUPROFENBOTTLE =
            geoItem("ibuprofenbottle", "bottle", "bottle3", null);
    public static final RegistryObject<Item> LAMIVUDINE = staged("lamivudine");
    public static final RegistryObject<Item> LAMIVUDINEBOTTLES =
            geoItem("lamivudinebottles", "bottle", "bottle4", null);
    public static final RegistryObject<Item> LAMIVUDINEPOWDER = staged("lamivudinepowder");
    public static final RegistryObject<Item> LARGETOOLKIT = staged("largetoolkit");
    public static final RegistryObject<Item> LMAOBINHIBITORBOTTLE =
            geoItem("lmaobinhibitorbottle", "bottle", "bottle5", null);
    public static final RegistryObject<Item> MAO_BINHIBITOR = staged("mao_binhibitor");
    public static final RegistryObject<Item> MAOBPOWDER = staged("maobpowder");
    public static final RegistryObject<Item> MEDIBOTTLE =
            geoItem("medibottle", "bottle", "bottle", "bottle");
    public static final RegistryObject<Item> NEROUSSEDATIVE =
            geoItem("neroussedative", "oral", "oralnerous", null);
    public static final RegistryObject<Item> OPENEDENERGYCAN = staged("openedenergycan");
    public static final RegistryObject<Item> ORALLIQUIDBOTTLE =
            geoItem("oralliquidbottle", "oral", "eoral", null);
    public static final RegistryObject<Item> PNEROUSSEDATIVE = staged("pneroussedative");
    public static final RegistryObject<Item> PROTOPLASMOF_ANTIBIOTIC = staged("protoplasmof_antibiotic");
    public static final RegistryObject<Item> PROTOPLASMOFBLOCKER = staged("protoplasmofblocker");
    public static final RegistryObject<Item> PROTOPLASMOFLUNGPURIFYING = staged("protoplasmoflungpurifying");
    public static final RegistryObject<Item> PROTOPLASMOFTARGETPROTEIN = staged("protoplasmoftargetprotein");
    public static final RegistryObject<Item> RADIATIONBOTTLE = staged("radiationbottle");
    public static final RegistryObject<Item> REFRESHINGCANDY = staged("refreshingcandy");
    public static final RegistryObject<Item> REFRESHINGCANDYBOTTLE =
            geoItem("refreshingcandybottle", "bottle", "bottle6", null);
    public static final RegistryObject<Item> RIBAVIRININJECTION = staged("ribavirininjection");
    public static final RegistryObject<Item> RIBAVIRINSYRINGE =
            geoItem("ribavirinsyringe", "inject", "inject2", null);
    public static final RegistryObject<Item> SCORCHEDBAMBOO = staged("scorchedbamboo");
    public static final RegistryObject<Item> SOULSPROUTPOWDER = staged("soulsproutpowder");
    public static final RegistryObject<Item> STATEDETECTOR =
            geoItem("statedetector", "statedetector", "statedetector0", "statedetector");
    public static final RegistryObject<Item> SURGICALINSTRUMENTS =
            geoItem("surgicalinstruments", "surg", "surg", "surg");
    public static final RegistryObject<Item> TARGETAGENT =
            geoItem("targetagent", "oral", "oral", "oral");

    // --- 5 protoplasm buckets ---
    public static final RegistryObject<Item> P_ANTIBIOTIC_BUCKET = bucket("p_antibiotic_bucket", ModFluids.P_ANTIBIOTIC);
    public static final RegistryObject<Item> PLUNGPURIFYING_BUCKET = bucket("plungpurifying_bucket", ModFluids.PLUNGPURIFYING);
    public static final RegistryObject<Item> PNEROUS_BUCKET = bucket("pnerous_bucket", ModFluids.PNEROUS);
    public static final RegistryObject<Item> PROTOPLASMBLOCKER_BUCKET = bucket("protoplasmblocker_bucket", ModFluids.PROTOPLASMBLOCKER);
    public static final RegistryObject<Item> PTARGETPROTEIN_BUCKET = bucket("ptargetprotein_bucket", ModFluids.PTARGETPROTEIN);

    // --- 2 tab icons ---
    //
    // Purpose-built sprites (textures/gui/tab_*.png) rather than borrowed item models.
    // A CreativeModeTab icon is load-bearing UI; taking one from a geo-rendered item would
    // make that item's GUI_SCALE tuning silently control the tab's appearance.
    public static final RegistryObject<Item> TAB_ICON_HOSPITAL = REGISTRY.register("tab_icon_hospital",
            () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> TAB_ICON_STAGED = REGISTRY.register("tab_icon_staged",
            () -> new Item(new Item.Properties()));

    private static RegistryObject<Item> bucket(String name,
                                               net.minecraftforge.registries.RegistryObject<net.minecraft.world.level.material.Fluid> fluid) {
        return REGISTRY.register(name, () -> new BucketItem(fluid, new Item.Properties().stacksTo(1)));
    }

    /**
     * Resolves a fluid's bucket by fluid name, for {@link ModFluids}' {@code .bucket(...)}
     * supplier. Called lazily at registry time.
     */
    public static Item bucket(String fluidName) {
        // Through ForgeRegistries, not DeferredRegister: a DeferredRegister has no lookup,
        // and this is called from the fluid registry event, before items are registered.
        return ForgeRegistries.ITEMS.getValue(
                new ResourceLocation(ImmersiveHealthIds.MOD_ID, fluidName + "_bucket"));
    }

    private ModItems() {
    }

    public static void register(IEventBus bus) {
        REGISTRY.register(bus);
    }

    /**
     * Returns all registered mod items for consistency checks.
     */
    public static List<Item> all() {
        return REGISTRY.getEntries().stream()
                .map(RegistryObject::get)
                .toList();
    }
}