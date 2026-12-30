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
import com.haephestus.immersiveHealth.content.instinct.AntisepticItem;
import com.haephestus.immersiveHealth.content.instinct.BandageItem;
import com.haephestus.immersiveHealth.content.instinct.BloodiedBandageItem;
import com.haephestus.immersiveHealth.content.instinct.DisinfectionTapesItem;
import com.haephestus.immersiveHealth.content.instinct.MedkitItem;
import com.haephestus.immersiveHealth.content.instinct.PlasterItem;
import com.haephestus.immersiveHealth.content.instinct.SplintItem;
import com.haephestus.immersiveHealth.content.instinct.TourniquetItem;
import com.haephestus.immersiveHealth.content.instinct.Treatment;
import com.haephestus.immersiveHealth.content.medication.CoagulantKind;
import com.haephestus.immersiveHealth.content.medication.CoagulantPowderItem;
import com.haephestus.immersiveHealth.content.medication.CoagulantSolutionItem;
import com.haephestus.immersiveHealth.content.medication.DrawHighDoseSyringeItem;
import com.haephestus.immersiveHealth.content.medication.FilledCoagulantBottleItem;
import com.haephestus.immersiveHealth.content.medication.FilledCoagulantSyringeItem;
import com.haephestus.immersiveHealth.content.medication.Form;
import com.haephestus.immersiveHealth.content.medication.GeoMedicationItem;
import com.haephestus.immersiveHealth.content.medication.MedicationItem;
import com.haephestus.immersiveHealth.content.medication.MedicationType;

import java.util.function.Supplier;

/**
 * A {@link BlockItem} for each of the 14 non-fluid blocks, plus a bucket for each of the 5
 * protoplasm fluids, the Survival Instinct medical items, and the per-substance medications.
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
 * <p><b>Medications are one item per substance.</b> The syringes, bottles, pills and powders in
 * {@code content.medication} are real {@link MedicationItem}/{@link GeoMedicationItem}s: the
 * item identity is the medication, so there is no NBT tag and no shared registry to resolve it
 * through. This reverses the earlier "unified {@code medication} container" decision (D-071) —
 * that container could not render distinct per-substance art (its form-to-geo map sent pill
 * shapes at a {@code powder} geo with no texture) and its {@code create()} built unregistered
 * item instances.
 *
 * <p><b>The staged items</b> — the reagents, empties and instruments — are registered but inert,
 * and live in their own "not yet working" tab. See {@link ModTabs#stagedItems()}.
 */
public final class ModItems {

    public static final DeferredRegister<Item> REGISTRY =
            com.haephestus.immersivecore.registry.ImmersiveIds.register(ImmersiveHealthIds.MOD_ID, ForgeRegistries.ITEMS);

    private static RegistryObject<Item> blockItem(String name, Supplier<? extends Block> block) {
        return REGISTRY.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
    }

    /**
     * Registers one of the staged items.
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
     * Registers one of the ported Survival Instinct items with its real class.
     * Unlike {@link #staged}, these entries instantiate {@code content.instinct}
     * subclasses, so the wound-care and medkit items are actual shells for the
     * effect wiring that later slices add.
     */
    private static RegistryObject<Item> instinct(String name, Supplier<? extends Item> item) {
        return REGISTRY.register(name, item);
    }

    /**
     * Registers one of the staged items whose model is a geo model rather than a static
     * one — the syringes, bottles and instruments.
     *
     * <p>{@code geo} and {@code texture} are separate because upstream ships one geo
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
    private static RegistryObject<Item> geoItem(String name, Supplier<? extends IHGeoBlock> block) {
        return REGISTRY.register(name, () -> {
            IHGeoBlock geo = block.get();
            return new IHGeoBlockGeoItem(geo, geo.getGeo(), geo.getTexture(),
                    geo.getGeo(), geo.getIdleAnimation());
        });
    }

    /**
     * Registers a per-substance medication rendered from a static item model.
     *
     * <p>Stack size is 1: these stand for discrete vials, ampoules, boxes and single-dose
     * bottles. The {@code type} is {@code null} for the generic containers that carry no
     * specific substance ({@code emptymedicinebottle}, {@code alcohol}); {@code form} is always known.
     */
    private static RegistryObject<Item> medication(String name, MedicationType type, Form form) {
        return REGISTRY.register(name,
                () -> new MedicationItem(new Item.Properties().stacksTo(1), type, form));
    }

