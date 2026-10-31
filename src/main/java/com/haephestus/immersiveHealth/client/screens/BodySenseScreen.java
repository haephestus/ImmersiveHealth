package com.haephestus.immersiveHealth.client.screens;

import java.util.EnumMap;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Dressing;
import com.haephestus.immersiveHealth.client.ClientBodyInjuryHolder;
import com.haephestus.immersiveHealth.client.ScreenFx;
import com.haephestus.immersiveHealth.content.ModItems;
import com.haephestus.immersiveHealth.content.instinct.TreatmentType;
import com.haephestus.immersiveHealth.network.ApplyTreatmentToRegionPacket;
import com.haephestus.immersiveHealth.network.IHNetwork;
import com.haephestus.immersiveHealth.sim.BodyInjurySnapshot;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;

import javax.annotation.Nullable;

/**
 * The body panel: click a limb, read what is wrong, apply what is needed.
 *
 * <p>Successor to the old {@code BodyInjuryScreen}. The six skeleton sprites and their
 * sprite-aligned click rectangles are the same; the surrounding language changed from
 * "body sense" toward a direct readout — a limb that bleeds is framed in a flashing red
 * box, anything else wrong with it in a flashing neutral one, the selection gets a steady
 * bright frame, and the details pane states the facts: health, bleeding, bone state,
 * dressing, wounds.
 *
 * <p><b>Reads a snapshot, not the capability</b>. The {@code Injury} capability is
 * server-owned and unsynced; {@link ClientBodyInjuryHolder} carries the last
 * {@link BodyInjurySnapshot} the server pushed, and the server re-pushes on open and
 * after every treatment. The screen is a pure function of that value plus the click
 * selection.
 */
public class BodySenseScreen extends Screen {

    private static ResourceLocation tex(String name) {
        return new ResourceLocation(ImmersiveHealth.MOD_ID, "textures/screens/" + name + ".png");
    }

    /** Sprite geometry for one region, in stage-local coordinates, plus its frame rect.
     *  Frames are explicit rectangles rather than derived pads: the torso and legs stack
     *  flush here, and derived pads would tile them into each other. */
    private record Sprite(ResourceLocation rl, int ox, int oy, int w, int h,
                          int fx1, int fy1, int fx2, int fy2) {
    }

    // The six sprite geometries, copied from the old panel so the two screens show the same
    // body: head on the shoulders, arms flanking the torso, legs below. Stage space is
    // FIG_W x FIG_H with the origin at the head's top-left. Frame rects pair with them.
    private static final EnumMap<BodyRegion, Sprite> SPRITES = new EnumMap<>(BodyRegion.class);
    static {
        SPRITES.put(BodyRegion.HEAD, new Sprite(tex("head"), 0, 0, 32, 30, -2, -2, 34, 32));
        SPRITES.put(BodyRegion.CHEST, new Sprite(tex("body"), 0, 36, 32, 46, -1, 34, 33, 80));
        SPRITES.put(BodyRegion.LEFT_ARM, new Sprite(tex("larm"), -19, 36, 14, 46, -21, 34, -3, 84));
        SPRITES.put(BodyRegion.RIGHT_ARM, new Sprite(tex("rarm"), 37, 36, 14, 46, 35, 34, 53, 84));
        SPRITES.put(BodyRegion.LEFT_LEG, new Sprite(tex("lleg"), 0, 82, 15, 46, -1, 80, 15, 130));
        SPRITES.put(BodyRegion.RIGHT_LEG, new Sprite(tex("rleg"), 17, 82, 15, 46, 17, 80, 33, 130));
    }

    private static final int FIG_W = 71;   // -19..+52
    private static final int FIG_H = 128;  // 0..128

    private static final int TEXT = 0xFFE0E0E0;
    private static final int TEXT_DIM = 0xFF8A8A8A;
    private static final int BLEED_RED = 0xFFFF6666;
    private static final int HEAL_GREEN = 0xFF9CCC65;
    private static final int WOUND_ORANGE = 0xFFE0A040;
    private static final int LOG = 0xFFB8B2C4;

