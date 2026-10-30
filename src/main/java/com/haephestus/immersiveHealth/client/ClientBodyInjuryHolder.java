package com.haephestus.immersiveHealth.client;

import com.haephestus.immersiveHealth.content.BodyInjuryCodec;
import com.haephestus.immersiveHealth.sim.BodyInjurySnapshot;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Holds the most recent body-injury snapshot the server has sent this client.
 *
 * <p>The twin of {@link ClientPanelHolder}, for the same reason: the {@code Injury} capability is
 * server-authoritative and is never synced, so a client screen that wants to draw the body has to
 * be fed. The server captures a {@link BodyInjurySnapshot}, serialises it with
 * {@link BodyInjuryCodec}, and pushes it; the screen reads it from here every frame.
 *
 * <p>It survives the screen (the body panel is opened and closed freely), so a join must be able
 * to clear it — see {@code ClientLifecycleEvents}. A null value means "nothing received yet",
 * which the screen renders as an unreadable body rather than a full-health lie.
 */
@OnlyIn(Dist.CLIENT)
public final class ClientBodyInjuryHolder {

    private static BodyInjurySnapshot latest;

    private ClientBodyInjuryHolder() {}

    /** Called from the network handler with the serialised snapshot. */
    public static void accept(byte[] payload) {
        if (payload == null || payload.length == 0) {
            latest = null;
            return;
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(payload));
        try {
            latest = BodyInjuryCodec.read(buf);
        } finally {
            buf.release();
        }
    }

    /** The most recent snapshot, or null if none has been received. */
    public static BodyInjurySnapshot latest() {
        return latest;
    }

    public static void clear() {
        latest = null;
    }
}