    /**
     * Registers a per-substance medication whose icon is a GeckoLib geo model. See the
     * four-argument {@link #geoItem} for why {@code geo} and {@code texture} are separate names.
     */
    private static RegistryObject<Item> geoMedication(String name, String geo, String texture,
                                                      String animation, MedicationType type,
                                                      Form form) {
        return REGISTRY.register(name, () -> new GeoMedicationItem(
                new Item.Properties().stacksTo(1), geo, texture, animation, null, type, form));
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
    public static final RegistryObject<Item> BANDAGE = instinct("bandage", () -> new BandageItem(new Item.Properties().stacksTo(16)));
    // (The upstream "Homemade Bandage" duplicate was removed on request: it was a second
    // bandage with the same sprite, same behaviour and no separate tier. One bandage item.)
    // The used bandage. No use() of its own: it is what the panel's Remove operation hands back
    // when a bandage comes off a wound (see ApplyTreatmentToRegionPacket#remove). A dirty
    // dressing is not a dressing, so it is an identityless item rather than a BandageItem —
    // washing it in a wash station is the cleaning pipeline, and this item carries it.
    public static final RegistryObject<Item> BLOODIED_BANDAGE =
            instinct("bloodied_bandage", () -> new BloodiedBandageItem(new Item.Properties().stacksTo(16)));
    // A plaster: a single-use adhesive patch for a scrape. Held on the same dressing model
    // as a bandage but consumed outright, so it has its own item and its own treatment.
    public static final RegistryObject<Item> PLASTER =
            instinct("plaster", () -> new PlasterItem(new Item.Properties().stacksTo(16)));
    // The splint. Already existed as a geo item; it just gained behaviour, so its registration
    // is unchanged in name and asset (bonefix) and only the class moved from IHGeoItem to the
    // SplintItem subclass that adds the treatment use().
    public static final RegistryObject<Item> BONEFIXATIONBANDS =
            instinct("bonefixationbands", () -> new SplintItem(new Item.Properties().stacksTo(16)));
    // The emergency stop and the chemical stop. Both classes existed (and WoundCare had the rules)
    // but neither was ever registered, so the whole tourniquet/clotting feature was unreachable.
    // Registered here; lang keys and models already existed.
    public static final RegistryObject<Item> TOURNIQUET = instinct("tourniquet", () -> new TourniquetItem(new Item.Properties().stacksTo(16)));
    // The coagulation pair, end of the injection pipeline: each holds up to four syringe
    // doses in its stack NBT (ContainerDoses) and empties into `emptyinjectionbottle`.
    // clotting_agent keeps its registry id (the panel flow consumes it by identity).
    public static final RegistryObject<Item> CLOTTING_AGENT =
            instinct("clotting_agent", () -> new FilledCoagulantBottleItem(
                    new Item.Properties().stacksTo(16), CoagulantKind.PROCOAGULANT));
    public static final RegistryObject<Item> ANTICOAGULANT =
            instinct("anticoagulant", () -> new FilledCoagulantBottleItem(
                    new Item.Properties().stacksTo(16), CoagulantKind.ANTICOAGULANT));
    // The pipeline's upstream stages per drug: powder, dissolved solution (a real fluid
    // bucket — see ModFluids), and the filled syringe that runs Treatment on use.
    public static final RegistryObject<Item> PROCOAGULANT_POWDER =
            instinct("procoagulant_powder", () -> new CoagulantPowderItem(
                    new Item.Properties().stacksTo(16), CoagulantKind.PROCOAGULANT));
    public static final RegistryObject<Item> ANTICOAGULANT_POWDER =
            instinct("anticoagulant_powder", () -> new CoagulantPowderItem(
                    new Item.Properties().stacksTo(16), CoagulantKind.ANTICOAGULANT));
    public static final RegistryObject<Item> PROCOAGULANT_SOLUTION =
            instinct("procoagulant_solution", () -> new CoagulantSolutionItem(
                    ModFluids.PROCOAGULANT, CoagulantKind.PROCOAGULANT,
                    new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> ANTICOAGULANT_SOLUTION =
            instinct("anticoagulant_solution", () -> new CoagulantSolutionItem(
                    ModFluids.ANTICOAGULANT, CoagulantKind.ANTICOAGULANT,
                    new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> PROCOAGULANT_SYRINGE =
            instinct("procoagulant_syringe", () -> new FilledCoagulantSyringeItem(
                    new Item.Properties().stacksTo(1), CoagulantKind.PROCOAGULANT,
                    "inject", "inject_procoagulant", "inject", null));
    public static final RegistryObject<Item> ANTICOAGULANT_SYRINGE =
            instinct("anticoagulant_syringe", () -> new FilledCoagulantSyringeItem(
                    new Item.Properties().stacksTo(1), CoagulantKind.ANTICOAGULANT,
                    "inject", "inject_anticoagulant", "inject", null));
    // Contaminated (spent) variants — returned after use, purifiable in purifybox.
    public static final RegistryObject<Item> CONTAMINATED_PROCOAGULANT_SYRINGE =
            geoItem("contaminated_procoagulant_syringe", "inject", "broken", null);
    public static final RegistryObject<Item> CONTAMINATED_ANTICOAGULANT_SYRINGE =
            geoItem("contaminated_anticoagulant_syringe", "inject", "broken", null);
    // The two medkits are the same item class with a different slot count; the count is
    // the only thing that differs between them, so it is a constructor argument rather than a
    // subclass. Right-clicking one opens a filtered inventory (see MedkitItem/MedkitMenu).
    public static final RegistryObject<Item> MEDKIT_BAG = instinct("medkit_bag", () -> new MedkitItem(4));
    public static final RegistryObject<Item> SURVIVAL_MEDKIT = instinct("survival_medkit", () -> new MedkitItem(8));
    public static final RegistryObject<Item> DISINFECTIONTAPES = instinct("disinfectiontapes", DisinfectionTapesItem::new);
    // Asset-complete but previously unregistered: the upstream antiseptic wipe. The flat-sprite
    // counterpart of the disinfection tape — same topical prevention (D-074), different model kind.
    public static final RegistryObject<Item> ALCOHOL_WIPES =
            instinct("alcohol_wipes", AntisepticItem::new);

    // ---------------------------------------------------------------------
    // Medications: one item per substance.
    //
    // The item identity is the medication, so the form is a constructor argument and the
    // substance is either a MedicationType or null for a generic container. This replaced a
    // single NBT-driven `medication` item that could not render distinct per-substance art —
    // see the class comment. Behaviour lives in MedicationBehaviour.
    // ---------------------------------------------------------------------

    // Static-model medications (vanilla item/generated).
    public static final RegistryObject<Item> ALCOHOL = medication("alcohol", null, Form.ORAL_LIQUID);
    public static final RegistryObject<Item> BROADSPECTRUMANTIBIOTICSINJECTION =
            medication("broadspectrumantibioticsinjection", MedicationType.BROAD_SPECTRUM_ANTIBIOTIC, Form.INJECTION);
    public static final RegistryObject<Item> COLDRESISTANTGLYCEROL =
            medication("coldresistantglycerol", MedicationType.COLDRESIST, Form.ORAL_LIQUID);
    public static final RegistryObject<Item> DEXTROMETHORPHAN =
            medication("dextromethorphan", MedicationType.DEXTROMETHORPHAN, Form.ORAL_LIQUID);
    public static final RegistryObject<Item> FESTERBLOCKERINJECTION =
            medication("festerblockerinjection", MedicationType.POTASSIUM_IODIDE, Form.INJECTION);
    // Ibuprofen, one substance two roles (the LAMIVUDINE / LAMIVUDINEPOWDER pattern):
    // ibru is the powder stock and ibuprofen the taken pill, so the pair is not
    // two identical tablets. ibru's art is the amber powder heap (generator: ibru.png).
    public static final RegistryObject<Item> IBRU = medication("ibru", MedicationType.IBUPROFEN, Form.POWDER);
    public static final RegistryObject<Item> IBUPROFEN = medication("ibuprofen", MedicationType.IBUPROFEN, Form.CAPSULE);
    public static final RegistryObject<Item> LAMIVUDINE = medication("lamivudine", MedicationType.LAMIVUDINE, Form.CAPSULE);
    public static final RegistryObject<Item> LAMIVUDINEPOWDER =
            medication("lamivudinepowder", MedicationType.LAMIVUDINE, Form.POWDER);
    public static final RegistryObject<Item> MAO_BINHIBITOR = medication("mao_binhibitor", MedicationType.MAO_B_INHIBITOR, Form.TABLET);
    public static final RegistryObject<Item> MAOBPOWDER = medication("maobpowder", MedicationType.MAO_B_INHIBITOR, Form.POWDER);
    public static final RegistryObject<Item> PNEROUSSEDATIVE = medication("pneroussedative", null, Form.TABLET);
    public static final RegistryObject<Item> RADIATIONBOTTLE =
            medication("radiationbottle", MedicationType.POTASSIUM_IODIDE, Form.BOTTLE);
    public static final RegistryObject<Item> REFRESHINGCANDY =
            medication("refreshingcandy", MedicationType.REFRESHING_CANDY, Form.TABLET);
    public static final RegistryObject<Item> RIBAVIRININJECTION =
            medication("ribavirininjection", MedicationType.RIBAVIRIN, Form.INJECTION);
    public static final RegistryObject<Item> SCORCHEDBAMBOO = medication("scorchedbamboo", null, Form.POWDER);
    public static final RegistryObject<Item> SOULSPROUTPOWDER = medication("soulsproutpowder", null, Form.POWDER);
    // Zombie-flesh powder: the antiserum's crude precursor — crafting-only stock, registered as
    // a null-type POWDER so its use path is the generic "taken, no pharmacology" no-op rather
    // than an accidental grind-free cure.
    public static final RegistryObject<Item> ZOMBIEDFLESHPOWDER =
            medication("zombifiedfleshpowder", null, Form.POWDER);

    // ---------------------------------------------------------------------
    // SUPPLEMENTS: the nutritional family. Delivery banks micronutrient stores
    // (MedicationBehaviour.deliver -> credit) in addition to the disease-engine NUTRITIONAL
    // treatment. Tablets are static-model; injections are geo and share the `inject` shape.
    //
    // ASSETS: item models + lang exist — tablets share the generic `vitamin` sprite and the
    // injections share placeholder copies of `inject_procoagulant` (inject_multivitamin.png,
    // inject_multimineral.png, inject_complete_supplement.png). MISSING: real sprites for all
    // six — replacing the three PNGs and pointing the three tablet models anywhere distinct
    // is the whole job; until then the geo tint (type colour) is the only differeniator.
    // ---------------------------------------------------------------------
    public static final RegistryObject<Item> MULTIVITAMIN_TABLET =
            medication("multivitamin_tablet", MedicationType.MULTIVITAMIN, Form.TABLET);
    public static final RegistryObject<Item> MULTIVITAMIN_INJECTION =
            geoMedication("multivitamin_injection", "inject", "inject_multivitamin", null,
                    MedicationType.MULTIVITAMIN, Form.INJECTION);
    public static final RegistryObject<Item> MULTIMINERAL_TABLET =
            medication("multimineral_tablet", MedicationType.MULTIMINERAL, Form.TABLET);
    public static final RegistryObject<Item> MULTIMINERAL_INJECTION =
            geoMedication("multimineral_injection", "inject", "inject_multimineral", null,
                    MedicationType.MULTIMINERAL, Form.INJECTION);
    public static final RegistryObject<Item> COMPLETE_SUPPLEMENT_TABLET =
            medication("complete_supplement_tablet", MedicationType.MULTIVITAMIN_MINERAL, Form.TABLET);
    public static final RegistryObject<Item> COMPLETE_SUPPLEMENT_INJECTION =
            geoMedication("complete_supplement_injection", "inject", "inject_complete_supplement", null,
                    MedicationType.MULTIVITAMIN_MINERAL, Form.INJECTION);

    // The full supplement presentation family (the `gen_item_textures.py` supplement
    // pipeline): one substance, every physical form, art built per substance by the
    // generator. The tablets above are the original pair; these mirror the coagulant
    // family's shape — a powder stock, a refillable bottle, a single-dose injection
    // bottle, and the high-dose syringe pair, contaminated variant marked by the red tip.
    // Delivery is identical per form: MedicationBehaviour.deliver banks the micronutrient
    // stores from the MedicationType, so form changes packaging, not chemistry.
    public static final RegistryObject<Item> MULTIVITAMIN_POWDER =
            medication("multivitamin_powder", MedicationType.MULTIVITAMIN, Form.POWDER);
    public static final RegistryObject<Item> MULTIVITAMIN_BOTTLE =
            medication("multivitamin_bottle", MedicationType.MULTIVITAMIN, Form.BOTTLE);
    public static final RegistryObject<Item> MULTIVITAMIN_INJECTIONBOTTLE =
            medication("multivitamin_injectionbottle", MedicationType.MULTIVITAMIN, Form.INJECTION);
    public static final RegistryObject<Item> MULTIVITAMIN_HIGHDOSE =
            geoMedication("multivitamin_highdose", "inject", "einject_multivitamin", null,
                    MedicationType.MULTIVITAMIN, Form.HIGH_DOSE_INJECTION);
    public static final RegistryObject<Item> CONTAMINATED_MULTIVITAMIN_HIGHDOSE =
            geoMedication("contaminated_multivitamin_highdose", "inject", "contaminated_einject_multivitamin", null,
                    MedicationType.MULTIVITAMIN, Form.HIGH_DOSE_INJECTION);

    public static final RegistryObject<Item> MULTIMINERAL_POWDER =
            medication("multimineral_powder", MedicationType.MULTIMINERAL, Form.POWDER);
    public static final RegistryObject<Item> MULTIMINERAL_BOTTLE =
            medication("multimineral_bottle", MedicationType.MULTIMINERAL, Form.BOTTLE);
    public static final RegistryObject<Item> MULTIMINERAL_INJECTIONBOTTLE =
            medication("multimineral_injectionbottle", MedicationType.MULTIMINERAL, Form.INJECTION);
    public static final RegistryObject<Item> MULTIMINERAL_HIGHDOSE =
            geoMedication("multimineral_highdose", "inject", "einject_multimineral", null,
                    MedicationType.MULTIMINERAL, Form.HIGH_DOSE_INJECTION);
    public static final RegistryObject<Item> CONTAMINATED_MULTIMINERAL_HIGHDOSE =
            geoMedication("contaminated_multimineral_highdose", "inject", "contaminated_einject_multimineral", null,
                    MedicationType.MULTIMINERAL, Form.HIGH_DOSE_INJECTION);

    public static final RegistryObject<Item> COMPLETE_SUPPLEMENT_POWDER =
            medication("complete_supplement_powder", MedicationType.MULTIVITAMIN_MINERAL, Form.POWDER);
    public static final RegistryObject<Item> COMPLETE_SUPPLEMENT_BOTTLE =
            medication("complete_supplement_bottle", MedicationType.MULTIVITAMIN_MINERAL, Form.BOTTLE);
    public static final RegistryObject<Item> COMPLETE_SUPPLEMENT_INJECTIONBOTTLE =
            medication("complete_supplement_injectionbottle", MedicationType.MULTIVITAMIN_MINERAL, Form.INJECTION);
    public static final RegistryObject<Item> COMPLETE_SUPPLEMENT_HIGHDOSE =
            geoMedication("complete_supplement_highdose", "inject", "einject_complete_supplement", null,
                    MedicationType.MULTIVITAMIN_MINERAL, Form.HIGH_DOSE_INJECTION);
    public static final RegistryObject<Item> CONTAMINATED_COMPLETE_SUPPLEMENT_HIGHDOSE =
            geoMedication("contaminated_complete_supplement_highdose", "inject", "contaminated_einject_complete_supplement", null,
                    MedicationType.MULTIVITAMIN_MINERAL, Form.HIGH_DOSE_INJECTION);

    // ------------------------------------------------------------------
    // IN-GAME: pre-filled syringes (one dose, then an empty syringe).
    //
    // Every entry below is a single-use dose: right-click injects one treatment of the
    // substance's class (MedicationBehaviour.deliver routes it through the disease engine),
    // and the empty container that replaces it is EMPTYHIGHDOSESYRINGE (see
    // MedicationBehaviour.emptyVariant for the one Form -> empty mapping).
    //
    // All of them share the inject geo shape; what distinguishes one syringe from
    // another is the texture and the MedicationType.
    //
    // ABOUT THE CONTAMINATED PAIRS: a contaminated variant carries the same substance
    // and the same delivery as its clean twin — the difference is the art (dirty
    // bench leftover). Nothing in the current wiring makes an injection from a
    // contaminated syringe riskier than a clean one; the typed substances still work.
    // Fester Blocker is the exception: no MedicationType is defined for it yet, so
    // its syringes are null-type (no pharmacology — the honest no-op) until that
    // substance exists.
    // ------------------------------------------------------------------
    // Geo-model medications (GeckoLib icons).
    // ANTIBIOTIC syringe (single-dose): full-strength broad-spectrum antibiotic, as
    // the injection-bottle form below is by the dose. One use, then an empty syringe.
    public static final RegistryObject<Item> BROADSPECTRUMANTIBIOTICSSYRINGE =
            geoMedication("broadspectrumantibioticssyringe", "inject", "broad-spectrum_antibiotics", "inject",
                    MedicationType.BROAD_SPECTRUM_ANTIBIOTIC, Form.SYRINGE);
    public static final RegistryObject<Item> COLDRESIST =
            geoMedication("coldresist", "bottle", "bottle7", null, MedicationType.COLDRESIST, Form.BOTTLE);
    // CONTAMINATED antibiotic syringe: same substance, same answer, dirty art.
    public static final RegistryObject<Item> CONTAMINATED_BROADSPECTRUMANTIBIOTICSSYRINGE =
            geoMedication("contaminated_broadspectrumantibioticssyringe", "inject", "broad-spectrum_antibiotics_2", null,
                    MedicationType.BROAD_SPECTRUM_ANTIBIOTIC, Form.SYRINGE);
    // (See the block comment above: no MedicationType yet, so this delivers nothing.)
    public static final RegistryObject<Item> CONTAMINATEDFESTERBLOCKERSPRINGE =
            geoMedication("contaminatedfesterblockerspringe", "inject", "radiation2", null,
                    MedicationType.POTASSIUM_IODIDE, Form.SYRINGE);
    // CONTAMINATED antiviral syringe (ribavirin) — one dose, same as the clean twin.
    public static final RegistryObject<Item> CONTAMINATEDRIBAVIRINSYRINGES =
            geoMedication("contaminatedribavirinsyringes", "inject", "inject2.5", null, MedicationType.RIBAVIRIN, Form.SYRINGE);
    // The zombification cure: derived antiserum in a syringe. Shares the ribavirin inject geo
    // with its own brown recolour (inject_zombicide); the contaminated variant is what a
    // dirty bench leaves behind — same pattern as the ribavirin pair.
    //
    // IN-GAME ROLE: the ANTIDOTE arm — the only substance that reaches the Core-side
    // zombification clock (MedicationBehaviour.deliver routes it through cureZombification);
    // a bare engine treat would not stop the turn. Crafted from zombified flesh powder +
    // an EMPTYHIGHDOSESYRINGE + a glass bottle (recipe zombicideantiserumsyringe.json).
    public static final RegistryObject<Item> ZOMBICIDEANTISERUMSYRINGE =
            geoMedication("zombicideantiserumsyringe", "inject", "inject_zombicide", null,
                    MedicationType.ZOMBICIDE_ANTISERUM, Form.SYRINGE);
    // CONTAMINATED antiserum: same substance, same answer, dirty art.
    public static final RegistryObject<Item> CONTAMINATEDZOMBICIDESYRINGES =
            geoMedication("contaminatedzombicidesyringes", "inject", "inject_zombicide2", null,
                    MedicationType.ZOMBICIDE_ANTISERUM, Form.SYRINGE);
    // The antiserum in injection-bottle form, same sprite pattern as ribavirininjection.
    public static final RegistryObject<Item> ZOMBICIDEANTISERUMINJECTION =
            medication("zombicideantiseruminjection", MedicationType.ZOMBICIDE_ANTISERUM, Form.INJECTION);
    public static final RegistryObject<Item> DEXTROMETHORPHANBOTTLE =
            geoMedication("dextromethorphanbottle", "bottle", "bottle2", null, MedicationType.DEXTROMETHORPHAN, Form.BOTTLE);
    public static final RegistryObject<Item> FESTERBLOCKERSPRINGE =
            geoMedication("festerblockerspringe", "inject", "radiation", null,
                    MedicationType.POTASSIUM_IODIDE, Form.SYRINGE);
    // THE DRAIN HUB: the empty variant every spent syringe/injection leaves behind
    // (see MedicationBehaviour.emptyVariant). Three consumers feed it or feed FROM it:
    // 1. sterile-refill — smelting `contaminatedsyringes` yields this (recipe
    //    highdosesyringe_from_contaminatedsyringes.json);
    // 2. antiserum craft — zombified flesh powder + this + a glass bottle = the cure
    //    (recipe zombicideantiserumsyringe.json);
    // 3. the coagulant draw — holding this with a filled coagulant bottle in the off
    //    hand pulls one bottle dose into the syringe (DrawHighDoseSyringeItem).
    // Nothing consumes it silently: every path out of it returns a filled item in your hands.
    public static final RegistryObject<Item> EMPTYHIGHDOSESYRINGE =
            instinct("emptyhighdosesyringe", () -> new DrawHighDoseSyringeItem(
                    new Item.Properties().stacksTo(1), "inject", "einject", "inject", null));
    public static final RegistryObject<Item> IBUPROFENBOTTLE =
            geoMedication("ibuprofenbottle", "bottle", "bottle3", null, MedicationType.IBUPROFEN, Form.BOTTLE);
    public static final RegistryObject<Item> LAMIVUDINEBOTTLES =
            geoMedication("lamivudinebottles", "bottle", "bottle4", null, MedicationType.LAMIVUDINE, Form.BOTTLE);
    public static final RegistryObject<Item> LMAOBINHIBITORBOTTLE =
            geoMedication("lmaobinhibitorbottle", "bottle", "bottle5", null, MedicationType.MAO_B_INHIBITOR, Form.BOTTLE);
    // The two generic empty containers are INERT items, not medications: a drained bottle has
    // no pharmacology and must not route through MedicationBehaviour — an empty form mapped to
    // itself would shrink-and-restock forever. They exist to be produced by the drain swap, to
    // accept a refill, and to sit in a machine slot; nothing more.
    public static final RegistryObject<Item> EMPTYMEDICINEBOTTLE =
            geoItem("emptymedicinebottle", "bottle", "bottle", "bottle");
    // The surgery-system anaesthetic. Upstream it fed the surgery blocks; until the
    // hospital-content phase wires those, this delivers as the SEDATIVE it is —
    // SYMPTOMATIC via the engine, an anaesthetic in name that calms nothing yet.
    public static final RegistryObject<Item> NEROUSSEDATIVE =
            geoMedication("neroussedative", "oral", "oralnerous", null,
                    MedicationType.NEROUS_SEDATIVE, Form.ORAL_LIQUID);
    public static final RegistryObject<Item> EMPTYORALLIQUIDBOTTLE =
            geoItem("emptyoralliquidbottle", "oral", "eoral", null);
    public static final RegistryObject<Item> REFRESHINGCANDYBOTTLE =
            geoMedication("refreshingcandybottle", "bottle", "bottle6", null, MedicationType.REFRESHING_CANDY, Form.BOTTLE);
    public static final RegistryObject<Item> RIBAVIRINSYRINGE =
            geoMedication("ribavirinsyringe", "inject", "inject2", null, MedicationType.RIBAVIRIN, Form.SYRINGE);
    public static final RegistryObject<Item> TARGETAGENT =
            geoMedication("targetagent", "oral", "oral", "oral", MedicationType.TARGET_AGENT, Form.ORAL_LIQUID);
    // Asset-complete medications (previously unregistered)
    // Target-protein agent — the protoplasm pipeline's downstream drug.
    // (The duplicate pill batch is gone: painkiller_pill and analgesic delivered the same
    // PARACETAMOL tablet as two items, and antibiotic_capsule duplicated the antibiotics
    // tablet — both were inventory clutter, so ibuprofen is now the mod's only analgesic
    // and the broad-spectrum antibiotic has one oral form, the antibiotics tablet.
    // Albendazole antiparasitic: the ORAL liquid bottle. Four doses in the bottle (NBT),
    // then it drains into EMPTYMEDICINEBOTTLE — a bottle worth refilling, not trash.
    public static final RegistryObject<Item> METRONIDAZOLE_ORALLIQUIDBOTTLE =
            geoMedication("metronidazole_oralliquidbottle", "oral", "metronidazoleeoral", null,
                    MedicationType.METRONIDAZOLE, Form.ORAL_LIQUID);
    // Metronidazole, HIGH-DOSE syringe form: the parasite course in one big hit.
    public static final RegistryObject<Item> METRONIDAZOLE_HIGHDOSESYRINGE =
            geoMedication("metronidazole_highdosesyringe", "inject", "inject_metronidazole", null,
                    MedicationType.METRONIDAZOLE, Form.HIGH_DOSE_INJECTION);
    // Dirty-bench counterpart of the metronidazole high-dose syringe: same substance,
    // same delivery, different art (see the syringe block comment above).
    public static final RegistryObject<Item> CONTAMINATED_METRONIDAZOLE_HIGHDOSESYRINGE =
            geoMedication("contaminated_metronidazole_highdosesyringe", "inject", "inject_metronidazole", null,
                    MedicationType.METRONIDAZOLE, Form.HIGH_DOSE_INJECTION);
    public static final RegistryObject<Item> ANTIBIOTICS =
            medication("antibiotics", MedicationType.BROAD_SPECTRUM_ANTIBIOTIC, Form.TABLET);

    // High-dose syringe geo items: the emergency/opioid sub-family. Registered as
    // Form.SYRINGE (single-dose strings) even though the ids say "highdosesyringe";
    // either form drains into EMPTYHIGHDOSESYRINGE, so the drained container is the
    // same item the metronidazole high-dose family and the coagulant pipeline share.
    //
    // NOTE the naming tension this section carries: "highdosesyringe" is upstream's
    // id vocabulary, Form.HIGH_DOSE_INJECTION exists as a form, and only the
    // metronidazole entries actually use that form today. The drain behaviour does
    // not care — both forms map to the same empty — so the two vocabularies coexist
    // until a reason to merge them shows up.
    // OPIOID pain relief: morphine, one dose, symptomatic class (relieves the
    // presentation; cannot cure — see MedicationType.treatmentClass()).
    public static final RegistryObject<Item> MORPHINE_HIGHDOSESYRINGE =
            geoMedication("morphine_highdosesyringe", "inject", "inject_morphine", null,
                    MedicationType.MORPHINE, Form.SYRINGE);
    // Dirty-bench morphine: same substance, same answer, different art.
    public static final RegistryObject<Item> CONTAMINATED_MORPHINE_HIGHDOSESYRINGE =
            geoMedication("contaminated_morphine_highdosesyringe", "inject", "inject_morphine", null,
                    MedicationType.MORPHINE, Form.SYRINGE);
    // EMERGENCY stimulant: adrenaline, one dose — the cardiac-arrest shot.
    public static final RegistryObject<Item> ADRENALINE_HIGHDOSESYRINGE =
            geoMedication("adrenaline_highdosesyringe", "inject", "inject_adrenaline", null,
                    MedicationType.ADRENALINE, Form.SYRINGE);
    // Dirty-bench adrenaline: same substance, same answer, different art.
    public static final RegistryObject<Item> CONTAMINATED_ADRENALINE_HIGHDOSESYRINGE =
            geoMedication("contaminated_adrenaline_highdosesyringe", "inject", "inject_adrenaline", null,
                    MedicationType.ADRENALINE, Form.SYRINGE);


    // ---------------------------------------------------------------------
    // Staged items: registered and visible, but not yet functional.
    //
    // Upstream's reagents, empties and instruments. Every model and lang key already exists
    // and resolves, so registering them is purely mechanical and makes the ported content
    // reachable.
    //
    // They live in their own "not yet working" tab rather than being mixed in with the working
    // content. That is deliberate: an item you can pick up but cannot use is incomplete content,
    // and burying that in the main tab would misrepresent what the mod does. As each item gains
    // behaviour, move it — one line here plus one in ModTabs — into the working tab.
    //
    // Naming mirrors upstream exactly (including the misspelled
    // `contaminatedfesterblockerspringe` and the `springe` suffix) so the
    // lang keys stay valid and the namespace rewrite stays reversible.
    // ---------------------------------------------------------------------
    // Asset-complete but previously unregistered. Staged: drawing/filling a syringe is not built
    // yet (it belongs with the blood-taking needle and the samples), so it is registered inert.
    public static final RegistryObject<Item> BLOODSAMPLES = staged("bloodsamples");
    // (The anticoagulant is no longer staged: it is the injection-bottle counterpart of
    // clotting_agent, wired through the coagulant pipeline above.)
    public static final RegistryObject<BloodTakingNeedleItem> BLOODTAKINGNEEDLE =
            REGISTRY.register("bloodtakingneedle",
                    () -> new BloodTakingNeedleItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> BREATHMASK_HELMET = staged("breathmask_helmet");
    public static final RegistryObject<Item> CAN = staged("can");
    public static final RegistryObject<Item> CONTAMINATEDSYRINGES =
            geoItem("contaminatedsyringes", "inject", "broken", null);
    public static final RegistryObject<Item> DP = staged("dp");
    // The empty injection bottle: what an INJECTION-form medication leaves behind
    // (MedicationBehaviour.emptyVariant), and what the coagulant bottles drain into
    // when their last dose is drawn (DrawHighDoseSyringeItem / FilledCoagulantBottleItem).
    // Still staged-inert: no refill behaviour of its own yet.
    public static final RegistryObject<Item> EMPTYINJECTIONBOTTLE = staged("emptyinjectionbottle");
    // The empty tube: drains from TUB/TUBE-form medications when those substances exist.
    // Still staged-inert for the same reason.
    public static final RegistryObject<Item> EMPTYTUBE = staged("emptytube");
    public static final RegistryObject<Item> ENERGYCAN = staged("energycan");
    public static final RegistryObject<Item> LARGETOOLKIT = staged("largetoolkit");
    public static final RegistryObject<Item> OPENEDENERGYCAN = staged("openedenergycan");
    public static final RegistryObject<Item> PROTOPLASMOF_ANTIBIOTIC = staged("protoplasmof_antibiotic");
    public static final RegistryObject<Item> PROTOPLASMOFBLOCKER = staged("protoplasmofblocker");
    public static final RegistryObject<Item> PROTOPLASMOFLUNGPURIFYING = staged("protoplasmoflungpurifying");
    public static final RegistryObject<Item> PROTOPLASMOFTARGETPROTEIN = staged("protoplasmoftargetprotein");
    public static final RegistryObject<Item> STATEDETECTOR =
            geoItem("statedetector", "statedetector", "statedetector0", "statedetector");
    public static final RegistryObject<Item> SURGICALINSTRUMENTS =
            geoItem("surgicalinstruments", "surg", "surg", "surg");

    // --- 5 protoplasm buckets ---
    public static final RegistryObject<Item> P_ANTIBIOTIC_BUCKET = bucket("p_antibiotic_bucket", ModFluids.P_ANTIBIOTIC);
    public static final RegistryObject<Item> PLUNGPURIFYING_BUCKET = bucket("plungpurifying_bucket", ModFluids.PLUNGPURIFYING);
    public static final RegistryObject<Item> PNEROUS_BUCKET = bucket("pnerous_bucket", ModFluids.PNEROUS);
    public static final RegistryObject<Item> PROTOPLASMBLOCKER_BUCKET = bucket("protoplasmblocker_bucket", ModFluids.PROTOPLASMBLOCKER);
    public static final RegistryObject<Item> PTARGETPROTEIN_BUCKET = bucket("ptargetprotein_bucket", ModFluids.PTARGETPROTEIN);

    // --- 3 supplement-solution buckets ---
    //
    // The fluid stage of the supplement injections, on the coagulant pattern: the
    // substance dissolved for pouring. Bucket art needs none — the forge
    // fluid_container bucket model renders the fluid itself (see models/item/p_antibiotic_bucket
    // for the loader form). <fluid>_bucket item names keep ModItems.bucket(name)'s
    // auto-resolution working, so ModFluids can use the generic props helper.
    public static final RegistryObject<Item> MULTIVITAMIN_BUCKET =
            bucket("multivitamin_bucket", ModFluids.MULTIVITAMIN);
    public static final RegistryObject<Item> MULTIMINERAL_BUCKET =
            bucket("multimineral_bucket", ModFluids.MULTIMINERAL);
    public static final RegistryObject<Item> COMPLETE_SUPPLEMENT_BUCKET =
            bucket("complete_supplement_bucket", ModFluids.COMPLETE_SUPPLEMENT);

    // --- purified water bucket ---
    //
    // The bucket renders the fluid itself through Forge's fluid-container model, so the
    // lighter `tintcolor` on the block texture is what gives it its distinct shade.
    public static final RegistryObject<Item> PURIFIED_WATER_BUCKET =
            bucket("purified_water_bucket", ModFluids.PURIFIED_WATER);

    // --- purified water bottle ---
    //
    // Drinkable purified water in a vanilla-style potion bottle. Hydration/purity is applied by
    // the drink hook on use-finish (DrinkEffects/ThirstEvents); this item provides bottle use.
    public static final RegistryObject<Item> PURIFIED_WATER_BOTTLE =
            REGISTRY.register("purified_water_bottle",
                    () -> new com.haephestus.immersiveHealth.content.instinct.PurifiedWaterBottleItem());

    // --- dirty/contaminated water bottle ---
    // Mod-owned water bottle (replaces vanilla water potion for drawn water). Must be boiled.
    public static final RegistryObject<Item> WATER_BOTTLE =
            REGISTRY.register("water_bottle",
                    () -> new com.haephestus.immersiveHealth.content.instinct.WaterBottleItem());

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
     * Resolves a coagulant solution bucket by the <em>field</em> name for
     * {@link com.haephestus.immersiveHealth.content.ModFluids}' bucket supplier. The coagulant
     * buckets live under pipeline names (<code>procoagulant_solution</code>), not the
     * {@code <fluid>_bucket} convention the five protoplasm buckets follow, so they cannot go
     * through the name lookup in {@link #bucket(String)}.
     */
    public static Item coagulantSolution(String field) {
        return switch (field) {
            case "PROCOAGULANT_SOLUTION" -> PROCOAGULANT_SOLUTION.get();
            case "ANTICOAGULANT_SOLUTION" -> ANTICOAGULANT_SOLUTION.get();
            default -> throw new IllegalArgumentException("unknown coagulant solution: " + field);
        };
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
