package com.haephestus.immersiveHealth.client;

import com.haephestus.immersiveHealth.sim.BodyInjurySnapshot;
import com.haephestus.immersiveHealth.sim.TrueLimbState;

import net.minecraft.client.gui.GuiGraphics;

/**
 * Whole-screen symptoms: the same sensations as the body map, pushed out to the edges of the view.
 *
 * <pre>
 *   heavy bleeding   red edges that pulse like a heartbeat
 *   shock            dark tunnel vision
 *   cold             blue-violet edges
 *   fever            warm amber edges, slow swell
 * </pre>
 *
 * <p>Only the strongest applies at one time, in the order above. Ported from the body-sense
 * screen design; now fed from the {@link BodyInjurySnapshot} truth.
 */
public final class ScreenFx {

    private ScreenFx() {
    }

    public static void render(GuiGraphics g, int w, int h, BodyInjurySnapshot t, long timeMs) {
        boolean bleeding = t.bloodLoss() > 0.15f;
        float coldest = 0f;
        for (int i = 0; i < t.count(); i++) {
            TrueLimbState s = TrueLimbState.from(t.limb(i));
            bleeding |= s.bleeding() > 0.3f;
            coldest = Math.max(coldest, s.cold());
        }

        if (bleeding) {
            vignette(g, w, h, 0xB3202C, 1.4f * heartbeat(timeMs));
        } else if (t.shock() > 0.5f) {
            vignette(g, w, h, 0x050408, 3.0f * t.shock());
        } else if (coldest > 0.4f || t.coreTemp() < 35.5f) {
            vignette(g, w, h, 0x6A78FF, 1.6f);
        } else if (t.coreTemp() > 38.3f) {
            float swell = 0.85f + 0.15f * (float) Math.sin(timeMs / 1000f * 2.1f);
            vignette(g, w, h, 0xFFB347, 1.3f * swell);
        }
    }

    /** A double beat every 1.1 seconds: a strong beat, then a weaker one. Returns 0.55 to 1.0. */
    static float heartbeat(long timeMs) {
        float p = (timeMs % 1100L) / 1100f;
        double first = Math.exp(-Math.pow((p - 0.18) * 14.0, 2.0));
        double second = Math.exp(-Math.pow((p - 0.40) * 14.0, 2.0)) * 0.5;
        return 0.55f + 0.45f * (float) Math.max(first, second);
    }

    /** Concentric rings from the screen edge inward, each a little more transparent than the last. */
    static void vignette(GuiGraphics g, int w, int h, int rgb, float strength) {
        final int steps = 16;
        int step = Math.max(3, Math.min(w, h) / 48);
        for (int i = 0; i < steps; i++) {
            float k = 1f - i / (float) steps;
            int a = Math.min(255, (int) (strength * 0x30 * k * k));
            if (a <= 0) {
                continue;
            }
            int c = (a << 24) | (rgb & 0x00FFFFFF);
            int o = i * step;
            int n = (i + 1) * step;
            g.fill(o, o, w - o, n, c);                 // top
            g.fill(o, h - n, w - o, h - o, c);         // bottom
            g.fill(o, n, n, h - n, c);                 // left
            g.fill(w - n, n, w - o, h - n, c);         // right
        }
    }
}
