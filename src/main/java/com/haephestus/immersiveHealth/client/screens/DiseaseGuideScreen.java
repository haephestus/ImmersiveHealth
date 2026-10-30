package com.haephestus.immersiveHealth.client.screens;

import com.haephestus.immersiveHealth.content.DiseaseFramework;
import com.haephestus.immersiveHealth.content.ImmersiveHealthIds;
import com.haephestus.immersiveHealth.sim.disease.Cause;
import com.haephestus.immersiveHealth.sim.disease.DebuffDef;
import com.haephestus.immersiveHealth.sim.disease.Debuffs;
import com.haephestus.immersiveHealth.sim.disease.Disease;
import com.haephestus.immersiveHealth.sim.disease.DiseaseProfile;
import com.haephestus.immersiveHealth.sim.disease.Marker;
import com.haephestus.immersiveHealth.sim.disease.Syndrome;
import com.haephestus.immersiveHealth.sim.disease.SyndromeDef;
import com.haephestus.immersiveHealth.sim.disease.SyndromeRegistry;
import com.haephestus.immersiveHealth.sim.disease.TreatmentClass;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.effect.MobEffect;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * The in-game field guide: a hand-rolled book screen holding the disease detail the board's
 * detail page deliberately leaves off.
 *
 * <p>The upstream mod put this kind of detail in a Patchouli manual. This mod does not depend on
 * Patchouli (D-007), so the same content is rendered here as a plain {@link Screen} over the same
 * derived model data — cause, treatment, retention, carrier state, blood markers and the
 * presentation ladder with its effects — one disease per spread, with the same prev/next arrows as
 * the board and {@code Esc} returning to the detail screen it was opened from.
 *
 * <p>Until D-054's second pass, this detail formed a footer under the board's plate. The user's
 * direction moved it here: the plate keeps the at-a-glance read — the felt-symptom icons and the
 * level pips — while the tables leave the board's screen for the book.
 *
 * <p>Like the board, this is payload-free: the content is the static disease/syndrome registries,
 * which both sides build identically, so there is no menu and no packet.
 */
public final class DiseaseGuideScreen extends Screen {

    // ---- page geometry (pixels) --------------------------------------------------------------
    /** The page fits the default 240-unit GUI height; the old 250-tall detail clipped at the top. */
    private static final int W = 300;
    private static final int H = 230;

    private static final int PAGE_LEFT_X = 14;
    private static final int PAGE_RIGHT_X = 152;
    private static final int PAGE_W = 132;

    private static final int TITLE_Y = 10;
    private static final int NAME_Y = 22;
    private static final int RULE_Y = 38;
    private static final int BODY_TOP = 46;
    private static final int LINE = 9;

    private static final int NAV_W = 50, NAV_H = 20, NAV_Y = H - 28;
    private static final int NAV_LEFT_X = 14;
    private static final int NAV_RIGHT_X = W - NAV_W - 14;

    private static final int C_PANEL = 0xC0101010;
    private static final int C_BORDER = 0xFF4A4A4A;
    private static final int C_NAME = 0xFFFFE0A0;
    private static final int C_SECTION = 0xFF9A9A9A;
    private static final int C_BODY = 0xFFD0D0D0;
    private static final int C_MUTED = 0xFF808080;

    private static final String ATLAS = "textures/screens/atlas/";
    private static final String KEY = "gui.immersivehealth.guide.";

    private final Screen parent;
    private final List<DiseaseProfile> profiles;
    private final SyndromeRegistry syndromes;
    private int index;

