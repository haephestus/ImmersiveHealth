package com.haephestus.immersiveHealth.client.renderer;

import com.haephestus.immersiveHealth.client.model.IHGeoModel;
import com.haephestus.immersiveHealth.content.IHGeoBlock;
import com.haephestus.immersiveHealth.content.IHGeoBlockEntity;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client renderer for the 7 GeckoLib-rendered blocks.
 *
 * <p>This is the only reason those 7 blocks are visible at all. Their blockstates resolve to
 * a {@code builtin/entity} model with no geometry (see {@link IHGeoBlockEntity}), so without
 * a renderer they occupy space and draw nothing.
 *
 * <p><b>Why a cache of models, and why {@code getGeoModel()} is the hook.</b>
 * {@link DefaultedBlockGeoModel#subtype()} takes no arguments — the geo name is fixed when
 * the model is constructed — and {@code GeoBlockRenderer.model} is {@code protected final},
 * so it cannot be swapped per frame. The one mutable dispatch point is
 * {@link #getGeoModel()}, which the base class calls on every render. This renderer
 * therefore holds one model instance per (geo, texture) pair and returns the right one based
 * on the block currently being drawn. A single shared model would render all 7 as whichever
 * geo happened to be built first.
 *
 * <p><b>Why the geo name lives on the block rather than the registry name.</b> They
 * genuinely differ: the examination table is {@code scan}, the medical box is
 * {@code medibox}, the health analyzer is {@code healthbox}, and the anti-collision box is
 * {@code collisionbox} with texture {@code antibox}. Read out of the upstream jar's
 * {@code *DisplayModel} classes per D-021 — a wrong value renders silently as a valid model
 * of the wrong object, which is far harder to notice than a missing one.
 *
 * <p><b>Generic over the entity so it also serves the two container boxes.</b> The storage
 * boxes use {@link com.haephestus.immersiveHealth.content.IHContainerBlockEntity}, a
 * subclass of {@link IHGeoBlockEntity}, and the dispatch below only reads the block, so both
 * {@code ModBlockEntities.IH_GEO} and {@code ModBlockEntities.IH_CONTAINER} register this
 * same renderer.
 *
 * <p><b>Known gap, deliberately not papered over.</b> The grinder's {@code blockstate=1}
 * variant points at {@code block/grinder_blockstate_0}, a real cube model rather than the
 * empty particle placeholder. If that variant were ever reached, this renderer would draw
 * the geo on top of the cube and the block would render as two overlapping geometries.
 * {@code GeoBlockRenderer} in GeckoLib 4.4 exposes no per-state skip hook, so the fix has
 * to happen wherever the variant is set.
 *
 * <p>It is not reachable today: blocks are inert (D-020), the variant defaults to 0, and
 * nothing in this mod writes it. {@link IHGeoBlock#rendersGeo} exists so that whoever
 * gives the grinder behaviour has the predicate in front of them.
 */
public class IHGeoBlockRenderer<T extends IHGeoBlockEntity> extends GeoBlockRenderer<T> {

    /** geo + "|" + texture -> model, built lazily on first render of that pair. */
    private static final Map<String, IHGeoModel> MODELS = new ConcurrentHashMap<>();

    @SuppressWarnings("unchecked")
    public IHGeoBlockRenderer(BlockEntityRendererProvider.Context context) {
        // The superclass constructor requires a model. The real one is selected per block
        // in getGeoModel(); this one is never used to draw anything. The model itself is
        // over IHGeoBlockEntity, but every subtype shares its resolution, so the cast to
        // the type variable is safe.
        super((GeoModel<T>) new IHGeoModel("healthbox", "healthbox"));
    }

    @Override
    @SuppressWarnings("unchecked")
    public GeoModel<T> getGeoModel() {
        if (animatable != null
                && animatable.getBlockState().getBlock() instanceof IHGeoBlock block) {
            return (GeoModel<T>) modelFor(block.getGeo(), block.getTexture());
        }
        return (GeoModel<T>) modelFor("healthbox", "healthbox");
    }

    /**
     * Geo and texture are cached together because neither is derivable from the other or
     * from the block's registry name.
     */
    private static IHGeoModel modelFor(String geo, String texture) {
        return MODELS.computeIfAbsent(geo + "|" + texture, key -> new IHGeoModel(geo, texture));
    }
}