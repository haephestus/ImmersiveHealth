package com.haephestus.immersiveHealth.events;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.content.ModFluids;
import com.haephestus.immersiveHealth.content.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Small fluid-container glue for purified water.
 *
 * <p>Needed because furnace/campfire recipes can produce a purified water bucket, but players
 * also need a direct bucket -> bottle path and bottle interaction with fluid handlers (tanks).
 *
 * <p>Bottle amount is 250 mB (4 bottles per 1000 mB bucket).
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealth.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class FluidContainerEvents {

    private static final int GLASS_BOTTLE_MB = 1000; // glass/purified bottle fluid volume
    private static final int CAULDRON_LAYER_MB = 250; // vanilla cauldron layer volume
    private static final ResourceLocation IG_BOTTLE_ID = new ResourceLocation("immersivegear", "bottle_of_water");
    private static final int IG_BOTTLE_CAPACITY_MB = 1250;
    private static final String IG_TAG_WATER = "immersivegear:water";
    private static final String IG_TAG_AMOUNT_MB = "immersivegear:amount_mb";

    private FluidContainerEvents() {}

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        handle(event, event.getHand(), event.getItemStack(), null);
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        handle(event, event.getHand(), event.getItemStack(), event.getHitVec());
    }

    private static void handle(PlayerInteractEvent event, InteractionHand hand, ItemStack held, BlockHitResult blockHit) {
        Player player = event.getEntity();
        Level level = player.level();

        // Direct path: purified water bucket + glass bottles -> purified water bottles + empty bucket.
        // 1000 mB per bottle.
        if (held.is(ModItems.PURIFIED_WATER_BUCKET.get())) {
            InteractionHand otherHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            ItemStack other = player.getItemInHand(otherHand);
            if (other.is(Items.GLASS_BOTTLE)) {
                if (!level.isClientSide) {
                    int bottles = player.getAbilities().instabuild ? 1 : 1;
                    if (!player.getAbilities().instabuild) {
                        held.shrink(1);
                        other.shrink(1);
                        give(player, new ItemStack(Items.BUCKET));
                    }
                    give(player, new ItemStack(ModItems.PURIFIED_WATER_BOTTLE.get(), bottles));
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 1.0F, 1.0F);
                }
                event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
                event.setCanceled(true);
                return;
            }
        }

        // Immersive Gear bottle_of_water: fill/drain from tanks, cauldrons, and water sources.
        ResourceLocation heldId = ForgeRegistries.ITEMS.getKey(held.getItem());
        if (heldId != null && IG_BOTTLE_ID.equals(heldId)) {
            BlockHitResult hit = blockHit != null ? blockHit : getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
            if (hit.getType() == HitResult.Type.BLOCK) {
                BlockPos pos = hit.getBlockPos();
                BlockState state = level.getBlockState(pos);
                CompoundTag tag = held.getOrCreateTag();
                String current = tag.getString(IG_TAG_WATER);
                int amount = Math.max(0, Math.min(IG_BOTTLE_CAPACITY_MB, tag.getInt(IG_TAG_AMOUNT_MB)));
                int space = IG_BOTTLE_CAPACITY_MB - amount;

                // Deposit purified water into fluid handlers (tanks) if bottle contains purified water.
                var handlerOpt = FluidUtil.getFluidHandler(level, pos, hit.getDirection()).resolve();
                if (handlerOpt.isPresent()) {
                    IFluidHandler handler = handlerOpt.get();
                    if ("purified".equals(current) && amount > 0) {
                        FluidStack toFill = new FluidStack(ModFluids.PURIFIED_WATER.get(), amount);
                        int accepted = handler.fill(toFill, IFluidHandler.FluidAction.SIMULATE);
                        if (accepted > 0) {
                            if (!level.isClientSide) {
                                int filled = handler.fill(new FluidStack(ModFluids.PURIFIED_WATER.get(), accepted), IFluidHandler.FluidAction.EXECUTE);
                                if (filled > 0) {
                                    int next = amount - filled;
                                    if (next <= 0) { tag.remove(IG_TAG_WATER); tag.remove(IG_TAG_AMOUNT_MB); if (tag.isEmpty()) held.setTag(null); }
                                    else { tag.putInt(IG_TAG_AMOUNT_MB, next); }
                                    level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 1.0F, 1.0F);
                                }
                            }
                            event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
                            event.setCanceled(true);
                            return;
                        }
                    }

                    // Fill from tank up to full capacity.
                    if (space > 0) {
                        FluidStack simPurified = handler.drain(new FluidStack(ModFluids.PURIFIED_WATER.get(), space), IFluidHandler.FluidAction.SIMULATE);
                        if (simPurified.getAmount() > 0 && simPurified.getFluid().isSame(ModFluids.PURIFIED_WATER.get())
                                && (current.isEmpty() || "purified".equals(current))) {
                            if (!level.isClientSide) {
                                FluidStack drained = handler.drain(new FluidStack(ModFluids.PURIFIED_WATER.get(), space), IFluidHandler.FluidAction.EXECUTE);
                                if (drained.getAmount() > 0) {
                                    tag.putString(IG_TAG_WATER, "purified");
                                    tag.putInt(IG_TAG_AMOUNT_MB, Math.min(IG_BOTTLE_CAPACITY_MB, amount + drained.getAmount()));
                                    level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 1.0F, 1.0F);
                                }
                            }
                            event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
                            event.setCanceled(true);
                            return;
                        }

                        FluidStack simWater = handler.drain(new FluidStack(Fluids.WATER, space), IFluidHandler.FluidAction.SIMULATE);
                        if (simWater.getAmount() > 0 && (current.isEmpty() || "dirty".equals(current))) {
                            if (!level.isClientSide) {
                                FluidStack drained = handler.drain(new FluidStack(Fluids.WATER, space), IFluidHandler.FluidAction.EXECUTE);
                                if (drained.getAmount() > 0) {
                                    tag.putString(IG_TAG_WATER, "dirty");
                                    tag.putInt(IG_TAG_AMOUNT_MB, Math.min(IG_BOTTLE_CAPACITY_MB, amount + drained.getAmount()));
                                    level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 1.0F, 1.0F);
                                }
                            }
                            event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
                            event.setCanceled(true);
                            return;
                        }
                    }
                }

                // Vanilla cauldron: one layer = 250 mB. One click takes as much as fits.
                if (space >= CAULDRON_LAYER_MB && state.getBlock() instanceof LayeredCauldronBlock && state.hasProperty(BlockStateProperties.LEVEL_CAULDRON)) {
                    int waterLevel = state.getValue(BlockStateProperties.LEVEL_CAULDRON);
                    if (waterLevel > 0) {
                        boolean cleansed = com.haephestus.immersiveHealth.events.WaterPurificationEvents.isCleansed(level, pos);
                        String fillType = cleansed ? "purified" : "dirty";
                        if (current.isEmpty() || current.equals(fillType)) {
                            int layersCanTake = Math.min(waterLevel, space / CAULDRON_LAYER_MB);
                            if (layersCanTake > 0) {
                                if (!level.isClientSide) {
                                    tag.putString(IG_TAG_WATER, fillType);
                                    tag.putInt(IG_TAG_AMOUNT_MB, Math.min(IG_BOTTLE_CAPACITY_MB, amount + (layersCanTake * CAULDRON_LAYER_MB)));
                                    int newLevel = waterLevel - layersCanTake;
                                    if (newLevel <= 0) {
                                        level.setBlockAndUpdate(pos, state.getBlock().defaultBlockState());
                                        com.haephestus.immersiveHealth.events.WaterPurificationEvents.clearAt(level, pos);
                                    } else {
                                        level.setBlockAndUpdate(pos, state.setValue(BlockStateProperties.LEVEL_CAULDRON, newLevel));
                                    }
                                    level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 1.0F, 1.0F);
                                }
                                event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
                                event.setCanceled(true);
                                return;
                            }
                        }
                    }
                }

                // Water source block (vanilla / purified fluid source): fill to full.
                var fluidState = level.getFluidState(pos);
                if (space > 0 && fluidState.isSource()) {
                    if (fluidState.getType().isSame(ModFluids.PURIFIED_WATER.get()) && (current.isEmpty() || "purified".equals(current))) {
                        if (!level.isClientSide) {
                            tag.putString(IG_TAG_WATER, "purified");
                            tag.putInt(IG_TAG_AMOUNT_MB, IG_BOTTLE_CAPACITY_MB);
                            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 1.0F, 1.0F);
                        }
                        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
                        event.setCanceled(true);
                        return;
                    }
                    if (fluidState.getType().isSame(Fluids.WATER) && (current.isEmpty() || "dirty".equals(current))) {
                        if (!level.isClientSide) {
                            tag.putString(IG_TAG_WATER, "dirty");
                            tag.putInt(IG_TAG_AMOUNT_MB, IG_BOTTLE_CAPACITY_MB);
                            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 1.0F, 1.0F);
                        }
                        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
                        event.setCanceled(true);
                        return;
                    }
                }
            }
            // No fluid interaction; let normal item use (drinking) proceed.
        }

        // Bottle <-> fluid handler (Create tanks, etc). Uses Forge fluid capability.
        if (held.is(Items.GLASS_BOTTLE) || held.is(ModItems.PURIFIED_WATER_BOTTLE.get())) {
            BlockHitResult hit = blockHit != null ? blockHit : getPlayerPOVHitResult(level, player, ClipContext.Fluid.NONE);
            if (hit.getType() != HitResult.Type.BLOCK) return;

            var handlerOpt = FluidUtil.getFluidHandler(level, hit.getBlockPos(), hit.getDirection()).resolve();
            if (handlerOpt.isEmpty()) return;
            IFluidHandler handler = handlerOpt.get();

            if (held.is(Items.GLASS_BOTTLE)) {
                // Purified water tanks -> purified bottle (1000 mB).
                FluidStack simPurified = handler.drain(new FluidStack(ModFluids.PURIFIED_WATER.get(), GLASS_BOTTLE_MB), IFluidHandler.FluidAction.SIMULATE);
                if (simPurified.getAmount() >= GLASS_BOTTLE_MB && simPurified.getFluid().isSame(ModFluids.PURIFIED_WATER.get())) {
                    if (!level.isClientSide) {
                        FluidStack drained = handler.drain(new FluidStack(ModFluids.PURIFIED_WATER.get(), GLASS_BOTTLE_MB), IFluidHandler.FluidAction.EXECUTE);
                        if (drained.getAmount() >= GLASS_BOTTLE_MB) {
                            if (!player.getAbilities().instabuild) held.shrink(1);
                            give(player, new ItemStack(ModItems.PURIFIED_WATER_BOTTLE.get()));
                            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                                    SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 1.0F, 1.0F);
                        }
                    }
                    event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
                    event.setCanceled(true);
                    return;
                }

                // Vanilla water tanks -> dirty IH water bottle (1000 mB draw).
                FluidStack simWater = handler.drain(new FluidStack(Fluids.WATER, GLASS_BOTTLE_MB), IFluidHandler.FluidAction.SIMULATE);
                if (simWater.getAmount() >= GLASS_BOTTLE_MB && simWater.getFluid().isSame(Fluids.WATER)) {
                    if (!level.isClientSide) {
                        FluidStack drained = handler.drain(new FluidStack(Fluids.WATER, GLASS_BOTTLE_MB), IFluidHandler.FluidAction.EXECUTE);
                        if (drained.getAmount() >= GLASS_BOTTLE_MB) {
                            if (!player.getAbilities().instabuild) held.shrink(1);
                            give(player, new ItemStack(ModItems.WATER_BOTTLE.get()));
                            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                                    SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 1.0F, 1.0F);
                        }
                    }
                    event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
                    event.setCanceled(true);
                    return;
                }
                return;
            }

            if (held.is(ModItems.PURIFIED_WATER_BOTTLE.get())) {
                FluidStack toFill = new FluidStack(ModFluids.PURIFIED_WATER.get(), GLASS_BOTTLE_MB);
                int accepted = handler.fill(toFill, IFluidHandler.FluidAction.SIMULATE);
                if (accepted < GLASS_BOTTLE_MB) return;
                if (!level.isClientSide) {
                    int filled = handler.fill(toFill, IFluidHandler.FluidAction.EXECUTE);
                    if (filled >= GLASS_BOTTLE_MB) {
                        if (!player.getAbilities().instabuild) {
                            held.shrink(1);
                            give(player, new ItemStack(Items.GLASS_BOTTLE));
                        }
                        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                                SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 1.0F, 1.0F);
                    }
                }
                event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
                event.setCanceled(true);
            }
        }
    }

    private static void give(Player player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    private static BlockHitResult getPlayerPOVHitResult(Level level, Player player, ClipContext.Fluid fluidMode) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0F);
        double reach = player.getBlockReach();
        Vec3 end = eye.add(look.x * reach, look.y * reach, look.z * reach);
        return level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, fluidMode, player));
    }
}
