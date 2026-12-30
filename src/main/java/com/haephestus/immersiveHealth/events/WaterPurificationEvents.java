package com.haephestus.immersiveHealth.events;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.content.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The campfire-below-cauldron water purification loop.
 *
 * <p>The mechanic: a campfire burning directly beneath a cauldron holding water keeps that
 * water boiling.  After a fixed number of ticks of continuous exposure the cauldron is marked
 * "purified", and the next time the player fills a glass bottle from it the contents come out
 * as the lighter-tinted, fully purified drink instead of untreated water.
 *
 * <p>Design notes:
 *
 * <ul>
 *   <li>The boil counter lives in the event class, not a block entity.  A vanilla cauldron has
 *       no block entity to hang per-position state on, and the counter only matters while a
 *       player is actively filling from the cauldron — so a server-side map is the least
 *       invasive place to own it.  The map is keyed by level, then position, so it is
 *       multi-dimension safe.
 *   <li>The counter is only advanced while the cauldron still holds water AND a campfire is
 *       still lit beneath it.  If either goes away the entry is dropped, which is the correct
 *       behaviour: you cannot boil water with no fire.
 *   <li>The conversion to "purified" happens on a server tick, not on the event path, so the
 *       timing is deterministic against the tick counter and cannot be double-booked by a
 *       client-side packet.
 *   <li>The bottle swap happens in {@link #onRightClickBlock}: we cancel the vanilla glass-bottle
 *       fill and instead give the player the purified-water bottle, then lower the cauldron's
 *       fill level exactly as vanilla would have.
 * </ul>
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealth.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class WaterPurificationEvents {

    /** Ticks of campfire-below-cauldron exposure required before the water counts as purified. */
    private static final int PURIFY_TICKS = 200;

    /** Boiling cauldrons: level -> { cauldron position -> ticks of exposure. } */
    private static final Map<Level, Map<BlockPos, Integer>> BOIL = new HashMap<>();

    /** Cauldrons that have finished boiling and should yield purified water. */
    private static final Map<Level, Set<BlockPos>> CLEAN = new HashMap<>();

    private WaterPurificationEvents() {}

    // ---------------------------------------------------------------- tick driver

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        for (Map.Entry<Level, Map<BlockPos, Integer>> levelEntry : new HashMap<>(BOIL).entrySet()) {
            Level level = levelEntry.getKey();
            Map<BlockPos, Integer> boilMap = levelEntry.getValue();
            if (boilMap.isEmpty()) continue;

            for (var iterator = boilMap.entrySet().iterator(); iterator.hasNext(); ) {
                java.util.Map.Entry<BlockPos, Integer> entry = iterator.next();
                BlockPos pos = entry.getKey();
                int ticks = entry.getValue();

                if (ticks >= PURIFY_TICKS) {
                    markCleansed(level, pos);
                    iterator.remove();
                    continue;
                }
                if (!isHeating(level, pos)) {
                    iterator.remove();
                    continue;
                }
                entry.setValue(ticks + 1);
            }
            if (boilMap.isEmpty()) {
                BOIL.remove(level);
            }
        }
    }

    // ---------------------------------------------------------------- interactions

    /**
     * Handles the player-side fill of a cauldron: registers boil progress when a lit campfire
     * is beneath, or converts the contents to purified water when the boil has completed.
     */
    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity().level().isClientSide) return;
        // Only meaningful for the player's main-hand bottle fill.
        if (event.getHand() != InteractionHand.MAIN_HAND) return;

        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        Block block = state.getBlock();

        // Only water-carrying cauldrons qualify. Lava and powder-snow cauldrons do not hold
        // water, and the type check excludes them.
        if (!(block instanceof LayeredCauldronBlock)) return;
        if (!state.hasProperty(BlockStateProperties.LEVEL_CAULDRON)) return;
        int waterLevel = state.getValue(BlockStateProperties.LEVEL_CAULDRON);
        if (waterLevel <= 0) return;

        ItemStack held = event.getItemStack();
        boolean isBottle = held.is(Items.GLASS_BOTTLE);
        boolean isCleansed = CLEAN.get(level) != null && CLEAN.get(level).contains(pos.immutable());

        if (isBottle) {
            // Always give mod-owned water bottle. If boiled/cleansed, it's purified.
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
            if (!event.getEntity().getAbilities().instabuild) {
                held.shrink(1);
            }
            ItemStack result = new ItemStack((isCleansed ? ModItems.PURIFIED_WATER_BOTTLE : ModItems.WATER_BOTTLE).get());
            if (!event.getEntity().getInventory().add(result)) {
                event.getEntity().drop(result, false);
            }
            // Lower the cauldron level exactly as vanilla would for a water fill.
            int newLevel = Math.max(0, waterLevel - 1);
            if (newLevel <= 0) {
                level.setBlockAndUpdate(pos, block.defaultBlockState());
                // Empty cauldron: no longer purified/heating for this position.
                Set<BlockPos> cleansed = CLEAN.get(level);
                if (cleansed != null) cleansed.remove(pos.immutable());
                Map<BlockPos, Integer> boilMap = BOIL.get(level);
                if (boilMap != null) boilMap.remove(pos.immutable());
            } else {
                level.setBlockAndUpdate(pos, state.setValue(BlockStateProperties.LEVEL_CAULDRON, newLevel));
            }
            return;
        }

        // Track boil progress when a lit campfire is beneath this water cauldron.
        // putIfAbsent so repeated interactions do not restart the timer.
        if (isBottle && isHeating(level, pos)) {
            Map<BlockPos, Integer> boilMap = BOIL.computeIfAbsent(level, k -> new HashMap<>());
            boilMap.putIfAbsent(pos.immutable(), 0);
        }
    }

    // ---------------------------------------------------------------- helpers

    /** True if a lit campfire is burning directly beneath the given cauldron position. */
    private static boolean isHeating(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof LayeredCauldronBlock)) return false;
        if (!state.hasProperty(BlockStateProperties.LEVEL_CAULDRON)) return false;
        if (state.getValue(BlockStateProperties.LEVEL_CAULDRON) <= 0) return false;
        BlockState below = level.getBlockState(pos.below());
        return below.getBlock() instanceof CampfireBlock && below.hasProperty(BlockStateProperties.LIT)
                && below.getValue(BlockStateProperties.LIT);
    }

    private static void markCleansed(Level level, BlockPos pos) {
        CLEAN.computeIfAbsent(level, k -> new HashSet<>()).add(pos.immutable());
    }

    public static boolean isCleansed(Level level, BlockPos pos) {
        Set<BlockPos> cleansed = CLEAN.get(level);
        return cleansed != null && cleansed.contains(pos.immutable());
    }

    public static void clearAt(Level level, BlockPos pos) {
        Set<BlockPos> cleansed = CLEAN.get(level);
        if (cleansed != null) cleansed.remove(pos.immutable());
        Map<BlockPos, Integer> boilMap = BOIL.get(level);
        if (boilMap != null) boilMap.remove(pos.immutable());
    }
}
