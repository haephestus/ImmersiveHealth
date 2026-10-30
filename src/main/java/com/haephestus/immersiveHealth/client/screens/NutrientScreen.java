package com.haephestus.immersiveHealth.client.screens;

import com.haephestus.immersiveHealth.client.menu.NutrientMenu;
import com.haephestus.immersiveHealth.content.BloodPanelCodec;
import com.haephestus.immersiveHealth.content.ModItems;
import com.haephestus.immersiveHealth.sim.BloodPanel;
import com.haephestus.immersiveHealth.sim.DisplayScale;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Three-page nutrition panel on Health &amp; Disease's 320x210 plate (seven bar slots).
 *
 * <p>Pages: (1) macronutrients, hydration and electrolytes, (2) minerals and trace elements,
 * (3) vitamins. This amends D-033, which specified two tabs; see D-038 for why.
 *
 * <p>Geometry belongs to the <b>slot</b>, not to the nutrient: the plate has seven fixed rows, so
 * bar y, icon y and label y are per-slot constants copied from the original, and a page is just a
 * list of seven {@link RowDef}s dropped into them. The earlier version stored position on the
 * nutrient enum, which is how page 2 ended up with page 1's labels and the icons ended up
 * stepping diagonally across the plate.
 *
 * <p>A value of {@code NaN} means "not modelled": the row draws an empty track, no bar, a muted
 * label, and a "not modelled" tooltip. Zero is a real reading and draws the red low bar.
 *
 * <p><b>Page 2 and page 3 no longer have placeholders.</b> Iron, folate, B12, thiamin,
 * vitamin C, vitamin A (D-039/D-040), vitamin D and vitamin E (D-041), and the six minerals
 * magnesium, potassium, calcium, phosphorus, zinc and iodine (D-042) all have stores, so
 * every row on both pages resolves to a real bar. The placeholder mechanism remains for a
 * future nutrient whose store has not landed yet — a bar asserts the body has a store, and
 * these bodies do.
 */
public class NutrientScreen extends Screen implements MenuAccess<NutrientMenu> {

    private static final String NS = "immersivehealth";
    private static final int W = 320, H = 210;

    // ---- per-slot geometry (original ntri2 layout) ------------------------------------------
    private static final int[] BAR_Y  = {23, 51, 79, 107, 135, 163, 191};
    private static final int[] ICON_Y = {10, 38, 64, 93, 122, 149, 177};
    private static final int ICON_X = 129;
    /** Label sits 11px above its bar, in every slot. */
    private static int labelY(int slot) { return BAR_Y[slot] - 11; }

    private static final int[] SEG_X = {183, 197, 211, 225, 239, 253, 267};
    /** The four LED slots on the plate: x = 25 + 21 * i, y = 19, sprite 8x14. */
    private static final int LED_X0 = 25, LED_PITCH = 21, LED_Y = 19, LED_W = 8, LED_H = 14;
    private static final int PAGE_COUNT = 3;

    private static final int COLOUR_MUTED = 0xFF777777;

    /** One row of a page. {@code icon}/{@code labelKey} null = empty slot. */
    private record RowDef(@Nullable String icon, int iconX, @Nullable String labelKey, int color) {
        static RowDef of(String icon, String key, int color) { return new RowDef(icon, ICON_X, key, color); }
    }

    // TODO: take the trace colours from NutrientPalette so the two stay in step.
    private static final RowDef[][] PAGES = {
            { // page 1: macronutrients, hydration and electrolytes
                    RowDef.of("protein", "protein", 0xFFC9C9C9),
                    RowDef.of("saccharides", "saccharides", 0xFFDDCCBE),
                    RowDef.of("fats_and_oil", "fats_and_oil", 0xFFDCAA65),
                    RowDef.of("water", "moisture_content", 0xFF6397D8),
                    RowDef.of("inorganic_salt", "sodium", 0xFFD2AC92),
                    RowDef.of("dietary_fiber", "dietary_fiber", 0xFFA96E4B),
                    // Energy is derived from the three macros and has no dedicated art yet; it
                    // borrows the saccharides glyph because carbohydrate is this model's energy
                    // reserve (D-033). Placeholder, flagged in D-038.
                    RowDef.of("saccharides", "energy", 0xFF9BD17A) },
            { // page 2: minerals and trace elements — every row now has a store; the six graduated in D-042
                    RowDef.of("inorganic_salt", "iron", 0xFFB07050),
                    RowDef.of("inorganic_salt", "magnesium", 0xFF8FBF7A),
                    RowDef.of("inorganic_salt", "potassium", 0xFFC9A24B),
                    RowDef.of("inorganic_salt", "calcium", 0xFFCFCFCF),
                    RowDef.of("inorganic_salt", "phosphorus", 0xFFB99BD6),
                    RowDef.of("inorganic_salt", "zinc", 0xFF7FA8C9),
                    RowDef.of("inorganic_salt", "iodine", 0xFF9C6FB0) },
            { // page 3: vitamins — every row now has a store; D and E graduated last (D-041)
                    RowDef.of("vitamin", "thiamin", 0xFF00838F),
                    RowDef.of("vitamin", "folate", 0xFF3FA34D),
                    RowDef.of("vitamin", "b12", 0xFF29B6F6),
                    RowDef.of("vitamin", "vitamin_c", 0xFFE8A040),
                    RowDef.of("vitamin", "vitamin_a", 0xFFE0703A),
                    RowDef.of("vitamin", "vitamin_d", 0xFF5C6BC0),
                    RowDef.of("vitamin", "vitamin_e", 0xFF9CCC65) },
    };

