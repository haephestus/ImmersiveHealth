package com.haephestus.immersiveHealth.sim;

import com.haephestus.immersiveHealth.capabilities.Thirst;

/**
 * The cost of drawing blood, as pure rules.
 *
 * <p>Kept free of Minecraft types so it is testable in plain JUnit, and separate from the item
 * that triggers it for the same reason {@code Nutrition.drainBase} is: the item is a one-line
 * adapter and the numbers live somewhere they can be tested.
 *
 * <h2>Why drawing costs anything</h2>
 * A free sample makes the whole examination loop a formality — a player presses a button and
 * receives a full readout of their own body, which is exactly the information the table exists
 * to make them work for.
 *
 * <p><b>The cost is volume now, not protein.</b> D-023/D-029 charged a protein stand-in because
 * blood volume was unmodelled; D-051 models it, so the stand-in is retired. A draw removes
 * circulating volume isotonically — the same physical act as a small haemorrhage, just measured —
 * so it is charged through {@link BodyVolumes#removeIsotonic}. That means the cost shows up as
 * <b>hypovolemia</b> (and therefore thirst), which is the honest consequence: repeated sampling
 * drains the vascular space the body defends first.
 */
public final class BloodDraw {

    /** Litres of blood a single sample removes. A vial, not a wound. */
    public static final double VOLUME_COST_LITRES = 0.25;

    /**
     * Total body water fraction below which a draw is refused.
     *
     * <p>A body that is already short of fluid cannot spare a sample. Refusing rather than
     * draining to empty keeps the examination loop from being usable as a way to harm yourself
     * when you can least afford it — the same "refuse, do not partially spend" rule the old
     * protein cost used.
     */
    public static final double MIN_HYDRATION_FRACTION = 0.7;

    private BloodDraw() {}

    /**
     * Charges a draw against the body.
     *
     * @return true if the draw happened, false if the body could not afford it
     */
    public static boolean draw(Thirst thirst) {
        if (thirst == null) return false;
        if (thirst.getHydrationFraction() < MIN_HYDRATION_FRACTION) return false;
        BodyVolumes.State before = thirst.state();
        BodyVolumes.State after = BodyVolumes.removeIsotonic(before, VOLUME_COST_LITRES);
        // The model is the source of truth: if it removed nothing (an empty body that somehow
        // passed the gate), do not report a draw that did not happen.
        if (after.total() >= before.total()) return false;
        thirst.setState(after);
        return true;
    }

    public static boolean canDraw(Thirst thirst) {
        return thirst != null && thirst.getHydrationFraction() >= MIN_HYDRATION_FRACTION;
    }
}
