package com.haephestus.immersiveHealth.events;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.content.IHContainerBlockEntity;
import com.haephestus.immersiveHealth.content.ModItems;
import com.haephestus.immersiveHealth.client.menu.MedkitMenu;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashSet;
import java.util.Set;

/**
 * Contaminates clean medical items stored in non-safe containers.
 *
 * <p>Safe containers are configured by ID (block/item). Defaults: medicalbox,
 * medicalanticollisionbox, medkit_bag, survival_medkit.
 *
 * <p>Medkits inside other containers are not contaminated and their contents are not scanned.
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealth.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ContaminationEvents {

    private ContaminationEvents() {}

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;
        if (player.tickCount % 100 != 0) return; // every 5s

        // 1) Open menu: enforce for the container the player is currently interacting with.
        AbstractContainerMenu menu = player.containerMenu;
        if (menu != null && menu != player.inventoryMenu && !(menu instanceof MedkitMenu) && !isSafeMenu(menu)) {
            contaminateMenuSlots(menu, player);
        }

        // 1b) Nearby block-entity containers (vanilla/modded chests etc.) not currently opened.
        contaminateNearbyBlockEntities(player);

        // 2) Player inventory item-containers (backpacks/medkits/etc).
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.isEmpty()) continue;
            if (isMedkitItem(stack)) continue; // medkit contents stay uncontaminated
            contaminateItemContainerContents(stack);
        }
    }

    private static void contaminateMenuSlots(AbstractContainerMenu menu, ServerPlayer player) {
        boolean changed = false;
        for (Slot slot : menu.slots) {
            // Skip player inventory slots; only contaminate the container's own slots.
            if (slot.container instanceof net.minecraft.world.entity.player.Inventory) continue;
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            if (isMedkitItem(stack)) continue; // medkit inside another container stays uncontaminated
            ItemStack contaminated = contaminatedCopy(stack);
            if (contaminated != null) {
                slot.set(contaminated);
                changed = true;
            }
        }
        if (changed) menu.broadcastChanges();
    }

    private static void contaminateNearbyBlockEntities(ServerPlayer player) {
        net.minecraft.core.BlockPos p = player.blockPosition();
        int chunkX = p.getX() >> 4;
        int chunkZ = p.getZ() >> 4;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (!player.level().hasChunk(chunkX + dx, chunkZ + dz)) continue;
                net.minecraft.world.level.chunk.LevelChunk chunk = player.level().getChunk(chunkX + dx, chunkZ + dz);
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof IHContainerBlockEntity) continue; // handled by own tick
                    if (!(be instanceof Container container)) continue;
                    ResourceLocation id = ForgeRegistries.BLOCKS.getKey(be.getBlockState().getBlock());
                    if (id != null && isSafeId(id.toString())) continue;
                    boolean changed = false;
                    for (int i = 0; i < container.getContainerSize(); i++) {
                        ItemStack stack = container.getItem(i);
                        if (stack.isEmpty()) continue;
                        if (isMedkitItem(stack)) continue; // medkit inside other containers stays uncontaminated
                        ItemStack contaminated = contaminatedCopy(stack);
                        if (contaminated == null) continue;
                        container.setItem(i, contaminated);
                        changed = true;
                    }
                    if (changed) be.setChanged();
                }
            }
        }
    }

    private static void contaminateItemContainerContents(ItemStack containerStack) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(containerStack.getItem());
        if (id != null && isSafeId(id.toString())) return;
        // Only handle Forge item-handler capable containers generically.
        containerStack.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER).ifPresent(handler -> {
            for (int i = 0; i < handler.getSlots(); i++) {
                ItemStack inside = handler.getStackInSlot(i);
                if (inside.isEmpty()) continue;
                if (isMedkitItem(inside)) continue;
                ItemStack contaminated = contaminatedCopy(inside);
                if (contaminated == null) continue;
                // Best-effort: extract and insert contaminated. If handler is not modifiable, skip.
                ItemStack extracted = handler.extractItem(i, inside.getCount(), true);
                if (extracted.getCount() != inside.getCount()) continue;
                if (!handler.insertItem(i, contaminated, true).isEmpty()) continue;
                handler.extractItem(i, inside.getCount(), false);
                handler.insertItem(i, contaminated, false);
            }
        });
    }

    private static boolean isSafeMenu(AbstractContainerMenu menu) {
        // Menus for IH safe block containers are safe; medkit menu already excluded.
        // We try to detect by checking slot containers for IHContainerBlockEntity.
        Set<Container> seen = new HashSet<>();
        boolean foundContainer = false;
        for (Slot slot : menu.slots) {
            Container c = slot.container;
            if (c instanceof net.minecraft.world.entity.player.Inventory) continue;
            if (!seen.add(c)) continue;
            foundContainer = true;
            if (c instanceof IHContainerBlockEntity be) {
                ResourceLocation id = ForgeRegistries.BLOCKS.getKey(be.getBlockState().getBlock());
                if (id == null || !isSafeId(id.toString())) return false;
            } else {
                // Non-player, non-IH container (vanilla chest, modded). Treat as non-safe unless whitelisted by id is impossible here.
                // We can't reliably get block id from vanilla Container; err on non-safe.
                return false;
            }
        }
        // No container slots (player-only menu): safe/no-op.
        return !foundContainer;
    }

    private static boolean isSafeId(String id) {
        for (String s : IHConfig.SAFE_MEDICAL_CONTAINERS.get()) {
            if (s.equals(id)) return true;
        }
        return false;
    }

    private static boolean isMedkitItem(ItemStack stack) {
        return stack.is(ModItems.MEDKIT_BAG.get()) || stack.is(ModItems.SURVIVAL_MEDKIT.get());
    }

    private static ItemStack contaminatedCopy(ItemStack stack) {
        net.minecraft.world.item.Item contaminated = IHContainerBlockEntity.contaminatedCounterpart(stack.getItem());
        if (contaminated == null) return null;
        ItemStack dirty = new ItemStack(contaminated, stack.getCount());
        if (stack.getTag() != null) dirty.setTag(stack.getTag().copy());
        return dirty;
    }
}
