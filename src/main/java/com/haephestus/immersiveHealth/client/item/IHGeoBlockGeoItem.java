package com.haephestus.immersiveHealth.client.item;

import com.haephestus.immersiveHealth.client.model.IHGeoItemModel;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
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
 * The item form of one of the 7 GeckoLib blocks: a {@link BlockItem} that additionally
 * satisfies {@link GeoAnimatable} so GeckoLib can render its real geo model.
 *
 * <p><b>Why these blocks need this at all.</b> Their textures are Blockbench sprite sheets
 * — a machine face laid out in the top-left of the image with most of the canvas empty
 * (measured: {@code extractor.png} is 128x128 and ~21% occupied, content confined to the
 * top-left quadrant). A {@code cube_all} icon assumes a 6-face net spanning the whole
 * image, so on these textures it samples mostly-empty regions and misaligns what little it
 * finds. The result is not a shading artefact; it is scrambled, fragmented geometry in the
 * creative tab and in hand, which is exactly how it presented.
 *
 * <p>Upstream avoids this with a {@code *DisplayItem} class per block whose item model
 * parents {@code builtin/entity}. That only works because each of those classes supplies
 * a hand-written item renderer. Since {@code builtin/entity} has no geometry of its own,
 * porting the JSON without the renderer yields an invisible item — the failure mode we
 * started with. This class is the renderer, shared by all 7, so the per-block Java
 * proliferation is not needed.
 *
 * <p><b>Why it extends {@link BlockItem} rather than {@code Item}.</b> These must still
 * place their block. {@code GeoItemRenderer} is typed {@code <T extends Item & GeoAnimatable>},
 * and {@link BlockItem} is itself an {@code Item}, so extending it satisfies the bound and
 * keeps placement, right-click, and the block's loot behaviour intact.
 *
 * <p><b>Why the cache lives on the item.</b> Animation state has to be per <em>stack</em>,
 * not per item type — two stacks of the same block in one inventory must tick
 * independently. GeckoLib keys that on {@code GeoRenderer.getInstanceId}, which defaults to
 * the animatable instance, so the {@link AnimatableInstanceCache} held here is what keeps
 * them separate.
 */
public class IHGeoBlockGeoItem extends BlockItem implements GeoAnimatable {

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    private final String geo;
    private final String texture;
    private final String animation;
    private final String idleAnimation;

    /**
     * @param geo           geo model base name, matching {@code geo/<geo>.geo.json}
     * @param texture       texture base name, matching {@code textures/block/<texture>.png}
     * @param animation     animation file base name, matching
     *                      {@code animations/<animation>.animation.json}
     * @param idleAnimation animation to loop while held, or {@code null} to render statically.
     *                      Only machines with a real idle loop should set this: the lid
     *                      animations are driven by the block entity's {@code open} flag,
     *                      which an item has no way to observe.
     */
    public IHGeoBlockGeoItem(Block block, String geo, String texture,
                             String animation, String idleAnimation) {
        super(block, new Properties());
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
        // type argument has to be written out — a diamond has nothing to infer from. The
        // handler must return PlayState, but AnimationState.setAnimation returns void, so
        // the state is returned separately rather than as an expression body.
        final String loop = this.idleAnimation;
        controllers.add(new AnimationController<IHGeoBlockGeoItem>(this, "idle", 0, state -> {
            state.setAnimation(RawAnimation.begin().thenLoop(loop));
            return PlayState.CONTINUE;
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    /**
     * Items have no {@code tick()} of their own, but GeckoLib drives controller progress
     * from this value, and always returning 0 would freeze the idle loop on frame 0. The
     * client game time is the only clock available here.
     */
    @Override
    public double getTick(Object state) {
        return net.minecraft.client.Minecraft.getInstance().level == null
            ? 0
            : net.minecraft.client.Minecraft.getInstance().level.getGameTime();
    }

    public String geoName() {
        return geo;
    }

    public String textureName() {
        return texture;
    }

    public String animationName() {
        return animation;
    }

    public String idleAnimationName() {
        return idleAnimation;
    }

    /**
     * Builds the item renderer.
     *
     * <p><b>The scale exists because geo models are authored in block space</b> — a
     * 16x16x16 cell — while the GUI and hand apply their own transform on top. An unscaled
     * block-sized model overflows a 16px icon slot. 0.45 is the upstream {@code gui.scale}
     * from the {@code models/displaysettings/*.item.json} files; it is the value most
     * likely to need nudging in-game, and the only thing it affects is framing.
     */
    private static final float GUI_SCALE = 1.0f;

    /**
     * Hands Forge the renderer for this item, used in the creative tab, hotbar, and hand.
     *
     * <p><b>This is what makes the item visible at all.</b> Its item model parents
     * {@code builtin/entity}, a geometry-less placeholder that exists solely to be filled
     * in from here, so without a custom renderer the icon is simply empty.
     *
     * <p><b>{@code initializeClient} is the only hook that works here</b>, not
     * {@code IClientItemExtensions#getCustomRenderer}. Forge calls {@code initializeClient}
     * from the {@code Item} constructor — so the override has to exist before construction
     * completes — and stores the consumer's argument in a private {@code renderProperties}
     * field. {@code IClientItemExtensions.of(item)} then reads that field back. A class that
     * merely implements {@code IClientItemExtensions} is never consulted: {@code of()} reads
     * the stored object, never {@code this}, so a {@code getCustomRenderer()} override on
     * the item class is silently dead code. The consumer's argument must also not be
     * {@code this} — Forge explicitly throws in that case.
     *
     * <p>The renderer is built once and cached per item instance. GeckoLib renderers are
     * stateful (transforms, baked-model cache), and building one per frame re-parses the
     * geo JSON every frame.
     *
     * <p>Called on the client only; Forge guards this with a dist check, so a dedicated
     * server never touches {@link GeoItemRenderer}.
     */
    @Override
    public void initializeClient(java.util.function.Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {

            /**
             * Built once, held here rather than on {@link IHGeoBlockGeoItem}. A client-only
             * field type on the common item class puts {@code BlockEntityWithoutLevelRenderer}
             * in that class's own constant pool, which the verifier resolves when the class is
             * linked — crashing a dedicated server under {@code RuntimeDistCleaner} even
             * though {@code initializeClient} never runs there. On this anonymous class the
             * reference only appears once Forge has built the extension, which it does on the
             * client only.
             */
            private BlockEntityWithoutLevelRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new GeoItemRenderer<>(
                            new IHGeoItemModel<IHGeoBlockGeoItem>(geo, texture, animation))
                            .withScale(GUI_SCALE);
                }
                return renderer;
            }
        });
    }
}
