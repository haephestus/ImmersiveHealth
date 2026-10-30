package com.haephestus.immersiveHealth.client.screens;

import com.haephestus.immersiveHealth.content.DiseaseMedicine;
import com.haephestus.immersiveHealth.content.ImmersiveHealthIds;
import com.haephestus.immersiveHealth.sim.disease.Disease;
import com.haephestus.immersiveHealth.sim.disease.DiseaseProfile;
import com.haephestus.immersiveHealth.sim.disease.Marker;
import com.haephestus.immersiveHealth.sim.disease.Syndrome;
import com.haephestus.immersiveHealth.sim.disease.Syndromes;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * The board's detail page: a port of upstream's {@code Infomation0Screen}, wired to the model.
 *
 * <h2>Pixels</h2>
 * The 300×160 frame, the {@code infomation_0.png} plate, the {@code infomationboard.png} backing
 * drawn 20px above it, the symptom icons and level pips at their exact offsets, the two nav
 * buttons, the medicine panel and the player inventory — all at upstream coordinates. What
 * differs is where the text comes from.
 *
 * <h2>The symptom icons</h2>
 * The three icons at the left of the plate — {@code heat.png}, {@code hurt.png}, {@code tired.png}
 * — are the disease's <em>felt</em> read: whether its presentations would make a patient feverish,
 * painful or fatigued. That is the value of the row: a player sees at once what having the disease
 * would feel like, without reading the marker table. Upstream encoded the mapping as a hardcoded
 * set of disease indices per icon; here it is derived from the profile's presentations (see
 * {@link #presentsFever} and friends), so a new disease needs no icon wiring. The icons are always
 * drawn, exactly as upstream drew them.
 *
 * <h2>The level pips</h2>
 * {@code level2.png} pips at the top right show the escalation depth of the profile (how many
 * distinct presentations it can raise), capped at three — upstream's {@code Level2/3display}
 * procedures did the same with hardcoded index sets.
 *
 * <h2>Medicine</h2>
 * {@link DiseaseMedicine#forDisease} maps the disease's treatment classes to items, instead of a
 * per-disease item hardcoded in each {@code InfoNProcedure}; the inventory line is
 * {@code ItemdetectProcedure} — does the player carry the medicine.
 *
 * <h2>The field guide lives elsewhere</h2>
 * The upstream page is sparse by design: name, three requirement lines, medicine, three icons,
 * pips. The mod's earlier detail carried more — cause, treatment, retention, the full presentation
 * list with its effects — in a footer under the plate. Per the user, that detail now lives in the
 * in-game {@link DiseaseGuideScreen} (a hand-rolled book screen, no Patchouli), opened from the
 * "Guide" button in the plate's top right. The table data stays one click away; the icons are the
 * at-a-glance read.
 */
public final class DiseaseDetailScreen extends Screen {

    // ---- upstream geometry (pixels) -----------------------------------------------------------
    private static final int W = 300;
    private static final int PLATE_H = 160;
    private static final int BOARD_DY = -20;
    private static final int BOARD_H = 200;

    private static final int ICON_X = 8;
    private static final int HEAT_Y = -11;
    private static final int HURT_Y = 6;
    private static final int TIRED_Y = 23;
    private static final int ICON = 16;

    private static final int PIP_X = 203;
    private static final int PIP_Y = 22;
    private static final int PIP_STRIDE = 14;
    private static final int PIP_W = 8;
    private static final int PIP_H = 14;

    private static final int NAME_X = 90, NAME_Y = -4;
    private static final int REQ_X = 37, REQ1_Y = -6, REQ2_Y = 9, REQ3_Y = 24;
    private static final int MED_LABEL_X = 90, MED_LABEL_Y = 24;
    private static final int DETECT_X = 68, DETECT_Y = 57;

    private static final int MED_X = 145, MED_Y = 21, MED_STRIDE = 19;

    private static final int INV_X = 70, INV_STRIDE = 18;
    private static final int INV_ROW_Y = 73, INV_HOTBAR_Y = 131;

    private static final int NAV_W = 50, NAV_H = 20, NAV_Y = 129, NAV_LEFT_X = 9, NAV_RIGHT_X = 239;

    /** The guide button — our addition, not upstream — sits right of the pips at the top right. */
    private static final int GUIDE_W = 50, GUIDE_H = 20, GUIDE_X = 244, GUIDE_Y = 22;

    private static final int LABEL_COLOR = 0xFFD8D8D8;
    private static final int DETECT_COLOR = 0xFF3C3C3C;

    private static final String TEX = "textures/screens/";
    private static final String KEY = "gui.immersivehealth.disease_board.";
    private static final String KEY_GUIDE = "gui.immersivehealth.guide.";

    private final Screen parent;
    private final List<DiseaseProfile> profiles;
    private int index;

    public DiseaseDetailScreen(Screen parent, List<DiseaseProfile> profiles, int index) {
        super(Component.literal("Disease"));
        this.parent = parent;
        this.profiles = profiles;
        this.index = Math.max(0, Math.min(index, profiles.size() - 1));
    }

    private DiseaseProfile profile() {
        return profiles.get(index);
    }

    @Override
    protected void init() {
        super.init();
        int ox = originX();
        int oy = originY();

        addRenderableWidget(new ImageButton(
                ox + NAV_LEFT_X, oy + NAV_Y, NAV_W, NAV_H,
                0, 0, NAV_H, tex("atlas/imagebutton_butt2.png"), NAV_W, NAV_H * 2,
                e -> step(-1)));
        addRenderableWidget(new ImageButton(
                ox + NAV_RIGHT_X, oy + NAV_Y, NAV_W, NAV_H,
                0, 0, NAV_H, tex("atlas/imagebutton_butt21.png"), NAV_W, NAV_H * 2,
                e -> step(1)));

        addRenderableWidget(Button.builder(
                        Component.translatable(KEY_GUIDE + "open"),
                        b -> openGuide())
                .bounds(ox + GUIDE_X, oy + GUIDE_Y, GUIDE_W, GUIDE_H)
                .build());
    }

    private void step(int delta) {
        if (profiles.isEmpty()) {
            return;
        }
        index = (index + delta + profiles.size()) % profiles.size();
    }

    private void openGuide() {
        if (this.minecraft == null) {
            return;
        }
        this.minecraft.setScreen(new DiseaseGuideScreen(this, profiles, index));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);

        int ox = originX();
        int oy = originY();

        // Plates, then overlay art, then the buttons — upstream drew plates in renderBg and
        // buttons as widgets on top of them.
        g.blit(tex("infomation_0.png"), ox, oy, 0.0F, 0.0F, W, PLATE_H, W, PLATE_H);
        g.blit(tex("infomationboard.png"), ox - 1, oy + BOARD_DY, 0.0F, 0.0F, W, BOARD_H, W, BOARD_H);

        if (profiles.isEmpty()) {
            super.render(g, mouseX, mouseY, partialTick);
            return;
        }

        Disease disease = profile().disease();

        // The felt-symptom row: always drawn when the disease presents the symptom, as upstream.
        if (presentsFever(profile())) {
            g.blit(tex("heat.png"), ox + ICON_X, oy + HEAT_Y, 0.0F, 0.0F, ICON, ICON, ICON, ICON);
        }
        if (presentsPain(profile())) {
            g.blit(tex("hurt.png"), ox + ICON_X, oy + HURT_Y, 0.0F, 0.0F, ICON, ICON, ICON, ICON);
        }
        if (presentsFatigue(profile())) {
            g.blit(tex("tired.png"), ox + ICON_X, oy + TIRED_Y, 0.0F, 0.0F, ICON, ICON, ICON, ICON);
        }

        int pips = pips(profile());
        for (int p = 0; p < pips; p++) {
            g.blit(tex("level2.png"), ox + PIP_X + PIP_STRIDE * p, oy + PIP_Y,
                    0.0F, 0.0F, PIP_W, PIP_H, PIP_W, PIP_H);
        }

        super.render(g, mouseX, mouseY, partialTick);

        // ---- plate text ----
        g.drawString(this.font, disease.display(), ox + NAME_X, oy + NAME_Y, LABEL_COLOR, false);

        List<Marker> markers = profile().markers();
        g.drawString(this.font, markerAt(markers, 0), ox + REQ_X, oy + REQ1_Y, LABEL_COLOR, false);
        g.drawString(this.font, markerAt(markers, 1), ox + REQ_X, oy + REQ2_Y, LABEL_COLOR, false);
        g.drawString(this.font, markerAt(markers, 2), ox + REQ_X, oy + REQ3_Y, LABEL_COLOR, false);

        g.drawString(this.font, Component.translatable(KEY + "medicine"),
                ox + MED_LABEL_X, oy + MED_LABEL_Y, LABEL_COLOR, false);

        List<ItemStack> medicines = DiseaseMedicine.forDisease(disease);
        g.drawString(this.font, detectLine(medicines), ox + DETECT_X, oy + DETECT_Y, DETECT_COLOR, false);

        // ---- items ----
        for (int k = 0; k < medicines.size() && k < DiseaseMedicine.SLOTS; k++) {
            ItemStack stack = medicines.get(k);
            int x = ox + MED_X + MED_STRIDE * k;
            g.renderItem(stack, x, oy + MED_Y);
            g.renderItemDecorations(this.font, stack, x, oy + MED_Y);
        }
        drawPlayerInventory(g, ox, oy);
    }

    private Component detectLine(List<ItemStack> medicines) {
        Player player = this.minecraft == null ? null : this.minecraft.player;
        if (player == null || medicines.isEmpty()) {
            return Component.empty();
        }
        return Component.translatable(KEY + (DiseaseMedicine.carries(player, medicines)
                ? "carries" : "no_carries"));
    }

    private void drawPlayerInventory(GuiGraphics g, int ox, int oy) {
        if (this.minecraft == null || this.minecraft.player == null) {
            return;
        }
        List<ItemStack> items = this.minecraft.player.getInventory().items;

        // Main inventory: 27 items, three rows of nine, starting at slot 9.
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int slot = 9 + row * 9 + col;
                if (slot < items.size()) {
                    drawSlot(g, items.get(slot), ox + INV_X + col * INV_STRIDE,
                            oy + INV_ROW_Y + row * INV_STRIDE);
                }
            }
        }
        // Hotbar: slots 0..8.
        for (int col = 0; col < 9; col++) {
            if (col < items.size()) {
                drawSlot(g, items.get(col), ox + INV_X + col * INV_STRIDE, oy + INV_HOTBAR_Y);
            }
        }
    }

    private void drawSlot(GuiGraphics g, ItemStack stack, int x, int y) {
        if (stack.isEmpty()) {
            return;
        }
        g.renderItem(stack, x, y);
        g.renderItemDecorations(this.font, stack, x, y);
    }

    // ---- model -> pixels --------------------------------------------------------------------

    /** The first three markers as abbreviations; blank once the list runs out. */
    private static String markerAt(List<Marker> markers, int i) {
        return i < markers.size() ? markerCode(markers.get(i)) : "";
    }

    /**
     * The same short codes the blood panel columns use, kept identical so a marker reads the same
     * on both screens. The two the blood panel never named ({@code LIQUIDITY},
     * {@code IMMUNOGLOBULIN_D}) get the obvious extension.
     */
    private static String markerCode(Marker marker) {
        return switch (marker) {
            case NEUTROPHILS -> "NEUT";
            case LYMPHOCYTES -> "LVMP";
            case OSMOTIC_PRESSURE -> "OSPR";
            case LIQUIDITY -> "LIQ";
            case COMPLETE_BLOOD_COUNT -> "CBC";
            case CARCINOEMBRYONIC_ANTIGEN -> "CER";
            case BASAL_FLOW -> "BAFO";
            case HORMONES -> "HORM";
            case IMMUNOGLOBULIN_G -> "IGG";
            case IMMUNOGLOBULIN_D -> "IGD";
            case FOAM -> "FOMA";
            case PARASITES -> "PARA";
        };
    }

    /** Fever reads from the systemic-inflammatory and septic presentations. */
    private static boolean presentsFever(DiseaseProfile profile) {
        return presents(profile, Syndromes.FEVER);
    }

    /** Pain reads from the musculoskeletal and haemorrhagic presentations. */
    private static boolean presentsPain(DiseaseProfile profile) {
        return presents(profile, Syndromes.PAIN);
    }

    /** Fatigue reads from the respiratory, anaemic, weakness and metabolic presentations. */
    private static boolean presentsFatigue(DiseaseProfile profile) {
        return presents(profile, Syndromes.FATIGUE);
    }

    private static boolean presents(DiseaseProfile profile, List<Syndrome> syndromes) {
        for (Syndrome s : syndromes) {
            if (profile.presentations().contains(s)) {
                return true;
            }
        }
        return false;
    }

    /** Escalation depth as pips: one base, plus one per further presentation, capped at three. */
    private static int pips(DiseaseProfile profile) {
        return Math.max(1, Math.min(3, profile.presentations().size()));
    }

    // ---- helpers ----------------------------------------------------------------------------

    private int originX() {
        return (this.width - W) / 2;
    }

    private int originY() {
        return (this.height - PLATE_H) / 2;
    }

    private static ResourceLocation tex(String name) {
        return new ResourceLocation(ImmersiveHealthIds.MOD_ID, TEX + name);
    }
}