    public DiseaseGuideScreen(Screen parent, List<DiseaseProfile> profiles, int index) {
        super(Component.translatable(KEY + "title"));
        this.parent = parent;
        this.profiles = profiles;
        this.index = Math.max(0, Math.min(index, profiles.size() - 1));
        this.syndromes = DiseaseFramework.engine().syndromeRegistry();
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
                0, 0, NAV_H, new ResourceLocation(ImmersiveHealthIds.MOD_ID, ATLAS + "imagebutton_butt2.png"),
                NAV_W, NAV_H * 2,
                e -> step(-1)));
        addRenderableWidget(new ImageButton(
                ox + NAV_RIGHT_X, oy + NAV_Y, NAV_W, NAV_H,
                0, 0, NAV_H, new ResourceLocation(ImmersiveHealthIds.MOD_ID, ATLAS + "imagebutton_butt21.png"),
                NAV_W, NAV_H * 2,
                e -> step(1)));
    }

    private void step(int delta) {
        if (profiles.isEmpty()) {
            return;
        }
        index = (index + delta + profiles.size()) % profiles.size();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);

        int ox = originX();
        int oy = originY();

        // The page leaf, then the header, then the columns inside a scissor so a long ladder
        // cannot smear over the nav arrows.
        g.fill(ox, oy, ox + W, oy + H, C_PANEL);
        border(g, ox, oy, ox + W, oy + H, C_BORDER);

        if (profiles.isEmpty()) {
            super.render(g, mouseX, mouseY, partialTick);
            return;
        }

        Disease disease = profile().disease();
        Component counter = Component.translatable(KEY + "entry_of", index + 1, profiles.size());

        g.drawString(this.font, Component.translatable(KEY + "title"),
                ox + PAGE_LEFT_X, oy + TITLE_Y, C_SECTION, false);
        g.drawString(this.font, counter,
                ox + W - PAGE_LEFT_X - this.font.width(counter),
                oy + TITLE_Y, C_MUTED, false);
        g.drawString(this.font, disease.display(), ox + PAGE_LEFT_X, oy + NAME_Y, C_NAME, false);
        g.fill(ox + PAGE_LEFT_X, oy + RULE_Y, ox + W - PAGE_LEFT_X, oy + RULE_Y + 1, C_BORDER);

        g.enableScissor(ox + 4, oy + BODY_TOP - 2, ox + W - 4, oy + NAV_Y - 2);
        drawColumns(g, ox, oy);
        g.disableScissor();

        super.render(g, mouseX, mouseY, partialTick);
    }

    private void drawColumns(GuiGraphics g, int ox, int oy) {
        Disease disease = profile().disease();

        // Left column: how the disease is contracted, treated and detected.
        int y = oy + BODY_TOP;
        y = labeled(g, "cause", causeName(disease.cause()), ox + PAGE_LEFT_X, y, PAGE_W);
        y = labeled(g, "treated_by", treatmentNames(disease.treatableBy()), ox + PAGE_LEFT_X, y, PAGE_W);
        if (disease.retainedOnDeath()) {
            y = wrapped(g, Component.translatable(KEY + "retained"),
                    ox + PAGE_LEFT_X, y, PAGE_W, C_MUTED);
        }
        if (disease.isCarrierState()) {
            y = wrapped(g, Component.translatable(KEY + "carrier"),
                    ox + PAGE_LEFT_X, y, PAGE_W, C_MUTED);
        }
        y += LINE;
        y = section(g, "markers", ox + PAGE_LEFT_X, y);
        y = wrapped(g, markerLine(profile().markers()), ox + PAGE_LEFT_X + 2, y, PAGE_W - 2, C_BODY);

        // Right column: the presentation ladder and its direct effects.
        int ry = oy + BODY_TOP;
        ry = section(g, "presents", ox + PAGE_RIGHT_X, ry);
        if (profile().presentations().isEmpty()) {
            ry = wrapped(g, Component.translatable(KEY + "no_presentation"),
                    ox + PAGE_RIGHT_X + 2, ry, PAGE_W - 2, C_MUTED);
        } else {
            for (Syndrome syndrome : profile().presentations()) {
                SyndromeDef def = this.syndromes.find(syndrome).orElse(null);
                String display = def != null ? def.display() : syndrome.id();
                ry = wrapped(g, Component.literal("\u2022 " + display),
                        ox + PAGE_RIGHT_X + 2, ry, PAGE_W - 2, C_BODY);
                ry = wrapped(g, effectLine(def),
                        ox + PAGE_RIGHT_X + 6, ry, PAGE_W - 6, C_MUTED);
            }
        }
    }

    /** A "Label:" line where an empty value keeps just the label, as the native screens had it. */
    private int labeled(GuiGraphics g, String key, Component value, int x, int y, int width) {
        MutableComponent line = Component.translatable(KEY + key);
        if (!value.getString().isEmpty()) {
            line.append(": ").append(value);
        }
        return wrapped(g, line, x, y, width, C_BODY);
    }

    private int section(GuiGraphics g, String key, int x, int y) {
        return wrapped(g, Component.translatable(KEY + key), x, y, PAGE_W, C_SECTION);
    }

    private int wrapped(GuiGraphics g, Component text, int x, int y, int width, int color) {
        for (FormattedCharSequence line : this.font.split(text, Math.max(1, width))) {
            g.drawString(this.font, line, x, y, color, false);
            y += LINE;
        }
        return y;
    }

    // ---- model -> text ----------------------------------------------------------------------

    private static Component causeName(Cause cause) {
        return Component.translatableWithFallback(KEY + "cause." + lower(cause.name()),
                prettify(cause.name()));
    }

    /** Treatment classes in a stable order — a {@code Set.of} has no iteration order to rely on. */
    private static Component treatmentNames(Set<TreatmentClass> treatments) {
        List<TreatmentClass> ordered = new ArrayList<>(treatments);
        ordered.sort(Comparator.comparingInt(TreatmentClass::ordinal));
        MutableComponent line = Component.empty();
        for (int i = 0; i < ordered.size(); i++) {
            if (i > 0) {
                line.append(", ");
            }
            TreatmentClass kind = ordered.get(i);
            line.append(Component.translatableWithFallback(KEY + "treatment." + lower(kind.name()),
                    prettify(kind.name())));
        }
        return line;
    }

    /** The distinct vanilla effects a syndrome composes, or a "no direct symptom" note. */
    private static Component effectLine(@Nullable SyndromeDef def) {
        if (def == null || def.debuffs().isEmpty()) {
            return Component.translatable(KEY + "no_effect");
        }
        List<String> ids = def.debuffs().stream()
                .map(Debuffs::find)
                .flatMap(Optional::stream)
                .map(DebuffDef::effectId)
                .distinct()
                .toList();
        MutableComponent line = Component.empty();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) {
                line.append(", ");
            }
            line.append(effectName(ids.get(i)));
        }
        return line;
    }

    private static Component effectName(String effectId) {
        ResourceLocation id = ResourceLocation.tryParse(effectId);
        MobEffect effect = id == null ? null : ForgeRegistries.MOB_EFFECTS.getValue(id);
        return effect != null ? effect.getDisplayName() : Component.literal(effectId);
    }

    private static Component markerLine(List<Marker> markers) {
        MutableComponent line = Component.empty();
        for (int i = 0; i < markers.size(); i++) {
            if (i > 0) {
                line.append(", ");
            }
            Marker marker = markers.get(i);
            line.append(Component.translatableWithFallback(KEY + "marker." + lower(marker.name()),
                    prettify(marker.name())));
        }
        return line;
    }

    // ---- helpers ----------------------------------------------------------------------------

    @Override
    public void onClose() {
        if (this.minecraft != null && this.parent != null) {
            this.minecraft.setScreen(this.parent);
            return;
        }
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int originX() {
        return (this.width - W) / 2;
    }

    private int originY() {
        return (this.height - H) / 2;
    }

    private static void border(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        g.fill(x0, y0, x1, y0 + 1, color);
        g.fill(x0, y1 - 1, x1, y1, color);
        g.fill(x0, y0, x0 + 1, y1, color);
        g.fill(x1 - 1, y0, x1, y1, color);
    }

    private static String lower(String enumName) {
        return enumName.toLowerCase(Locale.ROOT);
    }

    /** "OSMOTIC_PRESSURE" -> "Osmotic pressure". The fallback for an untranslated enum name. */
    private static String prettify(String enumName) {
        String lower = lower(enumName).replace('_', ' ');
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }
}