package com.haephestus.immersiveHealth.sim;

/**
 * What a limb FEELS like on the body-sense screen. This is deliberately not a diagnosis.
 *
 * <p>Ported from the body-sense screen design (sample mods/body-sense-screen). Declaration
 * order is the priority order: when a limb has several sensations, the first one declared is
 * "dominant" and sets the bone colour and the first sentence of the description. (EnumSet
 * iterates in declaration order, so {@code LimbFeel.dominant()} relies on this.)
 *
 * <p>Colours are ARGB. A glow of 0 means "no glow". The palette is for feelings — never
 * clinical red or green. No colour here ever "means fracture" or "means infection".
 *
 * <p>Loader-free, pure: this enum knows nothing about Minecraft.
 */
public enum Sensation {
    /** Little or no information. The limb fades out of the figure. */
    NUMB(0xFF6E7380, 0x00000000),
    /** Sharp or deep pain. Hot orange, flickers. */
    PAIN(0xFFFFE3BD, 0xFFFF7A2F),
    /** Swelling, pulse, pressure. Slow rhythmic pulse. */
    THROB(0xFFF0D2C0, 0xFFFF7A2F),
    /** Cold creeping inward. Blue-violet. */
    COLD(0xFFB8C2FF, 0xFF6A78FF),
    /** Heat and prickling. Amber, shimmers. */
    FEVER(0xFFFFD9A0, 0xFFFFB347),
    /** Heavy, thin, unreliable. */
    WEAK(0xFFD8D2C4, 0x00000000);

    public final int bone;
    public final int glow;

    Sensation(int bone, int glow) {
        this.bone = bone;
        this.glow = glow;
    }
}
