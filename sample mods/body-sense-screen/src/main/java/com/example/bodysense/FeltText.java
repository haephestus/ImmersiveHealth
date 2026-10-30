package com.example.bodysense;

import java.util.Map;

/**
 * Writes the subjective description of a limb. The text describes sensation, never the cause:
 * "a hot, sharp line of pain", not "fractured radius".
 *
 * Each sensation has two phrasings. The variant is picked from a stable seed so the text does not
 * change every time the screen refreshes.
 */
public final class FeltText {

    private FeltText() {
    }

    private static final Map<Limb, String> NEUTRAL = Map.of(
            Limb.HEAD, "Your head feels clear.",
            Limb.TORSO, "Your breathing is slow and even.",
            Limb.LEFT_ARM, "Nothing here hurts.",
            Limb.RIGHT_ARM, "Nothing here hurts.",
            Limb.LEFT_LEG, "Steady. It takes your weight without complaint.",
            Limb.RIGHT_LEG, "Steady. It takes your weight without complaint.");

    public static String describe(Limb limb, LimbFeel f, long seed) {
        if (f.kinds().isEmpty() && !f.wet()) {
            return NEUTRAL.get(limb);
        }
        int variant = (int) Math.floorMod(seed + limb.ordinal(), 2L);
        StringBuilder sb = new StringBuilder();

        Sensation first = f.dominant();
        if (first != null) {
            sb.append(line(first, limb, f.painLevel(), variant));
            for (Sensation s : f.kinds()) {
                if (s != first) {
                    sb.append(' ').append(line(s, limb, f.painLevel(), variant));
                    break;
                }
            }
        }
        if (f.wet()) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append("It feels warm and wet.");
        }
        return sb.toString();
    }

    /** "painLevel" only matters for PAIN; the other sensations have a single wording per variant. */
    private static String line(Sensation s, Limb limb, int painLevel, int v) {
        String n = limb.noun();
        return switch (s) {
            case NUMB -> v == 0
                    ? "You cannot tell whether your " + n + " is still there."
                    : "Your " + n + " feels distant, as if it belongs to someone else.";
            case PAIN -> switch (Math.max(1, Math.min(3, painLevel))) {
                case 1 -> v == 0
                        ? "A dull ache sits in your " + n + "."
                        : "Your " + n + " feels sore and tender.";
                case 2 -> v == 0
                        ? "Your " + n + " throbs with a steady, hard pain."
                        : "A deep, grinding pain settles in your " + n + ".";
                default -> v == 0
                        ? "A hot, sharp line of pain runs through your " + n + "."
                        : "White-hot pain floods your " + n + ".";
            };
            case THROB -> v == 0
                    ? "Your " + n + " feels tight and swollen."
                    : "Your " + n + " pulses in time with your heart.";
            case COLD -> v == 0
                    ? "Your " + n + " aches with cold and answers slowly."
                    : "The cold has sunk deep into your " + n + ".";
            case FEVER -> v == 0
                    ? "Your " + n + " prickles with heat."
                    : "Heat rolls through your " + n + ".";
            case WEAK -> v == 0
                    ? "Your " + n + " feels heavy and unreliable."
                    : "Your " + n + " feels thin and weak.";
        };
    }

    /**
     * What happens when the player presses on the limb. This is the one place the truth leaks
     * through, which is why it is a risky action. A masked fracture can still be found this way,
     * unless the limb is numb.
     */
    public static String press(Limb limb, LimbFeel f, TrueLimbState truth) {
        if (f.has(Sensation.NUMB)) {
            return "You feel pressure, but little else.";
        }
        if (truth.fracture() > 0.5f) {
            return f.has(Sensation.PAIN)
                    ? "Something shifts under your fingers with a dull grind. Pain flares."
                    : "Something shifts under your fingers with a dull grind.";
        }
        if (truth.bleeding() > 0.2f) {
            return "Pressing slows the warmth, but your fingers come away dark.";
        }
        if (truth.infection() > 0.5f) {
            return "The skin is hot and tender under your fingers.";
        }
        if (f.has(Sensation.PAIN)) {
            return "It hurts more when you press.";
        }
        return "You press along it. Nothing complains.";
    }

    /** True when pressing should make the character flinch (and cost something). */
    public static boolean hurts(LimbFeel f, TrueLimbState truth) {
        return !f.has(Sensation.NUMB) && (truth.fracture() > 0.3f || f.has(Sensation.PAIN));
    }
}