    private static final int FRAME_OFF = 0xFF54545C;   // idle, quiet
    private static final int FRAME_FLASH = 0xFFE8E8E8; // damaged, pulsed to full
    private static final int FRAME_RED = 0xFFFF4040;   // bleeding, pulsed to full
    private static final int FRAME_SELECT = 0xFFFFE066;

    private static final int BTN_H = 20;
    private static final int GRID_COLS = 3;
    private static final int GRID_ROWS = 2;
    private static final int GRID_GAP = 4;
    private static final int LOG_H = 22;
    /** Inset between the right column's sub-panels and the main panel's right edge. */
    private static final int PANEL_MARGIN = 8;

    private static final TreatmentType[] GRID_ORDER = {
            TreatmentType.CLOTTING, TreatmentType.SPLINT, TreatmentType.DISINFECT,
            TreatmentType.BANDAGE, TreatmentType.TOURNIQUET, TreatmentType.REMOVE
    };

    @Nullable
    private BodyInjurySnapshot snapshot;
    @Nullable
    private BodyRegion selected;

    private Component log;
    private int ticks;

    private final EnumMap<TreatmentType, Button> treatmentButtons = new EnumMap<>(TreatmentType.class);

    // Layout, computed in init().
    private int panelX, panelY, panelW, panelH;
    private int stageX, stageY;
    private int rightX, rightW, detailY, gridY, logY;

    public BodySenseScreen() {
        super(Component.translatable("screen.immersivehealth.body_sense"));
        // No default log line on purpose. The log only records what happened IN this panel
        // session; treatments applied beforehand (held item, a previous session) are stated in
        // the details pane, and printing "Nothing applied yet." under them was a lie. Null is
        // skipped in the render pass instead.
    }

    // ------------------------------------------------------------------ init

    @Override
    protected void init() {
        super.init();
        // Ask the server for a fresh snapshot every time the panel opens. The holder may be
        // stale (or empty on first open); the reply arrives a frame or two later and re-renders.
        IHNetwork.requestBodyInjury();

        // The body block wraps the stage at the figure's display scale and the right column
        // takes the rest of the panel, so the skeleton fills its side instead of floating.
        float scale = stageScale();
        int stageW = Math.round(FIG_W * scale);
        int stageH = Math.round(FIG_H * scale);
        int bodyW = stageW + 24;
        int bodyH = stageH + 24;

        panelW = Math.min(width - 24, bodyW + 20 + 300);
        panelH = Math.max(bodyH, 200);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;

        int bodyX = panelX + 10;
        rightX = bodyX + bodyW + 20;
        rightW = (panelX + panelW - PANEL_MARGIN) - rightX;

        stageX = bodyX + (bodyW - stageW) / 2 + Math.round(19f * scale);
        stageY = panelY + (panelH - stageH) / 2;

        logY = panelY + panelH - LOG_H - 8;
        gridY = logY - 4 - BTN_H * GRID_ROWS - GRID_GAP;
        detailY = panelY + 22;

        treatmentButtons.clear();
        int index = 0;
        // Inside the column's own inset: 5 px off the left edge, 5 px off the right.
        int btnW = (rightW - 10 - GRID_GAP * (GRID_COLS - 1)) / GRID_COLS;
        for (TreatmentType t : GRID_ORDER) {
            Button b = Button.builder(
                            Component.translatable("gui.immersivehealth.treat." + typeKey(t)),
                            btn -> onTreat(t))
                    .bounds(rightX + 5 + (index % GRID_COLS) * (btnW + GRID_GAP),
                            gridY + (index / GRID_COLS) * (BTN_H + GRID_GAP), btnW, BTN_H)
                    .build();
            treatmentButtons.put(t, b);
            addRenderableWidget(b);
            index++;
        }

        updateLabels();
    }

    private static String typeKey(TreatmentType type) {
        return switch (type) {
            case BANDAGE -> "bandage";
            case CLOTTING -> "clotting";
            case SPLINT -> "splint";
            case TOURNIQUET -> "tourniquet";
            case DISINFECT -> "disinfect";
            case REMOVE -> "remove";
        };
    }

