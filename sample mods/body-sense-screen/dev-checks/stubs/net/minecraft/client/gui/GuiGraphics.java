package net.minecraft.client.gui;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.util.FormattedCharSequence;

public class GuiGraphics {
    private final PoseStack pose = new PoseStack();
    public int fills;

    public PoseStack pose() {
        return pose;
    }

    public void fill(int x1, int y1, int x2, int y2, int color) {
        fills++;
    }

    public int drawString(Font font, String text, int x, int y, int color, boolean shadow) {
        return 0;
    }

    public int drawString(Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow) {
        return 0;
    }
}
