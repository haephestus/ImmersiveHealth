package com.haephestus.immersiveHealth.content.instinct;

import com.haephestus.immersiveHealth.content.ModItems;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CauldronBlock;
import net.minecraft.world.level.block.LavaCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * What counts as a place to wash a dirty dressing clean.
 *
 * <p>The three ways to qualify, in order:
 *
 * <ul>
 *   <li>A block in the {@code immersivehealth:wash_stations} block tag — the datapack hook,
 *       meant for mod furniture sinks (Refurbished Furniture's kitchen sinks and baths, by
 *       default) and anything a pack author wants to add.</li>
 *   <li>A cauldron holding water — any non-lava cauldron with level above zero checks its
 *       level property directly, so both water and powder-snow cauldrons are rejected unless
 *       they genuinely hold water.</li>
 *   <li>Any other block whose fluid state is water, since holding a bandage under running
 *       water is the point of the exercise either way.</li>
 * </ul>
 *
 * <p>Why not detect items dropped into water: a dropped item inside a cauldron or water
 * block is ambiguous (is it being washed, or lost?), and item-in-block queries are noisy
 * against hoppers and item frames. Right-click on a station is deliberate, and the player
 * sees the wash happen rather than wondering whether the server swallowed their item.
 */
public final class WashStations {

    private static final TagKey<Block> WASH_STATIONS =
            BlockTags.create(new ResourceLocation("immersivehealth", "wash_stations"));

    private WashStations() {
    }

    public static boolean isWashStation(BlockState state) {
        if (state.getFluidState().is(FluidTags.WATER)) {
            return true;
        }
        if (state.is(WASH_STATIONS)) {
            return true;
        }
        Block block = state.getBlock();
        if (block instanceof CauldronBlock && !(block instanceof LavaCauldronBlock)
                && state.hasProperty(BlockStateProperties.LEVEL_CAULDRON)) {
            return state.getValue(BlockStateProperties.LEVEL_CAULDRON) > 0;
        }
        return false;
    }

    /**
     * Wash one bloodied bandage out of {@code held}: the stack loses one bloodied bandage and
     * one clean bandage drops at the player's feet. Creative players keep their stack.
     * Returns true if a bandage was washed.
     */
    public static boolean wash(ItemStack held, Player player) {
        if (held.isEmpty() || !held.is(ModItems.BLOODIED_BANDAGE.get())) {
            return false;
        }
        if (!player.getAbilities().instabuild) {
            held.shrink(1);
        }
        player.drop(new ItemStack(ModItems.BANDAGE.get()), false);
        return true;
    }

    /** The wash sound and message, shared by every caller so the ritual is identical. */
    public static void playWashFeedback(Level level, Player player) {
        level.playSound(null, player.blockPosition(), SoundEvents.BUCKET_FILL,
                SoundSource.PLAYERS, 1.0F, 1.0F);
        player.displayClientMessage(Component.translatable("message.immersivehealth.wash.washed"), true);
    }
}