    private void updateLabels() {
        for (var entry : treatmentButtons.entrySet()) {
            TreatmentType t = entry.getKey();
            Button b = entry.getValue();
            // REMOVE is not item-driven: it is enabled when the selected region carries a
            // splint or a dressing to take off, and it gets no count suffix.
            if (t == TreatmentType.REMOVE) {
                b.setMessage(Component.translatable("gui.immersivehealth.treat.remove"));
                b.active = selected != null && regionHasRemoval(selected);
                continue;
            }
            int n = countInInventory(t);
            b.setMessage(Component.translatable("gui.immersivehealth.treat." + typeKey(t))
                    .append(n > 0
                            ? Component.translatable("gui.immersivehealth.sense.count", n)
                            : Component.translatable("gui.immersivehealth.sense.count.none")));
            b.active = n > 0 && selected != null;
        }
    }

    /** True when anything on this region can come off — the REMOVABLE-feedback check mirrors the server's. */
    private boolean regionHasRemoval(BodyRegion region) {
        BodyInjurySnapshot snap = ClientBodyInjuryHolder.latest();
        if (snap == null) {
            return false;
        }
        BodyInjurySnapshot.Limb limb = snap.limb(region);
        return limb.splinted() || limb.dressing() != Dressing.NONE;
    }

