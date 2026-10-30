package com.haephestus.immersiveHealth.client.screens;

import com.haephestus.immersiveHealth.client.menu.DiseaseBoardMenu;
import com.haephestus.immersiveHealth.content.DiseaseFramework;
import com.haephestus.immersiveHealth.content.ImmersiveHealthIds;
import com.haephestus.immersiveHealth.sim.disease.DiseaseProfile;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;

/**
 * The disease information board's index page: a port of upstream's {@code Infopre1Screen}, wired to
 * the model's own disease set instead of H&amp;D's hardcoded ten.
 *
 * <h2>What this is</h2>
 * Upstream's board is three screens: two index pages ({@code Infopre1Screen}, {@code Infopre2Screen})
 * of up to eight rows each, and a detail page ({@code Infomation0Screen}). This is the index. It is
 * a <em>pixel port</em> — the same 250×200 frame, the same {@code imagebutton_buttom*} row sprites
 * at x=9, 230×20, the same label column at x=16 — but the rows are {@link DiseaseProfile#catalogue}
 * over {@code DiseaseRegistry.all()} rather than ten hardcoded names. The model ships eight
 * diseases, which is exactly one upstream page, so there is no second page and the paging arrows
 * are not drawn. (Upstream's arrows sat at x=251 and x=−53 on a 250-wide frame — off both edges,
 * unreachable, a dead control; there is nothing to port there.)
 *
 * <h2>Why it needs no payload</h2>
 * The rows are the static disease registry, which both sides build identically. The detail page's
 * only player-state read is the inventory check, and a client holds its own inventory. So the whole
 * board stays client-side and nothing is sent — the reverse of what D-053 originally assumed; see
 * D-054 for the measurement that corrected it.
 *
 * <h2>Why a plain Screen and not an AbstractContainerScreen</h2>
 * The menu is zero-slot, so container machinery buys nothing, and drawing by hand keeps the exact
 * upstream render order (background → rows → labels). The menu is still carried so the screen can
 * {@link MenuAccess} it and closing works through the normal container path.
 */
public final class DiseaseBoardScreen extends Screen implements MenuAccess<DiseaseBoardMenu> {

    // ---- upstream geometry (pixels) -----------------------------------------------------------
    private static final int W = 250;
    private static final int H = 200;
    private static final int ROW_X = 9;
    private static final int ROW_W = 230;
    private static final int ROW_H = 20;
    private static final int FIRST_ROW_Y = 1;
    private static final int ROW_STRIDE = 25;
    private static final int LABEL_X = 16;
    /** Upstream drew the row label at y=6 for a row at y=1, i.e. 5px into a 20px-tall row. */
    private static final int LABEL_DY = 5;
    private static final int MAX_ROWS = 8;
    /** Upstream's label colour, 0xFFD8D8D8 — a light grey, drawn without a shadow. */
    private static final int LABEL_COLOR = 0xFFD8D8D8;

    private static final String ATLAS = "textures/screens/atlas/";

    private final DiseaseBoardMenu menu;
    private final List<DiseaseProfile> profiles;

    public DiseaseBoardScreen(DiseaseBoardMenu menu, Inventory inventory, Component title) {
        super(title);
        this.menu = menu;
        this.profiles = DiseaseProfile.catalogue(DiseaseFramework.engine().registry().all());
    }

    @Override
    public DiseaseBoardMenu getMenu() {
        return menu;
    }

    @Override
    protected void init() {
        super.init();
        int ox = originX();
        int oy = originY();

        int rows = Math.min(MAX_ROWS, profiles.size());
        for (int i = 0; i < rows; i++) {
            final int index = i;
            int y = oy + FIRST_ROW_Y + ROW_STRIDE * i;
            ImageButton row = new ImageButton(
                    ox + ROW_X, y, ROW_W, ROW_H,
                    0, 0, ROW_H,
                    atlas(buttomTexture(i)),
                    ROW_W, ROW_H * 2,
                    e -> openDetail(index));
            addRenderableWidget(row);
        }
    }

    /**
     * Upstream's eight row sprites are {@code imagebutton_buttom2}, {@code …21} … {@code …27}: the
     * first is bare, the rest carry the 1-based index as a suffix.
     */
    private static String buttomTexture(int row) {
        return "imagebutton_buttom2" + (row == 0 ? "" : Integer.toString(row));
    }

    private void openDetail(int index) {
        if (index < 0 || index >= profiles.size() || this.minecraft == null) {
            return;
        }
        this.minecraft.setScreen(new DiseaseDetailScreen(this, profiles, index));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Upstream rendered the standard screen background, then the rows (as widgets), then the
        // labels on top. This keeps that order.
        renderBackground(g);
        super.render(g, mouseX, mouseY, partialTick);

        int ox = originX();
        int oy = originY();
        int rows = Math.min(MAX_ROWS, profiles.size());
        for (int i = 0; i < rows; i++) {
            String name = profiles.get(i).disease().display();
            g.drawString(this.font, trim(name, ROW_W - (LABEL_X - ROW_X) * 2),
                    ox + LABEL_X, oy + FIRST_ROW_Y + LABEL_DY + ROW_STRIDE * i, LABEL_COLOR, false);
        }
    }

    @Override
    public void onClose() {
        if (this.minecraft != null && this.minecraft.player != null) {
            this.minecraft.player.closeContainer();
        }
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- helpers ----------------------------------------------------------------------------

    private int originX() {
        return (this.width - W) / 2;
    }

    private int originY() {
        return (this.height - H) / 2;
    }

    private static ResourceLocation atlas(String name) {
        return new ResourceLocation(ImmersiveHealthIds.MOD_ID, ATLAS + name + ".png");
    }

    /** Upstream drew no ellipsis; the row sprite clips. We trim so a long name cannot overrun. */
    private String trim(String text, int width) {
        if (this.font == null || this.font.width(text) <= width) {
            return text;
        }
        String ellipsis = "\u2026";
        return this.font.plainSubstrByWidth(text, Math.max(0, width - this.font.width(ellipsis)))
                + ellipsis;
    }
}
