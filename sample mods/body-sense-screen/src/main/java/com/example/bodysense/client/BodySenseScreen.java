package com.example.bodysense.client;

import com.example.bodysense.BodySource;
import com.example.bodysense.BodyTruth;
import com.example.bodysense.FeltText;
import com.example.bodysense.Limb;
import com.example.bodysense.LimbFeel;
import com.example.bodysense.PerceptionFilter;
import com.example.bodysense.Treatment;
import com.example.bodysense.TreatmentHandler;
import java.util.EnumMap;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * The body sense screen.
 *
 * Target: Minecraft 1.20.1, Java 17, Mojang mappings. See SPEC.md for porting notes.
 *
 * Open it with:
 *   Minecraft.getInstance().setScreen(new BodySenseScreen(source, handler));
 *
 * Layout: a panel with the pixel body on the left. On the right, a description of how the selected
 * limb feels, the five treatments plus "Press on it", and a one-line log of the last action.
 * The world keeps running behind the screen, so the danger does not pause.
 */
public class BodySenseScreen extends Screen {

    private static final float STAGE_W = 220f;
    private static final float STAGE_H = 360f;

    private static final int COLOR_TEXT = 0xFFF0EADB;
    private static final int COLOR_LABEL = 0xFF9A94A8;
    private static final int COLOR_MUTED = 0xFF8F8A9C;
    private static final int COLOR_PRESS = 0xFFFF9A55;
    private static final int COLOR_LOG = 0xFFB8B2C4;

    private final BodySource source;
    private final TreatmentHandler handler;

    private BodyTruth truth;
    private EnumMap<Limb, LimbFeel> feel;
    private Limb selected;
    private boolean pressed;
    private String pressText = "";
    private String log = "Nothing applied yet.";
    private long flinchUntil;
    private int ticks;

    private final EnumMap<Treatment, Button> treatmentButtons = new EnumMap<>(Treatment.class);

    // Layout, computed in init().
    private float scale;
    private int figX;
    private int figY;
    private int figW;
    private int figH;
    private int stageX;
    private int stageY;
    private int rightX;
    private int rightW;
    private int feltY;
    private int feltH;
    private int logY;

    public BodySenseScreen(BodySource source, TreatmentHandler handler) {
        super(Component.literal("Body"));
        this.source = source;
        this.handler = handler;
        refresh();
        this.selected = mostNoticeableLimb();
    }

    @Override
    protected void init() {
        scale = Math.max(0.7f, Math.min(1.3f, (height - 60) / STAGE_H));
        int stagePxW = Math.round(STAGE_W * scale);
        int stagePxH = Math.round(STAGE_H * scale);
        figW = stagePxW + 40;
        figH = stagePxH + 40;

        int rightMin = 300;
        int totalW = Math.min(width - 24, figW + 16 + rightMin);
        int left = (width - totalW) / 2;
        int top = (height - figH) / 2;

        figX = left;
        figY = top;
        stageX = figX + (figW - stagePxW) / 2;
        stageY = figY + 20;
        rightX = figX + figW + 16;
        rightW = totalW - figW - 16;

        int btnH = 24;
        int gap = 4;
        int gridH = btnH * 2 + gap;
        int logH = 22;
        logY = top + figH - logH;
        int gridY = logY - 8 - gridH;
        feltY = top;
        feltH = gridY - 8 - top;

        int btnW = (rightW - gap * 2) / 3;
        treatmentButtons.clear();
        int index = 0;
        for (Treatment t : Treatment.values()) {
            int col = index % 3;
            int row = index / 3;
            Button b = Button.builder(Component.literal(labelFor(t)), btn -> onTreat(t))
                    .bounds(rightX + col * (btnW + gap), gridY + row * (btnH + gap), btnW, btnH)
                    .build();
            treatmentButtons.put(t, b);
            addRenderableWidget(b);
            index++;
        }
        int col = index % 3;
        int row = index / 3;
        addRenderableWidget(Button.builder(Component.literal("Press on it"), btn -> onPress())
                .bounds(rightX + col * (btnW + gap), gridY + row * (btnH + gap), btnW, btnH)
                .build());
        updateLabels();
    }

    // ------------------------------------------------------------------ state

    private void refresh() {
        truth = source.snapshot();
        feel = PerceptionFilter.feel(truth);
    }