    private final NutrientMenu menu;
    private int activeTab;

    /** What {@code MenuScreens.register(NUTRIENT_MENU, NutrientScreen::new)} calls. */
    public NutrientScreen(NutrientMenu menu, net.minecraft.world.entity.player.Inventory inv,
                          Component title) {
        this(menu, 0);
    }

    public NutrientScreen(NutrientMenu menu, int activeTab) {
        super(Component.empty());
        this.menu = menu;
        this.activeTab = Math.floorMod(activeTab, PAGE_COUNT);
    }

    /**
     * Must not return null. {@code MenuScreens} assigns this to {@code player.containerMenu}, and
     * closing the screen then reads {@code containerMenu.containerId} to tell the server.
     */
    @Override
    public NutrientMenu getMenu() {
        return menu;
    }

    // ---- data -------------------------------------------------------------------------------

    /**
     * The {@link BloodPanel} row a page slot reads from, given the slot's label suffix.
     *
     * <p><b>Why the slot names the row instead of the panel position.</b> The macro list is not a
     * fixed length: {@code BloodPanel.from} appends hydration only when it was given a
     * {@code Thirst}, so fibre and sodium are at indices 4 and 5 in a sample with hydration and 3
     * and 4 in one without. Indexing positionally would silently read the wrong quantity in one of
     * those two cases, which is worse than reading none. The panel's rows each carry their own
     * translation key, so matching on that is stable no matter how many rows are present.
     *
     * <p>Returns the panel key for every row, including ones the model does not carry yet. A key
     * that no {@code BloodPanel.Row} uses simply misses the map and renders as "not modelled" —
     * which is the placeholder state D-038 intends, not an error. Only an unknown suffix returns
     * {@code null}.
     */
    @Nullable
    private static String panelKeyFor(@Nullable String labelKey) {
        if (labelKey == null) return null;
        return switch (labelKey) {
            // page 1: macronutrients, hydration and electrolytes
            case "protein"          -> "panel.immersivehealth.protein";
            case "saccharides"      -> "panel.immersivehealth.carbohydrate";
            case "fats_and_oil"     -> "panel.immersivehealth.fat";
            case "moisture_content" -> "panel.immersivehealth.hydration";
            case "sodium"           -> "panel.immersivehealth.sodium";
            case "dietary_fiber"    -> "panel.immersivehealth.fiber";
            case "energy"           -> "panel.immersivehealth.energy";
            // page 2: minerals. Every row has a store — iron plus the six that graduated in D-042,
            // so no row on this page resolves to a placeholder any more.
            case "iron"             -> "panel.immersivehealth.micro.iron";
            case "magnesium"        -> "panel.immersivehealth.micro.magnesium";
            case "potassium"        -> "panel.immersivehealth.micro.potassium";
            case "calcium"          -> "panel.immersivehealth.micro.calcium";
            case "phosphorus"       -> "panel.immersivehealth.micro.phosphorus";
            case "zinc"             -> "panel.immersivehealth.micro.zinc";
            case "iodine"           -> "panel.immersivehealth.micro.iodine";
            // page 3: vitamins. Every row has a store — thiamin, folate, B12, vitamin C, vitamin A,
            // vitamin D and vitamin E all graduated (D-041), so no row on this page resolves
            // to a placeholder any more.
            case "thiamin"          -> "panel.immersivehealth.micro.thiamin";
            case "folate"           -> "panel.immersivehealth.micro.folate";
            case "b12"              -> "panel.immersivehealth.micro.b12";
            case "vitamin_c"        -> "panel.immersivehealth.micro.vitamin_c";
            case "vitamin_a"        -> "panel.immersivehealth.micro.vitamin_a";
            case "vitamin_d"        -> "panel.immersivehealth.micro.vitamin_d";
            case "vitamin_e"        -> "panel.immersivehealth.micro.vitamin_e";
            default -> null;
        };
    }

