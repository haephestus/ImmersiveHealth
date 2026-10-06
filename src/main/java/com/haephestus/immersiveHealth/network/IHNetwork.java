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

/**
 * The mod's only network channel, carrying the examination panel to the player who opened it.
 *
 * <h2>Why this exists at all</h2>
 * The obvious way to ship a menu's extra data is the {@code FriendlyByteBuf} constructor:
 * register the type with {@code IForgeMenuType.create((id, inv, buf) -> new Menu(id, inv, buf))}
 * and the client rebuilds from the buffer. That is the documented pattern and it <b>cannot work
 * on Forge 47.3.0</b>. Verified by decompiling the runtime jar:
 *
 * <pre>
 *   ClientPacketListener.handleOpenScreen -&gt; MenuScreens.create(MenuType, Minecraft, int, Component)
 *     -&gt; ScreenConstructor.fromPacket        (Forge's own default hook)
 *          MenuType.create(int, Inventory)     (two args — there is no buffer to pass)
 *            -&gt; IContainerFactory.create(id, inv, null)
 * </pre>
 *
 * The buffered {@code IContainerFactory.create} overload has exactly one caller in the entire
 * runtime jar, and that caller is {@code MenuType}'s own two-arg method, which forwards
 * {@code null} by design. {@code ClientboundOpenScreenPacket} exposes no buffer accessor, and
 * {@code fromPacket} — the one hook Forge added for this — is not given one either. So the buffer
 * is structurally unreachable on the client, and a menu built that way throws
 * {@code NullPointerException: Cannot invoke "FriendlyByteBuf.readVarInt()" because "buf" is null}
 * on every open. Confirmed identical on 47.0.19, so it is not a regression within 47.x.
 *
 * <p>The symptom is unusually nasty: registration succeeds, the server opens the menu, the
 * client throws while constructing it, and the screen simply never appears.
 *
 * <p>Hence a payload. It does not depend on any of Forge's open-screen internals.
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
     * Idempotent, because it is called from common setup and the client setup path may also
     * reach it. {@code SimpleChannel} rejects duplicate message ids, so double registration
     * would crash the game rather than being silently tolerated.
     */
    public static synchronized void register() {
        if (registered) return;
        registered = true;
        CHANNEL.registerMessage(0, PanelPacket.class,
                IHNetwork::encodePanel,
                IHNetwork::decodePanel,
                IHNetwork::handlePanel);
        CHANNEL.registerMessage(1, HydrationPacket.class,
                IHNetwork::encodeHydration,
                IHNetwork::decodeHydration,
                IHNetwork::handleHydration);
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
     * Opaque holder. Decoding is deliberately not attempted at construction time.
     */
    private record PanelPacket(byte[] data) {}

    /** Three primitives: two floats and a varint, because the HUD is the only consumer. */
    private record HydrationPacket(double hydrationFraction, double thirstFraction, int symptom) {}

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
}
