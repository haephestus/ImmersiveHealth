package com.haephestus.immersiveHealth.sim;

/**
 * Decides which part of a symptom tier survives a configured strength.
 *
 * <p>Kept as pure arithmetic in {@code sim} rather than inlined into the event handler so it can
 * be tested without a Forge config or a server, which is the same reason
 * {@link Hydration#symptomOf} lives where it does. {@code ThirstEvents} owns <em>which</em>
 * effect sits on which tier; this owns <em>whether</em> a strength reaches an amplitude.
 *
 * <p><b>This is a threshold, not a curve, and that is forced by vanilla.</b> A
 * {@code MobEffectInstance}'s amplitude is an integer at whole levels — there is no 40% nausea.
 * A strength of 0.4 therefore cannot mean "40% of amplitude 1"; it can only mean "amplitude 0
 * is still on, amplitude 1 is not". Trying to fake continuous scaling by scaling the magnitude
 * of the effect would just re-apply it with a shorter duration, which is not the same thing and
 * would misrepresent what the slider does.
 *
 * <p>Ordering is deliberate: amplitude-1 effects drop out before amplitude-0 ones. A player
 * turning severity down loses the worst component of the worst tier while the mild tier keeps
 * working, so the ladder stays readable instead of everything vanishing at once.
 */
public final class SymptomScaling {

    private SymptomScaling() {}

    /**
     * @param strength configured 0..1 strength for this effect group
     * @param amplifier the amplitude the tier is asking for
     * @return whether that amplitude should actually be applied
     */
    public static boolean applies(double strength, int amplifier) {
        if (strength <= 0.0) return false;
        // Amplitude 0 is the mildest thing an effect can be, so any positive strength keeps it.
        // Amplitude 1 and above need the slider to be at least part way there, otherwise every
        // slider position below 1.0 would collapse the whole ladder to nothing.
        return amplifier <= 0 || strength >= 1.0;
    }

    /** Combined strength of the ladder slider and the nausea-only slider. */
    public static double nausea(double ladder, double confusion) {
        return ladder * confusion;
    }
}