    /**
     * Seven 0-100 readouts for the page; {@code NaN} where the quantity isn't modelled or no
     * sample was held.
     *
     * <p>Every row on every page is resolved through {@link #panelKeyFor} against a map built from
     * the panel's own rows, so a page is purely presentational and adding a row to {@code PAGES}
     * cannot silently mis-map the others.
     */
    private double[] levels(@Nullable BloodPanel panel) {
        double[] out = new double[7];
        java.util.Arrays.fill(out, Double.NaN);
        if (panel == null) return out;

        Map<String, BloodPanel.Row> byKey = new HashMap<>();
        for (BloodPanel.Row row : panel.macronutrients()) byKey.put(row.translationKey(), row);
        for (BloodPanel.Row row : panel.micronutrients()) byKey.put(row.translationKey(), row);

        RowDef[] rows = PAGES[activeTab];
        for (int slot = 0; slot < 7; slot++) {
            String panelKey = panelKeyFor(rows[slot].labelKey());
            if (panelKey == null) continue; // not modelled
            BloodPanel.Row row = byKey.get(panelKey);
            if (row != null) out[slot] = DisplayScale.toReadout(
                    row.fraction(), row.safeFloor(), row.safeCeiling());
        }
        return out;
    }

    @Nullable
    private BloodPanel readHeldSample() {
        if (this.minecraft == null || this.minecraft.player == null) return null;
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack held = this.minecraft.player.getItemInHand(hand);
            if (held.is(ModItems.BLOODSAMPLES.get())) {
                BloodPanel p = BloodPanelCodec.readSample(held);
                if (p != null) return p;
            }
        }
        return null;
    }

    // ---- render -----------------------------------------------------------------------------

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        int ox = (this.width - W) / 2;
        int oy = (this.height - H) / 2;
        BloodPanel panel = readHeldSample(); // read once per frame
        double[] lv = levels(panel);
        RowDef[] rows = PAGES[activeTab];

        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        blit(g, "ntri2", ox, oy, W, H);
        blit(g, "dna2", ox + 34, oy + 50, 50, 96);

        for (int slot = 0; slot < 7; slot++) {
            RowDef r = rows[slot];
            if (r.icon() != null) blit(g, r.icon(), ox + r.iconX(), oy + ICON_Y[slot], 25, 25);
        }

        // Page indicator: LED 0..activeTab lit, using the real 8x14 led sprite.
        for (int i = 0; i <= activeTab; i++) {
            blit(g, "led", ox + LED_X0 + i * LED_PITCH, oy + LED_Y, LED_W, LED_H);
        }

        for (int slot = 0; slot < 7; slot++) {
            if (!Double.isNaN(lv[slot])) drawBar(g, ox, oy + BAR_Y[slot], lv[slot]);
        }

        drawAlienation(g, ox, oy, panel);
        RenderSystem.disableBlend();

        for (int slot = 0; slot < 7; slot++) {
            RowDef r = rows[slot];
            if (r.labelKey() == null) continue;
            int colour = Double.isNaN(lv[slot]) ? COLOUR_MUTED : r.color();
            g.drawString(this.font,
                    Component.translatable("gui.immersivehealth.nutrient.label_" + r.labelKey()),
                    ox + 154, oy + labelY(slot), colour, false);
        }

        drawCompositionReadout(g, panel, ox, oy);

        // Hover tooltip over a bar strip.
        for (int slot = 0; slot < 7; slot++) {
            int y = oy + BAR_Y[slot];
            if (rows[slot].labelKey() == null) continue;
            if (mouseX > ox + 156 && mouseX < ox + 296 && mouseY > y && mouseY < y + 7) {
                List<Component> tip = new ArrayList<>();
                if (Double.isNaN(lv[slot])) {
                    tip.add(Component.translatable("gui.immersivehealth.nutrient.not_modelled"));
                } else {
                    tip.add(Component.literal(String.format(Locale.ROOT, "%.1f", lv[slot])));
                    if (activeTab == 0 && slot == 0 && panel != null) {
                        tip.add(Component.literal(String.format(Locale.ROOT,
                                "Atrophy: %.1f%%", panel.atrophy() * 100)));
                    }
                }
                g.renderComponentTooltip(this.font, tip, mouseX, mouseY);
            }
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    private void drawBar(GuiGraphics g, int ox, int y, double v) {
        if (v <= 10) blit(g, "bar1", ox + 156, y, 14, 7);
        if (v > 10)  blit(g, "bar2", ox + 156, y, 28, 7);
        for (int i = 0; i < SEG_X.length; i++) {
            if (v > 20 + 10 * i) blit(g, "bar3", ox + SEG_X[i], y, 15, 7);
        }
        if (v >= 90) blit(g, "bar4", ox + 156, y, 140, 7);
    }

    /**
     * Body mass and BMI, drawn beside the plate (D-061).
     *
     * <p>Deliberately <b>not</b> a slot: the plate's seven rows are all taken by nutrient tracks,
     * and a body's mass is not a nutrient you have a track of — so it sits beside the plate as a
     * plain reading, where a measurement belongs. Omitted when the held sample predates
     * composition, so an old sample renders exactly as it did rather than inventing a body.
     *
     * <p>Only the BMI carries colour: out-of-band is {@code deficiency}, and an out-of-band BMI
     * turns amber so the consequence conditions behind it are visible without a second legend.
     */
    private void drawCompositionReadout(GuiGraphics g, @Nullable BloodPanel panel, int ox, int oy) {
        if (panel == null) return;
        BloodPanel.Row mass = null;
        BloodPanel.Row bmi = null;
        for (BloodPanel.Row row : panel.macronutrients()) {
            if ("panel.immersivehealth.body_mass".equals(row.translationKey())) mass = row;
            else if ("panel.immersivehealth.bmi".equals(row.translationKey())) bmi = row;
        }
        if (mass == null && bmi == null) return;

        int x = ox + W + 8;
        int y = oy + 4;
        if (mass != null) {
            g.drawString(this.font,
                    Component.translatable("panel.immersivehealth.body_mass"),
                    x, y, COLOUR_MUTED, false);
            g.drawString(this.font,
                    Component.literal(String.format(Locale.ROOT, "%.1f kg", mass.amount())),
                    x, y + 10, 0xFFFFFFFF, false);
            y += 26;
        }
        if (bmi != null) {
            g.drawString(this.font,
                    Component.translatable("panel.immersivehealth.bmi"),
                    x, y, COLOUR_MUTED, false);
            int colour = bmi.deficiency() > 0 ? 0xFFFFAA55 : 0xFFFFFFFF;
            g.drawString(this.font,
                    Component.literal(String.format(Locale.ROOT, "%.1f", bmi.amount())),
                    x, y + 10, colour, false);
        }
    }

    /**
     * The alienation gauge (D-033): radiation lights the four-slot bar.
     *
     * <p>The reading is the sample's {@link com.haephestus.immersiveHealth.sim.RadiationExposure
     * radiation tier}, captured when the sample was drawn. Before, this method was a copy of
     * Health &amp; Disease's original condition table — tumour/cancer/parasite/ender — which lit
     * segments from disease flags this mod does not own and left radiation, which it does, with no
     * gauge at all. Tier {@code t} lights the first {@code t} segments; a body with no committed
     * radiation damage lights none.
     */
    private void drawAlienation(GuiGraphics g, int ox, int oy, @Nullable BloodPanel panel) {
        if (panel == null) return;
        int tier = panel.radiationTier();
        for (int i = 0; i < tier && i < 4; i++) {
            blit(g, "forbar", ox + 18 + i * 15, oy + 181, 16, 17);
        }
    }

    // ---- input ------------------------------------------------------------------------------

    /** Clicking one of the first PAGE_COUNT LEDs selects that page. */
    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int ox = (this.width - W) / 2;
        int oy = (this.height - H) / 2;
        for (int i = 0; i < PAGE_COUNT; i++) {
            int x = ox + LED_X0 + i * LED_PITCH;
            if (mx >= x && mx < x + LED_W && my >= oy + LED_Y && my < oy + LED_Y + LED_H) {
                activeTab = i;
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 263 /* LEFT */)  { activeTab = Math.floorMod(activeTab - 1, PAGE_COUNT); return true; }
        if (key == 262 /* RIGHT */) { activeTab = Math.floorMod(activeTab + 1, PAGE_COUNT); return true; }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null && this.minecraft.player != null) {
            this.minecraft.player.closeContainer();
        }
        super.onClose();
    }

    private void blit(GuiGraphics g, String name, int x, int y, int w, int h) {
        g.blit(new ResourceLocation(NS, "textures/screens/" + name + ".png"),
                x, y, 0f, 0f, w, h, w, h);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
