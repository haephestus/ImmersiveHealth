package com.haephestus.immersiveHealth.client;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * The client's copy of this player's felt symptoms: fever, pain, fatigue.
 *
 * <p><b>Why this exists at all.</b> The disease state lives in the {@code Ailments} capability,
 * which only the server ticks — {@code DiseaseEvents} returns early on {@code isClientSide}. The
 * capability is nonetheless attached on the client, so a client read would report a permanently
 * healthy body: real-looking numbers that never change, exactly the lie {@code ClientHydration}
 * documents for water. So the server pushes a snapshot instead, and the HUD reads that.
 *
 * <p>Values are severities, 0..1, already scaled by the source's symptom-strength config
 * <em>server-side</em>, so the client never needs to know which config applied. 0 means the body
 * does not feel the symptom; the HUD draws an icon only above 0.
 *
 * @param fever   how strongly the body feels fever, 0..1
 * @param pain    how strongly the body feels pain, 0..1
 * @param fatigue how strongly the body feels fatigue, 0..1
 */
@OnlyIn(Dist.CLIENT)
public record ClientSymptomState(double fever, double pain, double fatigue) {

    /** What the HUD shows before the first packet lands: a body feeling nothing. */
    public static final ClientSymptomState UNKNOWN = new ClientSymptomState(0.0, 0.0, 0.0);

    private static volatile ClientSymptomState latest = UNKNOWN;

    /** True once the server has actually sent something, so the HUD can hide itself until then. */
    private static volatile boolean received;

    /**
     * Called from the network layer on the render thread. Same contract as
     * {@link ClientHydration#accept}: primitives, clamped on arrival rather than trusted.
     */
    public static void accept(double fever, double pain, double fatigue) {
        latest = new ClientSymptomState(clamp01(fever), clamp01(pain), clamp01(fatigue));
        received = true;
    }

    private static double clamp01(double v) {
        if (Double.isNaN(v)) return 0.0;
        return Math.max(0.0, Math.min(1.0, v));
    }

    public static ClientSymptomState latest() {
        return latest;
    }

    /** True once at least one packet has arrived this session. */
    public static boolean hasData() {
        return received;
    }

    /**
     * Cleared on disconnect, so a relog cannot show the previous player's symptoms.
     */
    public static void clear() {
        latest = UNKNOWN;
        received = false;
    }
}