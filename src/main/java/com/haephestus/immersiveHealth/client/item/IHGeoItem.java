package com.haephestus.immersiveHealth.client.item;

import com.haephestus.immersiveHealth.client.model.IHGeoItemModel;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.item.Item;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.util.GeckoLibUtil;

import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/**
 * A geo-rendered <em>item</em> (not a block item): the 22 syringes, bottles and instruments
 * whose item models parent {@code builtin/entity}.
 *
 * <p><b>Why these need a renderer.</b> Their item models chain through
 * {@code models/displaysettings/<name>.item.json} to {@code builtin/entity}, a
 * geometry-less placeholder that exists only to be filled in by
 * {@link #initializeClient}. Without it the icon is simply blank. Upstream supplies a
 * hand-written {@code *DisplayItem} class per shape; this is the same thing generalised,
 * with the names as constructor arguments, so 22 items share one class.
 *
 * <p><b>One geo per shape, not per item.</b> Upstream ships only
 * {@code bottle}, {@code oral}, {@code inject}, {@code surg}, {@code bonefix},
 * {@code bengdai} and {@code statedetector} as geo files, while the item models reference
 * {@code bottle2}..{@code bottle7}, {@code inject2}..{@code inject8} and
 * {@code oral2}/{@code oral3}. Those numbered names are <em>texture</em> variants sharing
 * the base shape's geometry — hence {@link #geo} and {@link #texture} being separate
 * parameters here. Passing the displaysettings name as the geo would throw
 * {@code GeckoLibException} on a missing file.
 *
 * <p>Unlike {@link IHGeoBlockGeoItem} this extends {@link Item} rather than
 * {@link BlockItem}: none of these place a block.
 *
 * <p><b>Staged, not functional.</b> These are registered so upstream's content is visible
 * in the "not yet working" tab. They have no behaviour yet — see {@code ModItems.staged}.
 */
public class IHGeoItem extends Item implements GeoAnimatable {

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    private final String geo;
    private final String texture;
    private final String animation;
    private final String idleAnimation;

    /**
     * @param geo           geo model base name — the <em>shape</em>, e.g. {@code bottle}
     * @param texture       texture base name — the <em>variant</em>, e.g. {@code bottle7}
     * @param animation     animation file base name, or {@code null} if this shape has no
     *                      animation file (most do not; only {@code bottle} and
     *                      {@code inject} ship one)
     * @param idleAnimation animation to loop while held, or {@code null} for static
     */
    public IHGeoItem(Properties properties, String geo, String texture,
                     String animation, String idleAnimation) {
        super(properties);
        this.geo = geo;
        this.texture = texture;
        this.animation = animation;
        this.idleAnimation = idleAnimation;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        if (idleAnimation == null) {
            return;
        }
        // ControllerRegistrar.add takes AnimationController<?>, not a generic method, so the
        // type argument must be explicit. The handler returns PlayState, but
        // AnimationState.setAnimation returns void, so those cannot be an expression body.
        final String loop = this.idleAnimation;
        controllers.add(new AnimationController<IHGeoItem>(this, "idle", 0, state -> {
            state.setAnimation(RawAnimation.begin().thenLoop(loop));
            return PlayState.CONTINUE;
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    /**
     * Items have no {@code tick()}, but GeckoLib drives controller progress from this value
     * and a constant 0 would freeze any idle loop on frame 0.
     */
    @Override
    public double getTick(Object state) {
        return net.minecraft.client.Minecraft.getInstance().level == null
            ? 0
            : net.minecraft.client.Minecraft.getInstance().level.getGameTime();
    }

    /**
     * Hands Forge the renderer for this item, used in the creative tab, hotbar and hand.
     *
     * <p><b>{@code initializeClient} is the only hook that works here</b>, not
     * {@code IClientItemExtensions#getCustomRenderer}. Forge calls {@code initializeClient}
     * from the {@code Item} constructor and stores the consumer's argument in a private
     * {@code renderProperties} field; {@code IClientItemExtensions.of(item)} reads that
     * field back and never inspects {@code this}. So a class that merely implements the
     * interface is silently ignored. The consumer's argument must also not be {@code this} —
     * Forge throws in that case.
     *
     * <p>The renderer is built lazily on first use, not in this method. It is called from the
     * {@code Item} constructor, which runs <em>before</em> this class's field assignments for
     * {@link #geo} and {@link #texture} — so anything reading them here would see null. By
     * first render time the constructor has completed and the fields are set.
     */
    @Override
    public void initializeClient(java.util.function.Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {

            /**
             * Built once — GeckoLib renderers are stateful and rebuilding re-parses the geo
             * JSON — and held <em>here</em>, not on {@link IHGeoItem}.
             *
             * <p><b>Why not on the item.</b> A field whose type is client-only puts
             * {@code BlockEntityWithoutLevelRenderer} in the common class's own constant
             * pool as a <em>member</em> type. The verifier resolves member descriptors when
             * the class is linked, so on a dedicated server {@code RuntimeDistCleaner}
             * refuses it at {@code <clinit>} — even though {@code initializeClient} is never
             * called there. On this anonymous class the reference only exists once Forge has
             * actually built the extension, which it does on the client only.
             */
            private BlockEntityWithoutLevelRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new GeoItemRenderer<>(
                            new IHGeoItemModel<IHGeoItem>(geo, texture == null ? geo : texture,
                                    animation == null ? geo : animation, "item"))
                            .withScale(GUI_SCALE);
                }
                return renderer;
            }
        });
    }

    /**
     * GUI/hand scale. Geo models are authored in block space while the GUI and hand apply
     * their own transform on top, so an unscaled model overflows the 16px slot. 0.4 is the
     * upstream {@code firstperson.scale} for the syringe shapes; framing only.
     */
    private static final float GUI_SCALE = 0.4f;
}
