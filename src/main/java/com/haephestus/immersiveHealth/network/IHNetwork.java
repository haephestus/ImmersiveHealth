package com.haephestus.immersiveHealth.network;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;
import com.haephestus.immersiveHealth.capabilities.BodyTemperature;
import com.haephestus.immersiveHealth.capabilities.BodyTemperatureProvider;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.InjuryProvider;
import com.haephestus.immersiveHealth.capabilities.Thirst;
import com.haephestus.immersiveHealth.capabilities.ThirstProvider;
import com.haephestus.immersiveHealth.compat.ColdSweatCompat;
import com.haephestus.immersiveHealth.content.BodyInjuryCodec;
import com.haephestus.immersiveHealth.sim.BodyInjurySnapshot;
import com.haephestus.immersiveHealth.sim.BodyVolumes;
import java.util.OptionalDouble;

/**
 * The mod's only network channel, carrying the examination panel and the two HUD snapshots (water
 * and felt symptoms) to the players who need them.
 *
 * <h2>Why a payload rather than the menu's own buffer</h2>
 * A menu's extra data can ride the open-screen packet: register the type with
 * {@code IForgeMenuType.create((id, inv, buf) -> new Menu(id, inv, buf))} and the client rebuilds
 * from the buffer. That is the documented pattern, and it works <b>when the menu is opened through
 * Forge</b>. {@code NetworkHooks.openScreen(player, provider, bufWriter)} sends a
 * {@code PlayMessages.OpenContainer} over Forge's play channel, and the client handler calls the
 * three-argument {@code MenuType.create(int, Inventory, FriendlyByteBuf)} with the real buffer. The
 * mod's machine menus open exactly that way (see {@code IHBlock}); this channel is independent of it.
 *
 * <p>The trap is the <b>vanilla</b> open path. {@code player.openMenu(provider)} sends a
 * {@code ClientboundOpenScreenPacket}, which carries no buffer, so the client falls back to the
 * two-argument {@code MenuType.create(int, Inventory)} and {@code IContainerFactory} forwards
 * {@code null}. A menu built from that buffer then throws
 * {@code NullPointerException: Cannot invoke "FriendlyByteBuf.readVarInt()" because "buf" is null},
 * and the screen never appears. So the rule is: buffered constructors are fine <em>if</em> the menu
 * is opened through {@code NetworkHooks.openScreen} — the vanilla path is the only broken one.
 *
 * <p>This channel is not about menus at all; it carries data a menu cannot (the examination panel
 * and the periodic hydration/symptom snapshots), so it does not depend on any of Forge's
 * open-screen internals.
 *
 * <h2>Handlers must mark the packet handled</h2>
 * Forge's five-argument {@code SimpleChannel.registerMessage} passes the consumer through
 * <em>unwrapped</em>: only {@code MessageBuilder.consumerMainThread} (and its network-thread
 * sibling) calls {@code context.setPacketHandled(true)}. {@code NetworkInstance.dispatch} returns
 * that flag, so a bare consumer leaves it {@code false}, {@code NetworkHooks.onCustomPayload}
 * reports the packet unhandled, and vanilla logs "Unknown custom packet identifier" for
 * <em>every</em> message — while still running the handler, on the Netty thread. Registration
 * therefore goes through {@code messageBuilder(...).consumerMainThread(...)}, which enqueues the work
 * on the main thread and marks the packet handled.
 */
public final class IHNetwork {

