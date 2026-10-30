package com.haephestus.immersiveHealth.client.screens;

import com.haephestus.immersiveHealth.client.screens.ContainerPlateScreen.Label;
import com.haephestus.immersiveHealth.client.screens.ContainerPlateScreen.Plate;
import com.haephestus.immersiveHealth.client.screens.ContainerPlateScreen.PlateSpec;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * The plate, image-height and label data for the five machine screens.
 *
 * <p><b>Every offset is decoded from the upstream {@code renderBg}/{@code renderLabels}.</b> The
 * purifier is the only one whose second plate is not {@code inventury.png} at the bottom — its main
 * plate is drawn 14 pixels <em>above</em> the GUI origin (a negative Y) and is 105 tall, so the
 * player inventory still starts at +96. The chair has a single 176x205 plate and nothing else.
 *
 * <p><b>The purifier's label text is real UI and is kept.</b> Unlike the extractor's process lights
 * and the thickener's tank readout, "purifying" is a static string, not machine state, so it ports.
 * Its color is upstream's {@code -3347219} ({@code 0xFFCCDEED}). The other four screens draw no
 * label at all.
 */
public final class MachineScreens {

    private MachineScreens() {}

    private static ResourceLocation tex(String name) {
        return new ResourceLocation("immersivehealth", "textures/screens/" + name + ".png");
    }

    public static final PlateSpec EXTRACT = new PlateSpec(166, List.of(
            new Plate(tex("extract0"), 0, 0, 176, 80),
            new Plate(tex("inventury"), 0, 74, 176, 100)), null);

    public static final PlateSpec THICKENER = new PlateSpec(190, List.of(
            new Plate(tex("thickener"), 0, 0, 176, 100),
            new Plate(tex("inventury"), 0, 96, 176, 100)), null);

    public static final PlateSpec PURIFY = new PlateSpec(190, List.of(
            new Plate(tex("purify2"), 0, -14, 176, 105),
            new Plate(tex("inventury"), 0, 96, 176, 100)),
            new Label(Component.translatable("gui.immersivehealth.purify.label_purifying"),
                    62, 42, 0xFFCCDEED));

    public static final PlateSpec TUBE = new PlateSpec(150, List.of(
            new Plate(tex("tube2"), 0, 0, 176, 60),
            new Plate(tex("inventury"), 0, 58, 176, 100)), null);

    public static final PlateSpec CHAIR = new PlateSpec(205, List.of(
            new Plate(tex("chair"), 0, 0, 176, 205)), null);
}