    /** Client-side mirror of the server's inventory search, for the count labels only. */
    private int countInInventory(TreatmentType type) {
        Item wanted = switch (type) {
            case BANDAGE -> ModItems.BANDAGE.get();
            case CLOTTING -> ModItems.CLOTTING_AGENT.get();
            case TOURNIQUET -> ModItems.TOURNIQUET.get();
            case SPLINT -> ModItems.BONEFIXATIONBANDS.get();
            case DISINFECT -> ModItems.DISINFECTIONTAPES.get();
            // Unreachable: updateLabels short-circuits REMOVE before counting items. Included
            // only so the switch covers the enum.
            case REMOVE -> null;
        };
        if (minecraft == null || minecraft.player == null) {
            return 0;
        }
        Inventory inv = minecraft.player.getInventory();
        int count = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).getItem() == wanted) {
                count += inv.getItem(i).getCount();
            }
        }
        return count;
    }

    // ------------------------------------------------------------------ actions

    private void onTreat(TreatmentType type) {
        if (selected == null) {
            return;
        }
        // The panel flow: the server finds the matching item in the inventory and, if the
        // treatment sticks, spends it and re-pushes the snapshot. The log states what the
        // player did, not what worked — the re-pushed snapshot says the rest.
        IHNetwork.CHANNEL.sendToServer(new ApplyTreatmentToRegionPacket(type, selected, true));
        Component noun = Component.translatable(
                "gui.immersivehealth.sense.noun." + selected.name().toLowerCase());
        log = type == TreatmentType.REMOVE
                ? removalLog(noun)
                : Component.translatable("gui.immersivehealth.sense.log." + typeKey(type), noun);
    }

    /** The Remove log states what is actually coming off, which the snapshot tells us. */
    private Component removalLog(Component noun) {
        BodyInjurySnapshot snap = ClientBodyInjuryHolder.latest();
        BodyInjurySnapshot.Limb limb = snap == null ? null : snap.limb(selected);
        boolean dressed = limb != null && limb.dressing() != Dressing.NONE;
        boolean splinted = limb != null && limb.splinted();
        String key = dressed && splinted ? "remove_both"
                : splinted ? "remove_splint" : "remove_dressing";
        return Component.translatable("gui.immersivehealth.sense.log." + key, noun);
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        float scale = stageScale();
        double sx = (mouseX - stageX) / scale;
        double sy = (mouseY - stageY) / scale;
        for (BodyRegion region : BodyRegion.values()) {
            Sprite sprite = SPRITES.get(region);
            if (sx >= sprite.ox() && sx < sprite.ox() + sprite.w()
                    && sy >= sprite.oy() && sy < sprite.oy() + sprite.h()) {
                this.selected = region;
                updateLabels();
                return true;
            }
        }
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        // The server pushes asynchronously: the open request's reply and any fresh
        // treatment snapshot land here a frame or two later. Re-reading the holder every
        // tick is a pointer read and costs nothing; the label rebuild (inventory scan) is
        // the part that stays on the slower cadence.
        snapshot = ClientBodyInjuryHolder.latest();
        if (++ticks % 10 == 0) {
            updateLabels();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private float stageScale() {
        // The figure is blown up past its native sprite size to fill the body block
        // (vanilla samples GUI textures nearest-neighbour, so this costs some crispness —
        // worth it here, because the whole point of the panel is reading the body).
        // Hits and frames all go through this same value, in stage space.
        return 1.4f;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long now = System.currentTimeMillis();
        this.renderBackground(g);
        if (snapshot != null) {
            ScreenFx.render(g, width, height, snapshot, now);
        }

        drawPanel(g, panelX, panelY, panelW, panelH);
        // Sub-panels: the column's content starts at rightX; these wrap it from 6 px left to
        // exactly the column's right edge, which itself sits PANEL_MARGIN inside the panel.
        drawPanel(g, rightX - 6, panelY + 10, rightW + 6, gridY - 8 - (panelY + 10));
        drawPanel(g, rightX - 6, logY - 6, rightW + 6, LOG_H);

        drawBody(g, now);
        drawDetails(g);

        if (log != null) {
            g.drawString(font, log, rightX + 6, logY, LOG, false);
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    /** The skeleton, the region frames (flashing where something is wrong), and the selection. */
    private void drawBody(GuiGraphics g, long now) {
        float scale = stageScale();
        g.pose().pushPose();
        g.pose().translate(stageX, stageY, 0f);
        g.pose().scale(scale, scale, 1f);

        for (BodyRegion region : BodyRegion.values()) {
            Sprite sprite = SPRITES.get(region);
            g.blit(sprite.rl(), sprite.ox(), sprite.oy(), 0, 0, sprite.w(), sprite.h(),
                    sprite.w(), sprite.h());
        }

        // Region frames, in the same stage space, so art and hit area cannot disagree.
        for (BodyRegion region : BodyRegion.values()) {
            if (region == selected) {
                continue; // selected frame drawn last, on top
            }
            Sprite sprite = SPRITES.get(region);
            int color = FRAME_OFF;
            if (snapshot != null) {
                var limb = snapshot.limb(region);
                if (limb.bleeding() > 0f) {
                    // You can see it when you bleed. Red, and always strong — never confused
                    // with the pale white pulse of ordinary damage.
                    color = pulse(FRAME_RED, 0xB4, 0xFF, now);
                } else if (limb.isDamaged()) {
                    color = pulse(FRAME_FLASH, 0x40, 0xA8, now);
                }
            }
            frame(g, sprite.fx1(), sprite.fy1(), sprite.fx2(), sprite.fy2(), color, 2);
        }
        if (selected != null) {
            Sprite sprite = SPRITES.get(selected);
            frame(g, sprite.fx1(), sprite.fy1(), sprite.fx2(), sprite.fy2(), FRAME_SELECT, 2);
        }

        g.pose().popPose();
    }

    /** Breathes a frame colour between min and max alpha on a slow cycle. */
    private static int pulse(int argb, int minAlpha, int maxAlpha, long nowMs) {
        float k = 0.5f + 0.5f * (float) Math.abs(Math.sin(nowMs * Math.PI / 550f));
        int a = (int) (minAlpha + (maxAlpha - minAlpha) * k);
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    /** A solid frame of the given pixel thickness, drawn inward so the rect is not enlarged. */
    private static void frame(GuiGraphics g, int x1, int y1, int x2, int y2, int color, int t) {
        g.fill(x1, y1, x2, y1 + t, color);
        g.fill(x1, y2 - t, x2, y2, color);
        g.fill(x1, y1, x1 + t, y2, color);
        g.fill(x2 - t, y1, x2, y2, color);
    }

    /** The selected limb's condition, in plain terms, so the treatment choice is obvious. */
    private void drawDetails(GuiGraphics g) {
        int tx = rightX + 6;
        int ty = detailY;
        if (snapshot == null) {
            g.drawString(font, Component.translatable("gui.immersivehealth.body.no_data"),
                    tx, ty, TEXT_DIM, false);
            g.drawString(font, Component.translatable("gui.immersivehealth.body.select"),
                    tx, ty + 12, TEXT_DIM, false);
            return;
        }
        if (selected == null) {
            g.drawString(font, Component.translatable("gui.immersivehealth.body.select"),
                    tx, ty, TEXT_DIM, false);
            return;
        }

        var limb = snapshot.limb(selected);
        g.drawString(font, Component.translatable("bodyregion.immersivehealth."
                + selected.name().toLowerCase()).getString().toUpperCase(), tx, ty, TEXT, false);
        ty += 14;
        g.drawString(font, Component.translatable("gui.immersivehealth.body.health",
                String.format("%.1f", limb.health()), String.format("%.1f", limb.maxHealth())),
                tx, ty, TEXT, false);
        ty += 12;

        if (limb.bleeding() > 0f) {
            g.drawString(font, Component.translatable("gui.immersivehealth.body.bleeding",
                    String.format("%.0f%%", limb.bleeding() * 100f)), tx, ty, BLEED_RED, false);
        } else {
            g.drawString(font, Component.translatable("gui.immersivehealth.body.not_bleeding"),
                    tx, ty, TEXT_DIM, false);
        }
        ty += 12;

        // The bone pool itself, then the state line that interprets it. Numbers first so the
        // fracture/splint status reads against a figure, not against black: "splinted" is a plan
        // of action, but 2.1 / 6.0 is what tells the player the leg was NOT at full bone when the
        // splint went on, and watching the pool fill is what makes multi-day union legible.
        boolean boneFull = limb.boneHealth() >= limb.boneMaxHealth() - 0.01f;
        g.drawString(font, Component.translatable("gui.immersivehealth.body.bone_health",
                String.format("%.1f", limb.boneHealth()), String.format("%.1f", limb.boneMaxHealth())),
                tx, ty, boneFull ? TEXT_DIM : TEXT, false);
        ty += 12;

        if (limb.splinted()) {
            g.drawString(font, Component.translatable("gui.immersivehealth.body.splinted"),
                    tx, ty, HEAL_GREEN, false);
        } else if (limb.fractured()) {
            g.drawString(font, Component.translatable("gui.immersivehealth.body.fractured"),
                    tx, ty, BLEED_RED, false);
        } else {
            g.drawString(font, Component.translatable("gui.immersivehealth.body.bone_intact"),
                    tx, ty, TEXT_DIM, false);
        }
        ty += 12;

        Dressing dressing = limb.dressing();
        g.drawString(font, Component.translatable("gui.immersivehealth.body.dressing",
                Component.translatable("dressing.immersivehealth." + dressing.name().toLowerCase())),
                tx, ty, dressing == Dressing.NONE ? TEXT_DIM : TEXT, false);
        ty += 12;

        if (limb.wounds().isEmpty()) {
            g.drawString(font, Component.translatable("gui.immersivehealth.body.no_wounds"),
                    tx, ty, TEXT_DIM, false);
        } else {
            for (String wound : limb.wounds()) {
                g.drawString(font, Component.translatable("wound.immersivehealth." + wound.toLowerCase()),
                        tx, ty, WOUND_ORANGE, false);
                ty += 11;
            }
        }
    }

    /** A dark bevelled panel. */
    private static void drawPanel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFF050408);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, 0xE6141120);
        g.fill(x + 2, y + 2, x + w - 2, y + 3, 0x22FFFFFF);
        g.fill(x + 2, y + 2, x + 3, y + h - 2, 0x22FFFFFF);
        g.fill(x + 2, y + h - 3, x + w - 2, y + h - 2, 0x88000000);
        g.fill(x + w - 3, y + 2, x + w - 2, y + h - 2, 0x88000000);
    }
}
