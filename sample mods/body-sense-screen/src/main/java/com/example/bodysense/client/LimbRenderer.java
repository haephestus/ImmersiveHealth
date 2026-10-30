package com.example.bodysense.client;

import com.example.bodysense.Limb;
import com.example.bodysense.LimbFeel;
import com.example.bodysense.Sensation;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Draws one limb of the pixel skeleton so that it LOOKS like how it feels.
 *
 * Call it with the pose stack already translated and scaled to stage space (see BodySenseScreen),
 * so every coordinate here is in the 220 x 360 stage.
 *
 * Effects per sensation:
 *   PAIN   hot orange glow, brief flicker
 *   THROB  slow pulse, limb grows about 6 percent
 *   NUMB   faded to ~40 percent, grey, dashed outline, no glow
 *   COLD   blue-violet bones and glow
 *   FEVER  amber glow, gentle shimmer
 *   WEAK   limb drawn about 22 percent narrower
 *   wet    a dark red patch with drips below it
 */
public final class LimbRenderer {

    private static final int DEFAULT_BONE = 0xFFD8D2C4;
    private static final int HOLE = 0xFF0B0A0F;
    private static final int OUTLINE = 0xFF5B606C;
    private static final int SELECT = 0xFFF2EAD3;
    private static final int BLOOD = 0xFFB3202C;
    private static final int BLOOD_DARK = 0xFF8A1520;

    private LimbRenderer() {
    }

    public static void render(GuiGraphics g, Limb limb, LimbFeel f, long timeMs, boolean selected) {
        float t = timeMs / 1000f;

        Sensation dom = f.dominant();
        int bone = dom == null ? DEFAULT_BONE : dom.bone;
        int glow = 0;
        for (Sensation s : f.kinds()) {
            if (s.glow != 0) {
                glow = s.glow;
                break;
            }
        }

        float alpha = 1f;
        float sx = 1f;
        float sy = 1f;
        if (f.has(Sensation.PAIN) && (timeMs / 110) % 9 == 0) {
            alpha *= 0.75f;
        }
        if (f.has(Sensation.FEVER)) {
            alpha *= 0.9f + 0.1f * (float) Math.sin(t * 2.4f);
        }
        if (f.has(Sensation.THROB)) {
            float p = 1f + 0.06f * (0.5f + 0.5f * (float) Math.sin(t * 4.8f));
            sx = p;
            sy = p;
        }
        if (f.has(Sensation.WEAK)) {
            sx *= 0.78f;
        }
        boolean numb = f.has(Sensation.NUMB);
        if (numb) {
            alpha *= 0.42f;
        }

        int[] b = limb.bounds();
        float pivotX = (b[0] + b[2]) / 2f;
        float pivotY = b[1];

        g.pose().pushPose();
        g.pose().translate(pivotX, pivotY, 0f);
        g.pose().scale(sx, sy, 1f);
        g.pose().translate(-pivotX, -pivotY, 0f);

        if (glow != 0 && f.level() > 0 && !numb) {
            for (int i = 3; i >= 1; i--) {
                int e = i + f.level() - 1;
                int a = (int) (alpha * (0x22 + 0x10 * f.level()) / i);
                int color = withAlpha(glow, a);
                for (Limb.Bone bn : limb.bones()) {
                    if (!bn.hole()) {
                        g.fill(bn.x() - e, bn.y() - e, bn.x() + bn.w() + e, bn.y() + bn.h() + e, color);
                    }
                }
            }
        }

        for (Limb.Bone bn : limb.bones()) {
            int color = bn.hole() ? HOLE : scaleAlpha(bone, alpha);
            g.fill(bn.x(), bn.y(), bn.x() + bn.w(), bn.y() + bn.h(), color);
        }

        if (numb) {
            dashedRect(g, b[0] - 3, b[1] - 3, b[2] + 3, b[3] + 3, OUTLINE);
        }
        g.pose().popPose();

        if (f.wet()) {
            int[] w = limb.blotch();
            float pulse = 0.85f + 0.15f * (float) Math.sin(t * 3.5f);
            g.fill(w[0], w[1], w[0] + w[2], w[1] + w[3], scaleAlpha(BLOOD, pulse));
            g.fill(w[0] + 2, w[1] + w[3], w[0] + w[2] - 2, w[1] + w[3] + 4, scaleAlpha(BLOOD_DARK, pulse));
            g.fill(w[0] + 4, w[1] + w[3] + 4, w[0] + w[2] - 6, w[1] + w[3] + 8, scaleAlpha(BLOOD_DARK, pulse));
        }

        if (selected) {
            int[] h = limb.hit();
            dashedRect(g, h[0], h[1], h[0] + h[2], h[1] + h[3], SELECT);
        }
    }

    /** A 1 pixel dashed rectangle, 3 pixels on and 3 off. */
    private static void dashedRect(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
        for (int x = x1; x < x2; x += 6) {
            int end = Math.min(x + 3, x2);
            g.fill(x, y1, end, y1 + 1, color);
            g.fill(x, y2 - 1, end, y2, color);
        }
        for (int y = y1; y < y2; y += 6) {
            int end = Math.min(y + 3, y2);
            g.fill(x1, y, x1 + 1, end, color);
            g.fill(x2 - 1, y, x2, end, color);
        }
    }

    private static int withAlpha(int argb, int alpha) {
        int a = Math.max(0, Math.min(255, alpha));
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    private static int scaleAlpha(int argb, float mul) {
        int a = (int) (((argb >>> 24) & 0xFF) * mul);
        return withAlpha(argb, a);
    }
}
