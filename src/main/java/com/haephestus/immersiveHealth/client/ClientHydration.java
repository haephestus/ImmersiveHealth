package com.haephestus.immersiveHealth.client;

import com.haephestus.immersiveHealth.sim.Hydration;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * The client's copy of this player's water state.
 *
 * <p><b>Why this exists at all.</b> The two tiers live in a capability that only the server ticks
 * — {@code ThirstEvents} returns early on {@code isClientSide}. The capability is nonetheless
 * <i>attached</i> on the client, because {@code AttachCapabilitiesEvent} fires on both sides. So
 * a client-side read of {@code getHydrationFraction()} returns a real, plausible-looking number
 * that never changes: whatever the field was constructed with, forever. Reading the capability
 * straight from a HUD would therefore render a permanently full reservoir and a permanently
 * satisfied drive, which is not stale data, it is a lie the player cannot detect.
 *
 * <p>So the server pushes a snapshot instead, and everything client-side reads that. Values are
 * held as fractions rather than absolute amounts so the wire format does not have to carry pool
 * depths, and so a config change to pool size cannot desynchronise the display from the model.
 *
 * @param hydrationFraction how full the reservoir is, 0..1
 * @param driveFraction     the visible thirst, 0..1 (D-050) — the reservoir deficit tempered by
 *                          the fast pool's relief, computed server-side. 1 means worst (parched
 *                          and dry-mouthed), 0 means completely untroubled
 * @param symptom           the tier the body is currently expressing, derived server-side from
 *                          both fractions so the client cannot disagree with the model
 */
@OnlyIn(Dist.CLIENT)
public record ClientHydration(double hydrationFraction, double driveFraction,
                              Hydration.Symptom symptom) {

    /** What the HUD shows before the first packet lands: a full, satisfied, asymptomatic body. */
    public static final ClientHydration UNKNOWN = new ClientHydration(1.0, 0.0, Hydration.Symptom.NONE);

    private static volatile ClientHydration latest = UNKNOWN;

    /** True once the server has actually sent something, so the HUD can hide itself until then. */
    private static volatile boolean received;

    /**
     * Called from the network layer on the render thread, with values the channel has already
     * decoded. Takes primitives rather than a {@code FriendlyByteBuf} because the payload record
     * holds them by the time a handler runs.
     */
    public static void accept(double hydrationFraction, double driveFraction, int symptom) {
        latest = new ClientHydration(clamp01(hydrationFraction), clamp01(driveFraction),
                readSymptom(symptom));
        received = true;
    }

    /**
     * Reads a symptom ordinal without letting a bad or stale packet kill the render thread.
     *
     * <p>An out-of-range ordinal means the two sides disagree about the enum — a version skew, or
     * a hand-edited packet. {@code NONE} is the safe landing: the player sees no symptom line
     * rather than a crash on a cosmetic overlay, and the next packet corrects it either way.
     */
    private static Hydration.Symptom readSymptom(int ordinal) {
        Hydration.Symptom[] all = Hydration.Symptom.values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : Hydration.Symptom.NONE;
    }

    /**
     * Clamps on arrival rather than trusting the wire.
     *
     * <p>A float round trip cannot produce something wildly out of range on its own, but a
     * fraction above 1 would render a bar past its own track and a NaN would propagate into the
     * fill arithmetic, and both are far cheaper to refuse here than to debug from a screenshot.
     */
    private static double clamp01(double v) {
        if (Double.isNaN(v)) return 0.0;
        return Math.max(0.0, Math.min(1.0, v));
    }

    public static ClientHydration latest() {
        return latest;
    }

    /** True once at least one packet has arrived this session. */
    public static boolean hasData() {
        return received;
    }

    /**
     * Cleared on disconnect, so a relog cannot show the previous player's water state.
     *
     * <p>{@code received} goes back to false too, not just the snapshot: without it a player who
     * reconnects before the first packet lands would briefly see the previous body's numbers, and
     * the HUD's "hide until known" behaviour is what prevents that.
     */
    public static void clear() {
        latest = UNKNOWN;
        received = false;
    }
}