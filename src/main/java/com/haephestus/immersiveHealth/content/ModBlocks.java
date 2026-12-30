package com.haephestus.immersiveHealth.content;


import com.haephestus.immersiveHealth.client.menu.BloodPanelMenuFactory;
import com.haephestus.immersiveHealth.client.menu.ContainerMenuFactory;
import com.haephestus.immersiveHealth.client.menu.DiseaseBoardMenuFactory;
import com.haephestus.immersiveHealth.client.menu.MachineLayouts;
import com.haephestus.immersiveHealth.client.menu.NutrientMenuFactory;
import com.haephestus.immersiveHealth.client.menu.StorageMenuFactory;
import com.haephestus.immersiveHealth.content.IHBlock.VariantSpec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.HashMap;
import java.util.Map;

/**
 * The 19 Health &amp; Disease blocks, registered under their upstream names.
 *
 * <p><b>Provenance and licence.</b> Health &amp; Disease (JEDIGD) is MIT licensed, so the
 * models, textures and geo files are reusable with attribution; NOTICE in this repo credits
 * it and MCreator. What is NOT reused is the MCreator-generated Java — upstream is 720
 * {@code *Procedure} classes that keep block state in raw NBT with no capability layer.
 * Copying that in would create a second state model racing {@code capabilities/Injury} for
 * the same facts, which is what D-011 and D-022 rejected. So: assets across, logic
 * reimplemented.
 *
 * <p><b>The asset tree is extracted mechanically.</b> Per D-021 nothing in this file was
 * typed by hand from memory — the geo, texture and animation names below were read out of
 * the upstream jar's {@code block/model/*DisplayModel} classes and the variant counts out of
 * the blockstate files, then verified by resolving the whole graph. The previous version of
 * this file asserted in prose that its values had been "extracted from the binary, not
 * guessed" and then shipped five geo files that do not exist upstream at all.
 *
 * <p><b>12 vanilla blocks, 7 geo blocks.</b> The split is load-bearing, not stylistic. The
 * 12 resolve to real Blockbench geometry and render through vanilla. The 7 resolve to
 * {@code builtin/entity} placeholders with no geometry, whose shape exists only in
 * {@code .geo.json} and is drawn by a {@code GeoBlockRenderer} on a block entity.
 * Registering a geo block as a plain {@link IHBlock} gives an invisible block with a working
 * collision box; the reverse gives a visible block with a needless block entity.
 *
 * <p><b>Most blocks are inert.</b> Every block here places, faces, breaks and drops. Ten open a
 * screen: the pathological examination table (zero-slot blood panel), the health analyzer
 * (zero-slot nutrition panel), the disease information board (zero-slot registry reference), the
 * two storage boxes (real slot inventories held on a block entity, per D-011), and the five
 * machines — extractor, thickener, purifier box, thermostatic holder (tube) and implant chair —
 * each a real slot inventory whose process overlays are unbuilt (D-056). The rest neither hold an
 * inventory nor process anything — see D-020, whose hold the zero-slot and storage screens
 * satisfy, and D-053/D-056, which record why the container screens are outside its stated
 * condition rather than an exception to it. The {@code blockstate} variant property exists so the
 * upstream model variants resolve; nothing in this mod changes it yet.
 */
public final class ModBlocks {

    public static final DeferredRegister<Block> REGISTRY =
            com.haephestus.immersivecore.registry.ImmersiveIds.register(ImmersiveHealthIds.MOD_ID, ForgeRegistries.BLOCKS);

    /** Fluid name -&gt; its LiquidBlock, for {@link ModFluids}' {@code .block(...)} supplier. */
    private static final Map<String, LiquidBlock> LIQUID_BLOCKS = new HashMap<>();

    // ---------------------------------------------------------------------
    // Property presets
    // ---------------------------------------------------------------------

