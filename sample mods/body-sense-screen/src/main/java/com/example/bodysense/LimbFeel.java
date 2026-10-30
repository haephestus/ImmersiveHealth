package com.example.bodysense;

import java.util.EnumSet;

/**
 * What the character perceives about one limb. Produced by {@link PerceptionFilter}.
 *
 * @param kinds the sensations present, in Sensation declaration (priority) order
 * @param level     overall strength, 0 (nothing) to 3 (overwhelming). Drives glow size.
 * @param wet       true when the character can feel warm wetness (bleeding they are aware of)
 * @param painLevel strength of the pain alone, 0 to 3. Drives the wording of the pain sentence,
 *                  so a mild infection with a high fever does not read as "white-hot pain".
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
