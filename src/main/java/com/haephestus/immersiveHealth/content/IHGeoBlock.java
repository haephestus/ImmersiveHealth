package com.haephestus.immersiveHealth.content;

import net.minecraft.core.BlockPos;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Block shell for the 7 Health &amp; Disease blocks rendered by a
 * {@code GeoBlockRenderer}. See {@link IHGeoBlockEntity} for why these 7 differ from the
 * other 12.
 *
 * <p><b>The geo name, the texture name and the animation names are all constructor
 * arguments, not derived from the registry name.</b> None of the three is derivable:
 * the examination table is {@code scan}, the medical box is {@code medibox}, the health
 * analyzer is {@code healthbox}, and the anti-collision box is {@code collisionbox} with
 * texture {@code antibox}. The full verified table is in {@link ModBlocks}. Those values
 * were read out of the upstream jar's {@code *DisplayModel} classes, per D-021 — a wrong
 * one renders silently as a valid model of the wrong object.
 *
 * <p><b>Animation names are per-block too.</b> Upstream's convention is MCreator's: {@code 0}
 * is the idle loop, {@code 1} opens and {@code 2} closes. Two of the seven ship only
 * {@code 0}; the other five ship only {@code 1} and {@code 2}. So "which animations does
 * this block have" is a per-block fact, not a constant — see {@link #getIdleAnimation()}
 * and friends.
 */
public class IHGeoBlock extends IHBlock implements EntityBlock {

    private final String geo;
    private final String texture;
    @Nullable
    private final String idleAnimation;
    @Nullable
    private final String openAnimation;
    @Nullable
    private final String closeAnimation;

    /**
     * The {@code blockstate} value at which this block draws its geo model, or {@code -1}
     * when it always does.
     *
     * <p>Only the grinder has a variant, and its variant 1 points at
     * {@code block/grinder_blockstate_0} — a real cube model — rather than the empty
     * particle placeholder. If the renderer drew geo for that variant too, the two
     * geometries would render on top of each other.
     */
    private final int geoVariant;

    public IHGeoBlock(Properties properties, VariantSpec variant, int geoVariant,
                      String geo, String texture,
                      @Nullable String idleAnimation,
                      @Nullable String openAnimation,
                      @Nullable String closeAnimation,
                      @Nullable MenuFactory menuFactory) {
        super(properties, variant, menuFactory);
        this.geo = geo;
        this.texture = texture;
        this.idleAnimation = idleAnimation;
        this.openAnimation = openAnimation;
        this.closeAnimation = closeAnimation;
        this.geoVariant = geoVariant;
    }

    public String getGeo() {
        return geo;
    }

    public String getTexture() {
        return texture;
    }

    @Nullable
    public String getIdleAnimation() {
        return idleAnimation;
    }

    @Nullable
    public String getOpenAnimation() {
        return openAnimation;
    }

    @Nullable
    public String getCloseAnimation() {
        return closeAnimation;
    }

    /**
     * @return whether the given state should be drawn by the geo renderer, as opposed to
     *         by a vanilla model from the blockstate.
     */
    public boolean rendersGeo(BlockState state) {
        if (geoVariant < 0 || variantProperty() == null) {
            return true;
        }
        return state.getValue(variantProperty()) == geoVariant;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return ModBlockEntities.IH_GEO.get().create(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        // The block entity drives its own animation off the `open` flag; there is nothing
        // for a server-side ticker to do.
        return null;
    }
}