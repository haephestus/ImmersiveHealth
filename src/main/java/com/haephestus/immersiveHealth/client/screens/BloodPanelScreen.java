package com.haephestus.immersiveHealth.client.screens;

import com.haephestus.immersiveHealth.client.ClientPanelHolder;
import com.haephestus.immersiveHealth.client.menu.BloodPanelMenu;
import com.haephestus.immersiveHealth.sim.BloodPanel;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/**
 * The Blood Test screen, ported from Health &amp; Disease 1.4.2's {@code ScanScreen}
 * (decompiled; every constant below is copied from its {@code renderBg}).
 *
 * <p>Origin: the original is an {@code AbstractContainerScreen} with imageWidth 230 and
 * imageHeight 50, so {@code leftPos = (width-230)/2} and {@code topPos = (height-50)/2}, and every
 * sprite is drawn at an offset from that point. {@code scan2.png} (230x166) sits at (0,-61), which
 * is why the earlier port, which centred a 166px-tall image instead, was off.
 *
 * <p>Nothing in the readout is a measured number: see {@link ScanReading}.
 *
 * <p>Draw order matters and matches the original: plate, 6 white vials, red vials, skeleton boxes,
 * barcode, digits, organ overlays, left gauge, gauge ticks, then the title text.
 */
public class BloodPanelScreen extends Screen implements MenuAccess<BloodPanelMenu> {

    private static final String NS = "immersivehealth"; // textures copied from health_and_disease
    private static final String[] DIGITS =
            {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine"};

    /** Right-edge vial x, and per-row y. White vial led2..led7, red overlay rled, rled2..rled6. */
    private static final int VIAL_X = 184;
    private static final int[] VIAL_Y = {-44, -24, -4, 16, 36, 56};
    private static final String[] LED = {"led2", "led3", "led4", "led5", "led6", "led7"};
    private static final String[] RLED = {"rled", "rled2", "rled3", "rled4", "rled5", "rled6"};

    /** Digit cell x for the left / right readout, and per-row y. Sprites are 5x8. */
    private static final int[] DIGIT_X = {123, 157};
    private static final int[] DIGIT_Y = {-41, -21, -1, 19, 39, 59};

    private final BloodPanelMenu menu;

    public BloodPanelScreen(BloodPanelMenu menu, Inventory inv, Component title) {
        super(title);
        this.menu = menu;
    }

    @Override
    public BloodPanelMenu getMenu() {
        return menu;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g); // vanilla dim, as in the original. Do NOT override with a custom fill.

        BloodPanel panel = ClientPanelHolder.latest();
        ScanReading r = new ScanReading(panel);

        int ox = (this.width - 230) / 2;
        int oy = (this.height - 50) / 2;

        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // 1. Background plate (contains the NEUT/LYMP... labels, the skeleton frame boxes, the
        //    dark readout slots and the bar inset; none of those are drawn separately).
        blit(g, "scan2", ox, oy - 61, 230, 166);

        // 1b. Empty state. No sample was held, so the server sent no panel and ScanReading is
        //     not present. Draw the bare instrument and stop here. Falling through would render
        //     the rest of the screen against a null reading, which paints every field as 0 — an
        //     instrument that appears to report "all values zero" instead of "nothing was
        //     measured". On a diagnostic screen that is a fabricated result, not an absence of
        //     one, so it gets an explicit state.
        //
        //     Tested as `panel == null` rather than via ScanReading.present: present is derived
        //     differently in its second constructor (sample count == 1), so widening it to
        //     public would make one name mean two unrelated things.
        if (panel == null) {
            RenderSystem.disableBlend();
            Component noData = Component.translatable("gui.immersivehealth.scan.no_data");
            g.drawString(this.font, noData,
                    ox + (230 - this.font.width(noData)) / 2, oy + 24, 0xFF8A8A8A, false);
            g.drawString(this.font, Component.translatable("gui.immersivehealth.scan.label_blood_test"),
                    ox + 112, oy + 70, 0xFFE0E0E0, false);
            return;
        }

        // 2. White vials always, red vial on top when that row is abnormal.
        for (int i = 0; i < 6; i++) {
            blit(g, LED[i], ox + VIAL_X, oy + VIAL_Y[i], 41, 14);
        }
        for (int i = 0; i < 6; i++) {
            if (r.vialRed(i)) {
                blit(g, RLED[i], ox + VIAL_X, oy + VIAL_Y[i], 41, 14);
            }
        }

        // 3. Skeleton. Torso is body.png, not lungs.png.
        blit(g, "head", ox + 32, oy - 43, 32, 30);
        blit(g, "body", ox + 32, oy - 7, 32, 46);
        blit(g, "larm", ox + 13, oy - 7, 14, 46);
        blit(g, "lleg", ox + 32, oy + 44, 15, 46);
        blit(g, "rleg", ox + 49, oy + 44, 15, 46);
        blit(g, "rarm", ox + 69, oy - 7, 14, 46);

        // 4. Red barcode bar only while a blood sample is in the slot.
        if (r.isBloodSample) {
            blit(g, "barcode_foreign_object_inspection", ox + 100, oy + 82, 74, 8);
        }

        // 5. Readout digits: one fixed sprite per cell, chosen by state.
        int[][] digits = r.digits();
        for (int cell = 0; cell < 12; cell++) {
            int row = cell / 2, col = cell % 2;
            if (digits[cell] != null) {
                for (int digit : digits[cell]) {
                    if (digit >= 0 && digit < DIGITS.length) {
                        blit(g, DIGITS[digit], ox + DIGIT_X[col], oy + DIGIT_Y[row], 5, 8);
                    }
                }
            }
        }

        // 6. Organ / limb overlays, drawn over the skeleton.
        if (r.lungs())    blit(g, "lungs", ox + 32, oy - 7, 32, 46);
        if (r.rightArm()) blit(g, "infectblood", ox + 69, oy - 7, 14, 46);
        if (r.brain())    blit(g, "brain", ox + 32, oy - 43, 32, 30);
        if (r.tumor())    blit(g, "tumor", ox + 32, oy - 7, 32, 46);
        if (r.leg())      blit(g, "dalleg", ox + 32, oy + 44, 15, 46);

        // 7. Left severity gauge (the three small grey squares) and its ticks.
        blit(g, "level", ox - 21, oy - 5, 16, 60);
        if (r.level3()) blit(g, "level2", ox - 17, oy - 1, 8, 14);
        if (r.level2()) blit(g, "level2", ox - 17, oy + 18, 8, 14);
        if (r.level1()) blit(g, "level2", ox - 17, oy + 37, 8, 14);

        RenderSystem.disableBlend();

        // 8. Title: plain text, 0xFFE0E0E0, no shadow, at (112,70) from the origin.
        g.drawString(this.font, Component.translatable("gui.immersivehealth.scan.label_blood_test"),
                ox + 112, oy + 70, 0xFFE0E0E0, false);
    }

    private void blit(GuiGraphics g, String name, int x, int y, int w, int h) {
        g.blit(new ResourceLocation(NS, "textures/screens/" + name + ".png"),
                x, y, 0f, 0f, w, h, w, h);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null && this.minecraft.player != null) {
            this.minecraft.player.closeContainer();
        }
        ClientPanelHolder.clear(); // also stops a stale panel showing on the next open
        super.onClose();
    }
}
