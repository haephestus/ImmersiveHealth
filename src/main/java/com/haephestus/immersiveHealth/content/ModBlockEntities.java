package com.haephestus.immersiveHealth.content;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Block entities for the 7 GeckoLib-rendered blocks.
 *
 * <p>There is exactly one block entity type for all 7, not 7 types. The geo file the
 * renderer needs is on the block ({@link IHGeoBlock#getGeo()}), so the entity itself is
 * identical across all 7 — an {@code open} flag and an animation cache. Splitting it
 * into 7 types would add 6 classes that are byte-for-byte the same and would have to be
 * registered in a renderer table 7 times over.
 *
 * <p>The valid blocks are listed explicitly rather than collected into a list as a side
 * effect of registration. An implicit list made the type's contents depend on register
 * order, so it read as "every geo block" while actually meaning "whatever the mutable
 * list happened to contain at this point".
 */
public final class ModBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> REGISTRY =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, ImmersiveHealthIds.MOD_ID);

    /**
     * The seven blocks that render through GeckoLib.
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
                ModBlocks.EXTRACTOR.get(),
                ModBlocks.GRINDER.get(),
                ModBlocks.HEALTHANALYZER.get(),
                ModBlocks.MEDICALANTICOLLISIONBOX.get(),
                ModBlocks.MEDICALBOX.get(),
                ModBlocks.PATHOLOGICALEXAMINATIONTABLE.get(),
                ModBlocks.PURIFYBOX.get(),
        };
    }

    public static final RegistryObject<BlockEntityType<IHGeoBlockEntity>> IH_GEO = REGISTRY.register(
            "ih_geo",
            () -> BlockEntityType.Builder.of(
                            (pos, state) -> new IHGeoBlockEntity(ModBlockEntities.IH_GEO.get(), pos, state),
                            geoBlocks())
                    .build(null));

    private ModBlockEntities() {
    }

    public static void register(IEventBus bus) {
        REGISTRY.register(bus);
    }
}