    /**
     * Machine casing: metal, needs a tool to harvest.
     *
     * <p><b>{@code noOcclusion()} is load-bearing here, not cosmetic.</b> Three blocks share
     * this preset — {@code atomizing}, {@code thickener}, and {@code canblock} — but only
     * the first two are full cubes. {@code canblock}'s model ({@code custom/can}) is a
     * slab occupying y=0..3.9 out of a 16px cell, and {@code disease_information_board}'s
     * ({@code custom/info}) is a thin panel inset to x=1..16, z=11..16. Neither fills its
     * cell. Without {@code noOcclusion()} the block declares itself a full occluder, so
     * placing a second one beside it hides the neighbour's adjacent face against empty
     * space and you see straight through into the cell interior. It only reproduces with
     * two blocks adjacent, which is why it is invisible when testing a single placement.
     */
    private static BlockBehaviour.Properties machineProps() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL)
                .strength(3.0f, 6.0f)
                .sound(SoundType.METAL)
                .requiresCorrectToolForDrops()
                .noOcclusion();
    }

    /** Glass tanks and tubing: see-through, no occluder face. */
    private static BlockBehaviour.Properties glassTankProps() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.TERRACOTTA_WHITE)
                .strength(1.5f, 3.0f)
                .sound(SoundType.GLASS)
                .noOcclusion();
    }

    /** Seats: no occluder face, wooden. */
    private static BlockBehaviour.Properties seatProps() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.WOOD)
                .strength(2.0f, 4.0f)
                .sound(SoundType.WOOD)
                .noOcclusion();
    }

    // ---------------------------------------------------------------------
    // 10 vanilla blocks: facing only, one model each
    //
    // Three of these now hold an inventory and open a screen (see VanillaContainerBlock):
    // the thickener, the thermostatic holder (tube) and the implant chair. The implant chair
    // upstream never opened its ChairboxMenu — its block ran a sit procedure — so the screen
    // and its 25-slot tile were dead; this port wires the block to the menu instead. See D-056.
    // ---------------------------------------------------------------------
    public static final RegistryObject<Block> ATOMIZING = REGISTRY.register("atomizing",
            () -> new IHBlock(machineProps()));
    public static final RegistryObject<Block> DISEASE_INFORMATION_BOARD =
            REGISTRY.register("disease_information_board",
                    () -> new IHBlock(machineProps(), DiseaseBoardMenuFactory::maybeCreate));
    public static final RegistryObject<Block> IMPLANTCHAIR =
            REGISTRY.register("implantchair", () -> new VanillaContainerBlock(seatProps(),
                    VariantSpec.NONE, 25,
                    ContainerMenuFactory.factory(() -> MenuTypes.CHAIRBOX_MENU.get(),
                            MachineLayouts.CHAIRBOX)));
    public static final RegistryObject<Block> THICKENER =
            REGISTRY.register("thickener", () -> new VanillaContainerBlock(machineProps(),
                    VariantSpec.NONE, 4,
                    ContainerMenuFactory.factory(() -> MenuTypes.THICKENER_MENU.get(),
                            MachineLayouts.THICKENER)));

    // ---------------------------------------------------------------------
    // 4 vanilla blocks with model variants
    //
    // The variant count is the number of models upstream's blockstate file selects
    // between, which is not something to be guessed: medicinetank has six and
    // thermostaticholder has nine, and a block whose blockstate file names a
    // `blockstate` property the block does not have resolves no variants at all.
    // ---------------------------------------------------------------------
    public static final RegistryObject<Block> CANBLOCK = REGISTRY.register("canblock",
            () -> new IHBlock(machineProps(), VariantSpec.of(2)));
    public static final RegistryObject<Block> MEDICINETANK = REGISTRY.register("medicinetank",
            () -> new IHBlock(glassTankProps(), VariantSpec.of(6)));
    public static final RegistryObject<Block> THERMOSTATICHOOLDER = REGISTRY.register("thermostaticholder",
            () -> new VanillaContainerBlock(glassTankProps(), VariantSpec.of(9), 8,
                    ContainerMenuFactory.factory(() -> MenuTypes.TUBE_MENU.get(),
                            MachineLayouts.TUBE)));

    // ---------------------------------------------------------------------
    // 5 protoplasm fluids — LiquidBlocks, not ordinary blocks
    //
    // Their blockstates carry a single empty variant and a geometry-free model with
    // only a `particle` texture, because the fluid renderer draws them and the
    // blockstate model is never used. See ModFluids for why the first content pass
    // rendering these as plain blocks was the single worst rendering defect.
    // ---------------------------------------------------------------------
    public static final RegistryObject<Block> P_ANTIBIOTIC = liquid("p_antibiotic", ModFluids.P_ANTIBIOTIC);
    public static final RegistryObject<Block> PLUNGPURIFYING = liquid("plungpurifying", ModFluids.PLUNGPURIFYING);
    public static final RegistryObject<Block> PNEROUS = liquid("pnerous", ModFluids.PNEROUS);
    public static final RegistryObject<Block> PROTOPLASMBLOCKER = liquid("protoplasmblocker", ModFluids.PROTOPLASMBLOCKER);
    public static final RegistryObject<Block> PTARGETPROTEIN = liquid("ptargetprotein", ModFluids.PTARGETPROTEIN);
    // The two coagulation-drug fluids get the same LiquidBlock treatment: they are the
    // pipeline's fluid stage, spillable and re-pickupable like any vanilla liquid.
    public static final RegistryObject<Block> PROCOAGULANT = liquid("procoagulant", ModFluids.PROCOAGULANT);
    public static final RegistryObject<Block> ANTICOAGULANT = liquid("anticoagulant", ModFluids.ANTICOAGULANT);
    // The three supplement solutions, same LiquidBlock treatment: spillable, re-pickupable.
    public static final RegistryObject<Block> MULTIVITAMIN = liquid("multivitamin", ModFluids.MULTIVITAMIN);
    public static final RegistryObject<Block> MULTIMINERAL = liquid("multimineral", ModFluids.MULTIMINERAL);
    public static final RegistryObject<Block> COMPLETE_SUPPLEMENT = liquid("complete_supplement", ModFluids.COMPLETE_SUPPLEMENT);

    // Plain water: tinted lighter than vanilla via its block texture mcmeta
    // so purified water stands out from untreated.
    public static final RegistryObject<Block> PURIFIED_WATER = liquid("purified_water", ModFluids.PURIFIED_WATER);

    // ---------------------------------------------------------------------
    // 7 GeckoLib-geometry blocks
    //
    // Three columns, none of which is the block name and none of which is derivable
    // from it. All read out of the upstream *DisplayModel classes per D-021.
    //
    //   geo     the .geo.json file
    //   texture  the texture; not always the geo name either (the anti-collision box
    //            is geo `collisionbox` but texture `antibox`)
    //   anim    which of the three upstream animation slots this block actually has:
    //            0 = idle loop, 1 = open, 2 = close. Two of the seven ship only 0,
    //            five ship only 1 and 2. This is why the entity registers its
    //            controllers conditionally.
    //
    // `geoVariant` is the blockstate value that draws the geo model, or -1 for
    // "always". Only the grinder has a variant, and its variant 1 points at
    // {@code block/grinder_blockstate_0} — a real cube model — rather than the empty
    // particle placeholder. If the renderer drew geo for that variant too, the two
    // geometries would render on top of each other.
    // ---------------------------------------------------------------------
    public static final RegistryObject<IHContainerBlock> EXTRACTOR =
            containerGeo("extractor", VariantSpec.NONE, -1, "extractor", "extractor", null, "1", "2",
                    7, ContainerMenuFactory.factory(() -> MenuTypes.EXTRACT_MENU.get(),
                            MachineLayouts.EXTRACT));
    public static final RegistryObject<IHGeoBlock> GRINDER =
            geo("grinder", VariantSpec.of(2), 0, "powder", "powder", null, "1", "2");
    public static final RegistryObject<IHGeoBlock> HEALTHANALYZER =
            geo("healthanalyzer", VariantSpec.NONE, -1, "healthbox", "healthbox", "0", null, null,
                    NutrientMenuFactory::create);
    /**
     * The two storage boxes are {@link IHContainerBlock}, not plain {@link IHGeoBlock} — as are the
     * extractor above and the purifier box below:
     * they hold an inventory and open a slot menu, so they need the container entity
     * (D-011: inventory on the block entity, not raw NBT).
     *
     * <p>The slot counts are the box sizes from the upstream tile entities — 36 for the
     * anti-collision box, 9 for the medical box — and the shared {@code StorageMenu} is
     * parameterised by them. Registered with the empty-call fall-through menu factory so a
     * box without its block entity (should not happen in practice) does not consume the
     * click.
     */
    public static final RegistryObject<IHContainerBlock> MEDICALANTICOLLISIONBOX =
            containerGeo("medicalanticollisionbox", VariantSpec.NONE, -1, "collisionbox", "antibox",
                    null, "1", "2", 36, StorageMenuFactory::maybeCreate);
    public static final RegistryObject<IHContainerBlock> MEDICALBOX =
            containerGeo("medicalbox", VariantSpec.NONE, -1, "medibox", "medibox",
                    null, "1", "2", 9, StorageMenuFactory::maybeCreate);
    public static final RegistryObject<IHGeoBlock> PATHOLOGICALEXAMINATIONTABLE =
            geo("pathologicalexaminationtable", VariantSpec.NONE, -1, "scan", "scan", "0", null, null,
                    BloodPanelMenuFactory::maybeCreate);
    public static final RegistryObject<IHContainerBlock> PURIFYBOX =
            containerGeo("purifybox", VariantSpec.NONE, -1, "store", "store", null, "1", "2",
                    16, ContainerMenuFactory.factory(() -> MenuTypes.PURIFY_MENU.get(),
                            MachineLayouts.PURIFY));

    private static RegistryObject<IHGeoBlock> geo(String name, VariantSpec variant, int geoVariant,
                                             String geoFile, String texture,
                                             String idleAnimation, String openAnimation,
                                             String closeAnimation) {
        return geo(name, variant, geoVariant, geoFile, texture, idleAnimation, openAnimation,
                closeAnimation, null);
    }

    /**
     * The one overload that takes a {@link IHBlock.MenuFactory}.
     *
     * <p>Separate from the 8-argument form rather than an extra null on all seven call
     * sites: six blocks are inert on purpose, and making that the <em>default</em> instead
     * of a repeated {@code null} means a future block gets a screen by forgetting an
     * argument rather than by remembering one.
     */
    private static RegistryObject<IHGeoBlock> geo(String name, VariantSpec variant, int geoVariant,
                                             String geoFile, String texture,
                                             String idleAnimation, String openAnimation,
                                             String closeAnimation,
                                             IHBlock.MenuFactory menuFactory) {
        return REGISTRY.register(name, () -> new IHGeoBlock(machineProps(), variant,
                geoVariant, geoFile, texture, idleAnimation, openAnimation, closeAnimation,
                menuFactory));
    }

    /**
     * Same as {@link #geo} but produces a {@link IHContainerBlock}: a geo block that also
     * holds an inventory of the given size.
     */
    private static RegistryObject<IHContainerBlock> containerGeo(String name, VariantSpec variant,
                                                            int geoVariant, String geoFile,
                                                            String texture,
                                                            String idleAnimation,
                                                            String openAnimation,
                                                            String closeAnimation,
                                                            int containerSize,
                                                            IHBlock.MenuFactory menuFactory) {
        return REGISTRY.register(name, () -> new IHContainerBlock(machineProps(), variant,
                geoVariant, geoFile, texture, idleAnimation, openAnimation, closeAnimation,
                containerSize, menuFactory));
    }

    private static RegistryObject<Block> liquid(String name,
                                                net.minecraftforge.registries.RegistryObject<net.minecraft.world.level.material.Fluid> fluid) {
        return REGISTRY.register(name, () -> {
            // Deferred supplier, not fluid.get(): LiquidBlock must not resolve its fluid
            // until the block exists, and LiquidBlock wants a FlowingFluid, which
            // RegistryObject<Fluid> cannot promise statically.
            LiquidBlock block = new LiquidBlock(() -> ModFluids.sourceFluid(name), liquidProps());
            LIQUID_BLOCKS.put(name, block);
            return block;
        });
    }

    /**
     * LiquidBlock wants its own property set: no collision, no occlusion, and no
     * tool requirement — it is water, not a machine part.
     */
    private static BlockBehaviour.Properties liquidProps() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.WATER)
                .strength(100.0f)
                .noCollission()
                .noOcclusion()
                .sound(SoundType.EMPTY)
                .liquid()
                .replaceable();
    }

    /**
     * Resolves a fluid's block by name, for {@link ModFluids}' {@code .block(...)} supplier.
     * Called lazily at registry time, after every block has been registered.
     */
    public static LiquidBlock liquidBlock(String name) {
        LiquidBlock block = LIQUID_BLOCKS.get(name);
        if (block == null) {
            throw new IllegalStateException("no liquid block registered for " + name);
        }
        return block;
    }

    private ModBlocks() {
    }

    public static void register(IEventBus bus) {
        REGISTRY.register(bus);
    }
}