    private static final String PROTOCOL = "1";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ImmersiveHealth.MOD_ID, "main"),
            () -> PROTOCOL,
            PROTOCOL::equals,
            PROTOCOL::equals);

    private static boolean registered;

    private IHNetwork() {}

    /**
     * Idempotent, because {@code SimpleChannel} rejects duplicate message ids: a double
     * registration would crash the game rather than be silently tolerated. Called once, from the
     * mod constructor, on both sides.
     *
     * <p>Uses {@code consumerMainThread} rather than the bare five-argument {@code registerMessage}:
     * see the class javadoc for why the bare form leaves every packet looking unhandled.
     */
    public static synchronized void register() {
        if (registered) return;
        registered = true;
        CHANNEL.messageBuilder(PanelPacket.class, 0)
                .encoder(IHNetwork::encodePanel)
                .decoder(IHNetwork::decodePanel)
                .consumerMainThread(IHNetwork::handlePanel)
                .add();
        CHANNEL.messageBuilder(HydrationPacket.class, 1)
                .encoder(IHNetwork::encodeHydration)
                .decoder(IHNetwork::decodeHydration)
                .consumerMainThread(IHNetwork::handleHydration)
                .add();
        CHANNEL.messageBuilder(SymptomPacket.class, 2)
                .encoder(IHNetwork::encodeSymptoms)
                .decoder(IHNetwork::decodeSymptoms)
                .consumerMainThread(IHNetwork::handleSymptoms)
                .add();
        CHANNEL.messageBuilder(ApplyTreatmentToRegionPacket.class, 3)
                .encoder(ApplyTreatmentToRegionPacket::encode)
                .decoder(ApplyTreatmentToRegionPacket::decode)
                .consumerMainThread(ApplyTreatmentToRegionPacket::handle)
                .add();
        CHANNEL.messageBuilder(BodyInjuryPacket.class, 4)
                .encoder(IHNetwork::encodeBodyInjury)
                .decoder(IHNetwork::decodeBodyInjury)
                .consumerMainThread(IHNetwork::handleBodyInjury)
                .add();
        CHANNEL.messageBuilder(RequestBodyInjuryPacket.class, 5)
                .encoder(IHNetwork::encodeRequestBodyInjury)
                .decoder(IHNetwork::decodeRequestBodyInjury)
                .consumerMainThread(IHNetwork::handleRequestBodyInjury)
                .add();
    }

    /**
     * Sends a panel to one player.
     *
     * @param buf an already-serialised panel; encoding stays with the caller so this class needs
     *            no knowledge of {@code BloodPanelCodec}
     */
    public static void sendPanel(ServerPlayer player, FriendlyByteBuf buf) {
        byte[] bytes = new byte[buf.readableBytes()];
        buf.readBytes(bytes);
        sendPanel(player, bytes);
    }

    /**
     * Sends an already-serialised panel.
     *
     * <p>A <b>zero-length payload means "no panel"</b> and clears the client's copy. That is
     * distinct from sending nothing at all: {@code ClientPanelHolder} is static and survives
     * the screen, so a screen opened with no sample must actively clear the previous reading
     * rather than inherit it.
     */
    public static void sendPanel(ServerPlayer player, byte[] payload) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new PanelPacket(payload));
    }

    /**
     * Sends this player's water snapshot to them.
     *
     * <p>Sent on a cadence from {@code ThirstEvents} rather than on every change, because both
     * tiers move every tick and neither the HUD nor the panel needs tick resolution. See
     * {@code ThirstEvents} for the throttle and why it is not simply "when the value changes".
     *
     * @param hydrationFraction reservoir share, 0..1
     * @param thirstFraction    drive share, 0..1, higher meaning thirstier
     * @param symptom           the tier the server's model derived, by ordinal
     */
    public static void sendHydration(ServerPlayer player, double hydrationFraction,
                                     double thirstFraction, int symptom) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new HydrationPacket(hydrationFraction, thirstFraction, symptom));
    }

    /**
     * Sends this player's felt-symptom snapshot to them.
     *
     * <p>Sent on a fixed cadence from {@code DiseaseEvents}, on the same rationale as
     * {@link #sendHydration}: the severities move every tick and the HUD only needs to not lie,
     * so an unconditional low-rate push beats a delta check that can miss a slow crossing.
     *
     * @param fever   how strongly the body feels fever, 0..1
     * @param pain    how strongly the body feels pain, 0..1
     * @param fatigue how strongly the body feels fatigue, 0..1
     */
    public static void sendSymptoms(ServerPlayer player, double fever, double pain, double fatigue) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new SymptomPacket(fever, pain, fatigue));
    }

    /**
     * Captures this player's body-injury state from the capabilities and sends it to them.
     *
     * <p>The one place the snapshot is produced, so the request handler and the treatment handler
     * cannot drift in how they build it. Server-side only — it reads the {@code Injury} capability,
     * which the client does not have.
     *
     * <p>Alongside the regional state it supplies the body-wide scalars the sense layer needs:
     * blood loss from the vascular compartment, and core temperature from Cold Sweat's BODY trait
     * (or the fallback model when Cold Sweat is absent), mapped onto a Celsius scale for the
     * perception thresholds.
     */
    public static void sendBodyInjury(ServerPlayer player) {
        Injury injury = player.getCapability(InjuryProvider.INJURY).orElse(null);
        BodyInjurySnapshot snapshot = injury == null
                ? BodyInjurySnapshot.empty()
                : BodyInjurySnapshot.capture(injury, bloodLossOf(player), coreTempOf(player));
        FriendlyByteBuf buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        BodyInjuryCodec.write(buf, snapshot);
        byte[] bytes = new byte[buf.readableBytes()];
        buf.readBytes(bytes);
        buf.release();
        sendBodyInjury(player, bytes);
    }

    /**
     * Whole-body blood-volume deficit, 0 through 1, from the vascular compartment. A player
     * who has never been hurt reads exactly zero.
     */
    private static float bloodLossOf(ServerPlayer player) {
        Thirst thirst = player.getCapability(ThirstProvider.THIRST).orElse(null);
        if (thirst == null) {
            return 0f;
        }
        float deficit = 1f - (float) (thirst.getVascular() / BodyVolumes.VASCULAR_SETPOINT);
        return Math.max(0f, Math.min(1f, deficit));
    }

    /**
     * Core temperature in degrees Celsius. Cold Sweat's BODY scale (-100..100) maps onto
     * 31.5°C..41.5°C at 0.05°C per unit, so a neutral body sits at 36.5°C, a freezing body
     * crosses the 36.0°C chill threshold well before damage, and an overheating one reaches
     * the 37.8°C fever threshold past the comfortable band. The mod's own fallback capability
     * uses the same scale (see {@code com.haephestus.immersiveHealth.compat.ColdSweatCompat}).
     */
    private static float coreTempOf(ServerPlayer player) {
        OptionalDouble coldSweat = ColdSweatCompat.getBodyTemperature(player);
        if (coldSweat.isPresent()) {
            return 36.5f + (float) coldSweat.getAsDouble() * 0.05f;
        }
        BodyTemperature fallback = player.getCapability(BodyTemperatureProvider.BODY_TEMPERATURE).orElse(null);
        if (fallback == null) {
            return 36.5f;
        }
        return 36.5f + (float) fallback.getTemperature() * 0.05f;
    }

    /** Sends an already-serialised body snapshot to one player. Zero length clears the client. */
    public static void sendBodyInjury(ServerPlayer player, byte[] payload) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new BodyInjuryPacket(payload));
    }

    /** Asks the server for this client's body snapshot. Sent when the body panel opens. */
    public static void requestBodyInjury() {
        CHANNEL.sendToServer(new RequestBodyInjuryPacket());
    }

    /**
     * Opaque holder. Decoding is deliberately not attempted at construction time.
     */
    private record PanelPacket(byte[] data) {}

    /** Three primitives: two floats and a varint, because the HUD is the only consumer. */
    private record HydrationPacket(double hydrationFraction, double thirstFraction, int symptom) {}

    /** Three floats, one per felt symptom, because the HUD's icons are the only consumer. */
    private record SymptomPacket(double fever, double pain, double fatigue) {}

    private static void encodePanel(PanelPacket packet, FriendlyByteBuf out) {
        out.writeVarInt(packet.data().length);
        out.writeBytes(packet.data());
    }

    private static PanelPacket decodePanel(FriendlyByteBuf in) {
        int length = in.readVarInt();
        byte[] bytes = new byte[length];
        in.readBytes(bytes);
        return new PanelPacket(bytes);
    }

    private static void encodeHydration(HydrationPacket packet, FriendlyByteBuf out) {
        out.writeFloat((float) packet.hydrationFraction());
        out.writeFloat((float) packet.thirstFraction());
        out.writeVarInt(packet.symptom());
    }

    private static HydrationPacket decodeHydration(FriendlyByteBuf in) {
        return new HydrationPacket(in.readFloat(), in.readFloat(), in.readVarInt());
    }

    private static void encodeSymptoms(SymptomPacket packet, FriendlyByteBuf out) {
        out.writeFloat((float) packet.fever());
        out.writeFloat((float) packet.pain());
        out.writeFloat((float) packet.fatigue());
    }

    private static SymptomPacket decodeSymptoms(FriendlyByteBuf in) {
        return new SymptomPacket(in.readFloat(), in.readFloat(), in.readFloat());
    }

    /**
     * Hands the panel to the client-side holder.
     *
     * <p>Referenced by qualified name and never imported, because this class loads on a
     * dedicated server and {@code ClientPanelHolder} is a client-only class. Java resolves the
     * reference only when this instruction executes, which the network layer guarantees is
     * client-side — importing it would put the class on the server's constant pool instead.
     */
    private static void handlePanel(PanelPacket packet, Supplier<NetworkEvent.Context> context) {
        com.haephestus.immersiveHealth.client.ClientPanelHolder.accept(packet.data());
    }

    /**
     * Referenced by qualified name for the same reason as {@link #handlePanel}: this class loads
     * on a dedicated server and the holder is client-only, so importing it would put a
     * client-only class on the server's constant pool.
     *
     * <p>The record's own fields are forwarded rather than a buffer, because
     * {@code SimpleChannel} has already decoded them by the time a handler runs. Re-wrapping
     * them to be re-read would be a pointless round trip through a pool.
     */
    private static void handleHydration(HydrationPacket packet, Supplier<NetworkEvent.Context> context) {
        com.haephestus.immersiveHealth.client.ClientHydration.accept(
                packet.hydrationFraction(), packet.thirstFraction(), packet.symptom());
    }

    /**
     * Referenced by qualified name for the same reason as the others: this class loads on a
     * dedicated server and the holder is client-only.
     */
    private static void handleSymptoms(SymptomPacket packet, Supplier<NetworkEvent.Context> context) {
        com.haephestus.immersiveHealth.client.ClientSymptomState.accept(
                packet.fever(), packet.pain(), packet.fatigue());
    }

    /** Serialised {@link BodyInjurySnapshot}; opaque like {@link PanelPacket}. */
    private record BodyInjuryPacket(byte[] data) {}

    /** Empty C2S request: "send me my body snapshot" (the body panel opened). */
    private record RequestBodyInjuryPacket() {}

    private static void encodeBodyInjury(BodyInjuryPacket packet, FriendlyByteBuf out) {
        out.writeVarInt(packet.data().length);
        out.writeBytes(packet.data());
    }

    private static BodyInjuryPacket decodeBodyInjury(FriendlyByteBuf in) {
        int length = in.readVarInt();
        byte[] bytes = new byte[length];
        in.readBytes(bytes);
        return new BodyInjuryPacket(bytes);
    }

    private static void encodeRequestBodyInjury(RequestBodyInjuryPacket packet, FriendlyByteBuf out) {
        // No fields.
    }

    private static RequestBodyInjuryPacket decodeRequestBodyInjury(FriendlyByteBuf in) {
        return new RequestBodyInjuryPacket();
    }

    /** Hands the body snapshot to the client-side holder; qualified for the same reason as panel. */
    private static void handleBodyInjury(BodyInjuryPacket packet, Supplier<NetworkEvent.Context> context) {
        com.haephestus.immersiveHealth.client.ClientBodyInjuryHolder.accept(packet.data());
    }

    /** The body panel opened: answer with this player's current snapshot. */
    private static void handleRequestBodyInjury(RequestBodyInjuryPacket packet,
                                                Supplier<NetworkEvent.Context> context) {
        ServerPlayer player = context.get().getSender();
        if (player != null) {
            sendBodyInjury(player);
        }
    }
}
