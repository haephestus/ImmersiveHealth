package com.haephestus.immersiveHealth.client;

import com.haephestus.immersiveHealth.content.BloodPanelCodec;
import com.haephestus.immersiveHealth.sim.BloodPanel;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Holds the most recent panel the server has sent this client.
 *
 * <p>Exists because the panel cannot travel through the open-screen packet on Forge 47.3.0 —
 * see {@code IHNetwork} for the decompiled proof. The payload arrives on a channel, but the menu
 * is constructed <i>before</i> that payload is handled, so a menu that snapshotted the panel in
 * its constructor would show stale or empty data.
 *
 * <p>So the screen reads from here every frame instead. That ordering is deliberate: the
 * open-screen packet and the payload are independent, and which lands first is not guaranteed.
 * Polling makes the screen correct under either arrival order, at the cost of a field read per
 * frame — which is free next to the fill and draw calls already happening.
 */
@OnlyIn(Dist.CLIENT)
public final class ClientPanelHolder {

    private static volatile BloodPanel latest;

    private ClientPanelHolder() {}

    /** Called from the network layer on the render thread. */
    public static void accept(byte[] data) {
        // A zero-length payload is the server saying "no sample was held". This field is static
        // and outlives the screen, so without an explicit clear here a table opened with no
        // sample would render the previous reading — a fabricated result on a diagnostic screen.
        if (data == null || data.length == 0) {
            latest = null;
            return;
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
        try {
            latest = BloodPanelCodec.read(buf);
        } finally {
            // The buffer is a view over the payload's array; releasing it is what stops the
            // decoder's temporary allocations from being handed back to the pool while still
            // referenced.
            buf.release();
        }
    }

    /** The most recent panel, or null if none has arrived yet. */
    public static BloodPanel latest() {
        return latest;
    }

    /** Cleared on disconnect so a relog cannot show the previous player's body. */
    public static void clear() {
        latest = null;
    }
}
