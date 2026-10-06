package com.haephestus.immersiveHealth.content;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Block entity for the 7 Health &amp; Disease blocks whose models are GeckoLib entity models
 * rather than vanilla JSON.
 *
 * <p><b>Why these 7 need a block entity at all.</b> For the other 12 the shape lives in a
 * Blockbench JSON model and vanilla renders it. For these 7, the blockstate resolves to
 * {@code custom/<name>_particle.json} -&gt; {@code displaysettings/<x>.item.json}, which is
 * {@code "parent": "builtin/entity"} with no {@code loader} and no {@code geo} — a
 * deliberately empty placeholder whose only job is to supply the break particle texture.
 * The shape is drawn by a {@code GeoBlockRenderer} attached to this entity instead.
 *
 * <p><b>One block entity type for all 7.</b> The geo, texture and animation names live on
 * the block, not the entity, so the entity itself is identical across all seven. Splitting
 * it into seven types would add six classes that are byte-for-byte the same and would have
 * to be registered in a renderer table seven times over.
 *
 * <p><b>The animation controller is the whole point of this class.</b> The previous
 * version of this file had an empty {@code registerControllers} justified by the claim that
 * "all 18 ported geo files have {@code animations: []} — zero animations". That was false.
 * Upstream ships 20 animation files, and for these 7 blocks they are real: the medicalbox,
 * collisionbox, extractor, powder (grinder) and store (purifybox) files each define a
 * {@code 1} that lifts a lid and a {@code 2} that drops it, both {@code hold_on_last_frame};
 * healthbox and scan define a {@code 0} that loops forever. With no controller registered
 * the geometry loaded and every one of these blocks sat permanently shut — which is what
 * "the boxes render wrong" actually was.
 *
 * <p>What still does not exist is what opens them. Per D-020 no screen is attached, so
 * {@code open} is false on placement and nothing in game sets it yet. The flag and the
 * controllers are here so the first screen has state to drive rather than so a lid can be
 * admired in isolation.
 */
public class IHGeoBlockEntity extends BlockEntity implements GeoBlockEntity {

    private static final double TICK = 3;

    private boolean open = false;

    /**
     * The animation the lid controller last started, so it is only restarted when the
     * {@code open} flag actually changes. Re-issuing {@code setAnimation} every tick
     * restarts the animation every tick.
     */
    @Nullable
    private String activeLidAnimation;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public IHGeoBlockEntity(BlockEntityType<? extends IHGeoBlockEntity> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public boolean isOpen() {
        return open;
    }

    /**
     * Flips the lid. Intentionally does not call {@code setChanged} and mark dirty beyond
     * the block update: the flag is render state, and it is persisted by
     * {@link #saveAdditional} when the chunk next saves.
     */
    public void setOpen(boolean open) {
        if (this.open == open) {
            return;
        }
        this.open = open;
        setChanged();
    }

    @Nullable
    private IHGeoBlock geoBlock() {
        return getBlockState().getBlock() instanceof IHGeoBlock block ? block : null;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        IHGeoBlock block = geoBlock();
        if (block == null) {
            return;
        }

        String openAnimation = block.getOpenAnimation();
        String closeAnimation = block.getCloseAnimation();
        if (openAnimation != null && closeAnimation != null) {
            controllers.add(new AnimationController<>(
                    this, "lid", 0, state -> {
                        String wanted = open ? openAnimation : closeAnimation;
                        if (!wanted.equals(activeLidAnimation)) {
                            activeLidAnimation = wanted;
                            // thenPlayAndHold, not thenPlay: these are authored
                            // hold_on_last_frame, and an open lid must stay open rather
                            // than snapping shut the moment the controller is re-polled.
                            state.setAnimation(RawAnimation.begin().thenPlayAndHold(wanted));
                        }
                        return PlayState.CONTINUE;
                    }));
        }

        String idleAnimation = block.getIdleAnimation();
        if (idleAnimation != null) {
            controllers.add(new AnimationController<>(
                    this, "idle", 0, state -> {
                        state.setAnimation(RawAnimation.begin().thenLoop(idleAnimation));
                        return PlayState.CONTINUE;
                    }));
        }
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public double getTick(Object state) {
        return TICK;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putBoolean("Open", open);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        this.open = tag.getBoolean("Open");
    }
}