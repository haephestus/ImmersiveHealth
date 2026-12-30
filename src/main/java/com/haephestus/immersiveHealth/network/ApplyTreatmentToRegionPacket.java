package com.haephestus.immersiveHealth.network;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Dressing;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.InjuryProvider;
import com.haephestus.immersiveHealth.content.DiseaseFramework;
import com.haephestus.immersiveHealth.content.ModItems;
import com.haephestus.immersiveHealth.content.instinct.Treatment;
import com.haephestus.immersiveHealth.content.instinct.TreatmentType;
import com.haephestus.immersiveHealth.content.medication.ContainerDoses;
import com.haephestus.immersiveHealth.content.medication.FilledCoagulantBottleItem;
import com.haephestus.immersiveHealth.sim.WoundCare;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

import java.util.Locale;
import java.util.function.Supplier;

/**
 * "Apply this treatment to this region", sent when the player clicks a limb in the body panel.
 *
 * <p><b>This is the panel flow.</b> The player does not have to be holding the item; the server
 * finds the matching one in the inventory and spends it, and only when the treatment actually
 * sticks (except a clotting agent, which is spent on any use). The held-item flow is separate and
 * lives in {@link Treatment} — this packet never touches it.
 *
 * <p>When the panel opens it sends this to ask for a snapshot; see {@code RequestBodyInjuryPacket}.
 * On every application the server re-pushes the snapshot so the open panel updates without the
 * client guessing.
 */
public class ApplyTreatmentToRegionPacket {

    private final TreatmentType type;
    private final BodyRegion region;
    private final boolean consumeFromInventory;

    public ApplyTreatmentToRegionPacket(TreatmentType type, BodyRegion region, boolean consumeFromInventory) {
        this.type = type;
        this.region = region;
        this.consumeFromInventory = consumeFromInventory;
    }

    public static void encode(ApplyTreatmentToRegionPacket pkt, FriendlyByteBuf buf) {
        buf.writeEnum(pkt.type);
        buf.writeEnum(pkt.region);
        buf.writeBoolean(pkt.consumeFromInventory);
    }

    public static ApplyTreatmentToRegionPacket decode(FriendlyByteBuf buf) {
        return new ApplyTreatmentToRegionPacket(
                buf.readEnum(TreatmentType.class),
                buf.readEnum(BodyRegion.class),
                buf.readBoolean());
    }

    public static void handle(ApplyTreatmentToRegionPacket pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) {
                return;
            }
            Injury injury = player.getCapability(InjuryProvider.INJURY).orElse(null);
            if (injury == null) {
                return;
            }

            // Resolve the source stack first. In the inventory flow an empty result is a real
            // no-op, not a phantom success: without an item there is nothing to spend. The
            // REMOVE operation is the exception — it spends no item (it un-does state), so it
            // skips the source requirement entirely.
            boolean spendsItem = pkt.type != TreatmentType.REMOVE;
            ItemStack source = spendsItem
                    ? (pkt.consumeFromInventory
                            ? findInInventory(player, pkt.type)
                            : player.getItemInHand(InteractionHand.MAIN_HAND))
                    : ItemStack.EMPTY;
            if (spendsItem && source.isEmpty()) {
                player.displayClientMessage(
                        Component.translatable("message.immersivehealth.treatment.no_item"), true);
                return;
            }

            WoundCare.Outcome outcome = apply(player, injury, pkt.region, pkt.type);
            boolean applied = outcome == WoundCare.Outcome.APPLIED;
            boolean consume = applied || pkt.type == TreatmentType.CLOTTING;
            if (spendsItem && consume && !player.getAbilities().instabuild) {
                // The coagulant bottles are dose-bearing containers: the panel consumes one
                // DOSE per application, not the bottle — and turns it into the empty
                // injection bottle when the last dose is spent. Everything else is discrete.
                if (source.getItem() instanceof FilledCoagulantBottleItem bottle) {
                    if (ContainerDoses.decrementOrFull(source, FilledCoagulantBottleItem.MAX_DOSES) == 0) {
                        swapToEmptyBottle(player, source);
                    }
                } else {
                    source.shrink(1);
                }
            }

            player.displayClientMessage(
                    Component.translatable("message.immersivehealth.treatment."
                            + outcome.name().toLowerCase(Locale.ROOT)), true);

