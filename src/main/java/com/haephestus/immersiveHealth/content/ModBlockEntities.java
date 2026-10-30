package com.haephestus.immersiveHealth.content;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Block entities for the GeckoLib-rendered blocks.
 *
 * <p><b>Why three types and not one per block.</b> The geo blocks that carry no inventory share
 * {@link IH_GEO}, because the geo file the renderer needs is on the block
 * ({@link IHGeoBlock#getGeo()}), leaving the entity itself identical — an {@code open}
 * flag and an animation cache. Splitting those into one type each would add classes that
 * are byte-for-byte the same. But the geo blocks that carry an inventory are not identical to them:
 * they also own a {@code NonNullList}, so they get {@link IH_CONTAINER}, a real container
 * entity — see {@link IHContainerBlockEntity} for why bolting an inventory onto the shared type was
 * rejected. And the three vanilla-model machines with inventories (thickener, thermostatic holder,
 * chair) have no geo at all, so they cannot use the geo container entity and get
 * {@link VANILLA_CONTAINER} with a plain {@link VanillaContainerBlockEntity}.
 *
 * <p>The valid blocks are listed explicitly rather than collected into a list as a side
 * effect of registration. An implicit list made the type's contents depend on register
 * order, so it read as "every geo block" while actually meaning "whatever the mutable
 * list happened to contain at this point". A block must appear in exactly one list —
 * {@code ModBlocks.MEDICALANTICOLLISIONBOX} / {@code MEDICALBOX} / {@code EXTRACTOR} /
 * {@code PURIFYBOX} return {@code IH_CONTAINER} entities and {@code THICKENER} /
 * {@code THERMOSTATICHOOLDER} / {@code IMPLANTCHAIR} return {@code VANILLA_CONTAINER} entities, so
 * listing any of them under {@code IH_GEO} as well would make two types both claim the same block.
 */
public final class ModBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> REGISTRY =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, ImmersiveHealthIds.MOD_ID);

    /**
     * The three render-only geo blocks whose model is drawn but which hold no inventory.
     *
     * <p>A method rather than a {@code static final} array on purpose. A field initializer
     * runs during class loading — before the block registry has fired — so every
     * {@code RegistryObject.get()} in it throws "Registry Object not present", and the
     * failure surfaces as an opaque {@code ExceptionInInitializerError} from whichever mod
     * constructor happened to touch this class first. Resolving the blocks inside a
     * supplier defers it to the registry event, when they exist.
     */
    private static Block[] geoBlocks() {
        return new Block[]{
                ModBlocks.GRINDER.get(),
                ModBlocks.HEALTHANALYZER.get(),
                ModBlocks.PATHOLOGICALEXAMINATIONTABLE.get(),
        };
    }

    /**
     * The geo blocks that hold an inventory: the two storage boxes, the extractor and the
     * purifier box. They share {@link IH_CONTAINER} because they share
     * {@link IHContainerBlockEntity} — a geo block entity that also owns a {@code NonNullList}.
     */
    private static Block[] containerBlocks() {
        return new Block[]{
                ModBlocks.MEDICALANTICOLLISIONBOX.get(),
                ModBlocks.MEDICALBOX.get(),
                ModBlocks.EXTRACTOR.get(),
                ModBlocks.PURIFYBOX.get(),
        };
    }

    /**
     * The vanilla-model machines that hold an inventory: the thickener, the thermostatic holder
     * (tube) and the implant chair. They share {@link VANILLA_CONTAINER} because their models are
     * ordinary JSON, so they cannot use the geo {@link IH_CONTAINER} entity.
     */
    private static Block[] vanillaContainerBlocks() {
        return new Block[]{
                ModBlocks.THICKENER.get(),
                ModBlocks.THERMOSTATICHOOLDER.get(),
                ModBlocks.IMPLANTCHAIR.get(),
        };
    }

    public static final RegistryObject<BlockEntityType<IHGeoBlockEntity>> IH_GEO = REGISTRY.register(
            "ih_geo",
            () -> BlockEntityType.Builder.of(
                            (pos, state) -> new IHGeoBlockEntity(ModBlockEntities.IH_GEO.get(), pos, state),
                            geoBlocks())
                    .build(null));

    public static final RegistryObject<BlockEntityType<IHContainerBlockEntity>> IH_CONTAINER =
            REGISTRY.register(
                    "ih_container",
                    () -> BlockEntityType.Builder.of(
                                    (pos, state) -> new IHContainerBlockEntity(
                                            ModBlockEntities.IH_CONTAINER.get(), pos, state),
                                    containerBlocks())
                            .build(null));

    /**
     * The vanilla-model container entities. Same purpose as {@link #IH_CONTAINER} — an inventory on
     * a block — but a plain {@code BlockEntity}, because these blocks have no GeckoLib geometry to
     * drive. See {@link VanillaContainerBlockEntity} for why the two types are not one.
     */
    public static final RegistryObject<BlockEntityType<VanillaContainerBlockEntity>> VANILLA_CONTAINER =
            REGISTRY.register(
                    "vanilla_container",
                    () -> BlockEntityType.Builder.of(
                                    (pos, state) -> new VanillaContainerBlockEntity(
                                            ModBlockEntities.VANILLA_CONTAINER.get(), pos, state),
                                    vanillaContainerBlocks())
                            .build(null));

    private ModBlockEntities() {
    }

    public static void register(IEventBus bus) {
        REGISTRY.register(bus);
    }
}
