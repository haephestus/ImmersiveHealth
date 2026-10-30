package com.haephestus.immersiveHealth.sim;

import java.util.EnumSet;

/**
 * What the character perceives about one {@link BodyRegion}. Produced by
 * {@link PerceptionFilter} from the {@link BodyInjurySnapshot} truth.
 *
 * <p>Ported from the body-sense screen design. Loader-free, pure.
 *
 * @param kinds the sensations present, in Sensation declaration (priority) order
 * @param level overall strength, 0 (nothing) to 3 (overwhelming). Drives glow size on the figure.
 * @param wet   true when the character can feel warm wetness (bleeding they are aware of)
 * @param painLevel strength of the pain alone, 0 to 3. Drives the wording of the pain sentence,
 *                so a mild fever does not read as "white-hot pain".
 */
public record LimbFeel(EnumSet<Sensation> kinds, int level, boolean wet, int painLevel) {

    public static final LimbFeel NONE = new LimbFeel(EnumSet.noneOf(Sensation.class), 0, false, 0);

    public boolean has(Sensation s) {
        return kinds.contains(s);
    }

    /** The highest-priority sensation, or null when the limb feels normal. */
    public Sensation dominant() {
        return kinds.isEmpty() ? null : kinds.iterator().next();
    }
}