            // Push the new regional state so the panel reflects it at once.
            IHNetwork.sendBodyInjury(player);
        });
        ctx.get().setPacketHandled(true);
    }

    private static WoundCare.Outcome apply(ServerPlayer player, Injury injury, BodyRegion region,
                                            TreatmentType type) {
        return switch (type) {
            case BANDAGE -> Treatment.bandage(injury, region);
            case CLOTTING -> Treatment.clotting(injury, region);
            case TOURNIQUET -> Treatment.tourniquet(injury, region);
            // Splint and disinfect both reach the disease model (a dislocation reduced, a wound
            // infection prevented), so both need the player; the other operations are purely regional.
            case SPLINT -> Treatment.splint(player, injury, region);
            case DISINFECT -> Treatment.disinfect(player, injury, region);
            case REMOVE -> remove(player, injury, region);
        };
    }

    /**
     * Strips a region down bare: the splint (if any) and then the dressing (if any) come off.
     * Both, in one click, because "Remove" with two stacked treatments is not two decisions the
     * player has names for — the details pane already shows what is on there.
     *
     * <p><b>Removal yields.</b> What comes off goes back as an item: a bandage returns as a
     * BLOODIED_BANDAGE (used dressings are not re-usable), a tourniquet returns as itself (it is
     * made to be loosened and re-tied). A splint returns nothing — an improvised rig is cut
     * apart to come off. The yields only run here, on a deliberate removal; the exertion
     * knock-off in {@code WoundCareEvents} gives nothing, because that fires mid-sprint over and
     * over and would flood the inventory.
     */
    private static WoundCare.Outcome remove(ServerPlayer player, Injury injury, BodyRegion region) {
        Injury.RegionState state = injury.get(region);
        // Read the dressing BEFORE removeDressing clears it: what came off decides the yield.
        Dressing dressing = state.getDressing();
        boolean externallyBled = wasExternallyBleeding(state);
        boolean splintOff = state.isSplinted() && WoundCare.removeSplint(injury, region);
        boolean dressingOff = WoundCare.removeDressing(injury, region);
        if (!splintOff && !dressingOff) {
            return WoundCare.Outcome.NOTHING_TO_TREAT;
        }
        if (dressingOff) {
            switch (dressing) {
                case BANDAGE -> yieldItem(player, new ItemStack(
                        externallyBled ? ModItems.BLOODIED_BANDAGE.get() : ModItems.BANDAGE.get()));
                case TOURNIQUET -> yieldItem(player, new ItemStack(ModItems.TOURNIQUET.get()));
                case NONE -> { }
            }
        }
        if (splintOff) {
            yieldItem(player, new ItemStack(ModItems.BONEFIXATIONBANDS.get()));
        }
        return WoundCare.Outcome.REMOVED;
    }

    /**
     * A bandage comes back bloodied if it was used on an externally bleeding wound; a clean
     * removal (no active external bleed) returns it reusable. Checked before stripping so the
     * region's wound state still reflects what the dressing was holding.
     */
    private static boolean wasExternallyBleeding(Injury.RegionState state) {
        for (com.haephestus.immersiveHealth.capabilities.WoundType wound : state.getWounds()) {
            if (wound.isExternalBleeder()) {
                return true;
            }
        }
        return false;
    }

    /** Adds to the inventory, or drops at the player when it is full — never destroys the item. */
    private static void yieldItem(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    /**
     * Empties a dose-bearing coagulant bottle in place: the inventory slot that held the
     * spent bottle now holds {@code emptyinjectionbottle}, the same hand-back the held-item
     * flow does. The bottle stack is a live reference into the inventory, so the slot is
     * found by identity rather than re-scanning by item type.
     */
    private static void swapToEmptyBottle(ServerPlayer player, ItemStack bottle) {
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i) == bottle) {
                inv.setItem(i, ModItems.EMPTYINJECTIONBOTTLE.get().getDefaultInstance());
                return;
            }
        }
    }

    private static ItemStack findInInventory(ServerPlayer player, TreatmentType type) {        Item wanted = itemFor(type);
        if (wanted == null) {
            return ItemStack.EMPTY;
        }
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty() && stack.getItem() == wanted) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    /** Exact item identity, so a bandage can never be spent as a tourniquet. */
    private static Item itemFor(TreatmentType type) {
        return switch (type) {
            case BANDAGE -> ModItems.BANDAGE.get();
            case CLOTTING -> ModItems.CLOTTING_AGENT.get();
            case TOURNIQUET -> ModItems.TOURNIQUET.get();
            case SPLINT -> ModItems.BONEFIXATIONBANDS.get();
            case DISINFECT -> ModItems.DISINFECTIONTAPES.get();
            // Never consulted: the REMOVE operation spends no item and the source resolution
            // is skipped for it. Null only to keep the switch exhaustive.
            case REMOVE -> null;
        };
    }
}
