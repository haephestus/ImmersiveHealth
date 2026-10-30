package com.haephestus.immersiveHealth.content;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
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
 * Shared block entity for the 7 Health &amp; Disease blocks whose models are GeckoLib entity
 * models rather than vanilla JSON: the three render-only blocks under {@code ih_geo}, plus the
 * four geo container blocks under {@code ih_container} (the two storage boxes, the extractor and the
 * purifier box), which extend this class to add an inventory.
 *
 * <p><b>Why these 7 need a block entity at all.</b> For the other blocks the shape lives in a
 * Blockbench JSON model and vanilla renders it. For these 7, the blockstate resolves to
 * {@code custom/<name>_particle.json} -&gt; {@code displaysettings/<x>.item.json}, which is
 * {@code "parent": "builtin/entity"} with no {@code loader} and no {@code geo} — a
 * deliberately empty placeholder whose only job is to supply the break particle texture.
 * The shape is drawn by a {@code GeoBlockRenderer} attached to this entity instead.
 *
 * <p><b>This class carries what the three render-only blocks need.</b> The geo, texture and
 * animation names live on the block, not the entity, so for those three the entity is just an
 * {@code open} flag and an animation cache — hence a single {@code ih_geo} type for all three.
 * The geo container blocks are not identical to them: they carry an inventory, so they get their
 * own type on top of this class. See {@link ModBlockEntities} for why that split, and
 * {@link IHContainerBlockEntity} for why a {@code NonNullList} was not bolted onto the shared
 * type instead. (The vanilla-model machines with inventories do not appear here at all — they have
 * no geo to animate; see {@link VanillaContainerBlockEntity}.)
 *
 * <p><b>The animation controller is the whole point of this class.</b> The previous
 * version of this file had an empty {@code registerControllers} justified by the claim that
 * "all 18 ported geo files have {@code animations: []} — zero animations". That was false.
 * Upstream ships 20 animation files, and for these 7 blocks they are real: the medicalbox,
 * collisionbox, extractor, powder (grinder) and store (purifybox) files each define a
 * {@code 1} that lifts a lid and a {@code 2} that drops it, both {@code hold_on_last_frame};
 * healthbox and scan define a {@code 0} that loops forever.
 *
 * <p><b>Do not override {@code getTick}.</b> GeckoLib derives animation time in
 * {@code AnimationController#adjustTick} as {@code max(tick - tickOffset, 0)}, where
 * {@code tick} is the value this entity hands back. The base {@link GeoBlockEntity} default
 * already returns {@code RenderUtils.getCurrentTick()}. A constant return value pins the
 * clock: the first poll consumes it into {@code tickOffset} and every later poll evaluates
 * {@code max(0, 0) = 0}, freezing the controller on its animation's first keyframe. For the
 * lid blocks that first keyframe is {@code 2} at {@code up = +3} — i.e. a box that renders
 * permanently open. An earlier version of this file returned a constant, which is exactly
 * what "the boxes render wrong" was.
 *
 * <p>{@code open} is false on placement, is persisted, and is driven in game by
 * {@code IHContainerBlockEntity.startOpen}/{@code stopOpen} as players open and close the
 * storage boxes' menus. The flag and its controllers are also here so future screens have
 * state to drive.
 */
public class IHGeoBlockEntity extends BlockEntity implements GeoBlockEntity {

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
     * Flips the lid.
     *
     * <p>A change is pushed to watching clients as a block-entity update, because the lid is
     * drawn client-side from this flag: flipping it only on the server would animate a lid
     * that nobody can see. The flag is also persisted by {@link #saveAdditional}, so a
     * reloaded chunk gets the right pose from {@link #getUpdateTag} without a live packet.
     */
    public void setOpen(boolean open) {
        if (this.open == open) {
            return;
        }
        this.open = open;
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(),
                    Block.UPDATE_CLIENTS);
        }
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
                        if (wanted.equals(activeLidAnimation)) {
                            return PlayState.CONTINUE;
                        }
                        if (activeLidAnimation == null && !open) {
                            // Freshly loaded, closed, never polled before. The model's
                            // rest pose is the closed pose, so record the state without
                            // replaying the 0.25s closing motion — which starts at
                            // up = +3 and would otherwise flash the lid open on first
                            // sight of every newly loaded box.
                            activeLidAnimation = closeAnimation;
                            return PlayState.CONTINUE;
                        }
                        activeLidAnimation = wanted;
                        // thenPlayAndHold, not thenPlay: these are authored
                        // hold_on_last_frame, and an open lid must stay open rather
                        // than snapping shut the moment the controller is re-polled.
                        state.setAnimation(RawAnimation.begin().thenPlayAndHold(wanted));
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
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putBoolean("Open", open);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        this.open = tag.getBoolean("Open");
    }

    /**
     * The data sent when the chunk is first sent to a client.
     *
     * <p>Only the lid flag, deliberately — NOT {@code saveWithoutMetadata()}, which for the
     * container blocks would also ship the whole inventory to every client that can see the
     * chunk. Slot contents already reach the client that opens a menu through the normal
     * {@code ContainerSetSlot} sync.
     */
    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("Open", open);
        return tag;
    }

    /**
     * The live update sent by {@link #setOpen}, so the lid animates for nearby clients
     * without a chunk reload.
     */
    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}