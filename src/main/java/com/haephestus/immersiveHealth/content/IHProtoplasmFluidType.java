package com.haephestus.immersiveHealth.content;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.fluids.FluidType;

import java.util.function.Consumer;

/**
 * The {@link FluidType} for a protoplasm fluid, which exists solely to give the fluid a
 * texture.
 *
 * <p><b>Why a subclass is needed at all.</b> In Forge 1.20.1 a fluid's still and flowing
 * textures are not a property of the fluid or of {@code FluidType.Properties}. They live on
 * {@link IClientFluidTypeExtensions}, and the only way to supply your own is to override
 * {@link #initializeClient} and hand the consumer an anonymous implementation — which is
 * exactly what Forge's own water and lava types do ({@code ForgeMod$3.initializeClient}).
 * There is no setter, and {@code Fluid} has no {@code getStill()} to override, so without
 * this every protoplasm would render with the water sprite.
 *
 * <p>Verified against Forge 1.20.1-47.0.19 rather than assumed: {@code Fluid} declares no
 * texture accessors and {@code IClientFluidTypeExtensions} exposes only defaulted getters.
 */
public class IHProtoplasmFluidType extends FluidType {

    private final ResourceLocation still;
    private final ResourceLocation flowing;

    public IHProtoplasmFluidType(Properties properties, ResourceLocation still, ResourceLocation flowing) {
        super(properties);
        this.still = still;
        this.flowing = flowing;
    }

    /**
     * <b>The fluids' colour lives in the textures, not here.</b> Forge 47.3.0's
     * {@code FluidType.Properties} has no {@code color(int)} — that arrived in a later
     * Forge — so there is no per-fluid tint to set from code. The colour is instead a
     * {@code tintcolor} in each {@code <texture>.png.mcmeta}, which multiplies the sprite
     * both in-world and in the bucket.
     *
     * <p>This matters because these five fluids are visually identical without it. Each
     * still texture is a 32-frame 16x512 animated strip whose per-frame average is a
     * desaturated grey-green (saturation 0.08-0.29), and the bucket icon samples the
     * sprite as flat colour through Forge's {@code forge:item/mask/bucket_fluid} mask.
     * Un-tinted, all five buckets render as the same grey bucket and are indistinguishable
     * from vanilla water. The {@code tintcolor} values in those mcmeta files supply the
     * separation; they are deliberately more saturated than the source textures, and are
     * not sampled from them for that reason.
     */

    @Override
    public void initializeClient(Consumer<IClientFluidTypeExtensions> consumer) {
        consumer.accept(new IClientFluidTypeExtensions() {
            @Override
            public ResourceLocation getStillTexture() {
                return still;
            }

            @Override
            public ResourceLocation getFlowingTexture() {
                return flowing;
            }

            @Override
            public int getTintColor() {
                // Purified water should read as clean/light blue. Other protoplasm fluids keep
                // their existing texture-authored colors (tint 0xFFFFFFFF/no-op).
                return still != null && still.getPath().contains("purified_water")
                        ? 0xFF7FCBFF
                        : 0xFFFFFFFF;
            }
        });
    }
}