    private Limb mostNoticeableLimb() {
        Limb best = Limb.TORSO;
        int bestLevel = -1;
        for (Limb l : Limb.values()) {
            int level = feel.get(l).level();
            if (level > bestLevel) {
                best = l;
                bestLevel = level;
            }
        }
        return best;
    }

    private String labelFor(Treatment t) {
        int n = handler.count(t);
        return t.label + (n > 0 ? "  x" + n : "  none");
    }

    private void updateLabels() {
        for (Treatment t : Treatment.values()) {
            Button b = treatmentButtons.get(t);
            if (b != null) {
                b.setMessage(Component.literal(labelFor(t)));
                b.active = handler.count(t) > 0;
            }
        }
    }

    private void onTreat(Treatment t) {
        handler.apply(selected, t);
        log = t.verb + " your " + selected.noun() + ".";
        refresh();
        updateLabels();
    }

    private void onPress() {
        LimbFeel f = feel.get(selected);
        var s = truth.get(selected);
        boolean hurts = FeltText.hurts(f, s);
        pressed = true;
        pressText = FeltText.press(selected, f, s);
        if (hurts) {
            flinchUntil = System.currentTimeMillis() + 400L;
        }
        handler.examine(selected, hurts);
        refresh();
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) {
            return true;
        }
        float sx = (float) ((mx - stageX) / scale);
        float sy = (float) ((my - stageY) / scale);
        for (Limb l : Limb.values()) {
            if (l.hitContains(sx, sy)) {
                selected = l;
                pressed = false;
                return true;
            }
        }
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (++ticks % 10 == 0) {
            refresh();
            updateLabels();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long now = System.currentTimeMillis();
        renderBackground(g);
        ScreenFx.render(g, width, height, truth, now);

        drawPanel(g, figX, figY, figW, figH);
        drawPanel(g, rightX, feltY, rightW, feltH);
        drawPanel(g, rightX, logY, rightW, 22);

        int flinch = now < flinchUntil ? ((now / 50) % 2 == 0 ? -2 : 2) : 0;
        g.pose().pushPose();
        g.pose().translate(stageX + flinch, stageY, 0f);
        g.pose().scale(scale, scale, 1f);
        for (Limb l : Limb.values()) {
            LimbRenderer.render(g, l, feel.get(l), now, l == selected);
        }
        g.pose().popPose();

        drawFeltCard(g);
        g.drawString(font, log, rightX + 8, logY + 7, COLOR_LOG, false);

        super.render(g, mouseX, mouseY, partialTick);
    }

    private void drawFeltCard(GuiGraphics g) {
        int x = rightX + 10;
        int y = feltY + 10;
        int textW = rightW - 20;

        g.drawString(font, selected.label().toUpperCase(), x, y, COLOR_LABEL, false);
        y += font.lineHeight + 6;

        long seed = truth.seed;
        String text = FeltText.describe(selected, feel.get(selected), seed);
        y = drawWrapped(g, text, x, y, textW, COLOR_TEXT);

        if (pressed) {
            y += 4;
            g.fill(x, y, x + textW, y + 1, 0xFF3A3347);
            y += 6;
            drawWrapped(g, pressText, x, y, textW, COLOR_PRESS);
        }

        g.drawString(font, "Click a limb to feel it.", x, feltY + feltH - font.lineHeight - 8, COLOR_MUTED, false);
    }

    private int drawWrapped(GuiGraphics g, String text, int x, int y, int width, int color) {
        List<FormattedCharSequence> lines = font.split(Component.literal(text), width);
        for (FormattedCharSequence line : lines) {
            g.drawString(font, line, x, y, color, false);
            y += font.lineHeight + 2;
        }
        return y;
    }

    /** A dark bevelled panel in the style of the mockup. */
    private static void drawPanel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFF050408);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, 0xE6141120);
        g.fill(x + 2, y + 2, x + w - 2, y + 3, 0x22FFFFFF);
        g.fill(x + 2, y + 2, x + 3, y + h - 2, 0x22FFFFFF);
        g.fill(x + 2, y + h - 3, x + w - 2, y + h - 2, 0x88000000);
        g.fill(x + w - 3, y + 2, x + w - 2, y + h - 2, 0x88000000);
    }
}
