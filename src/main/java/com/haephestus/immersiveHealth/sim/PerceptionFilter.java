package com.haephestus.immersiveHealth.sim;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Random;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;

/**
 * Turns the truth in a {@link BodyInjurySnapshot} into what the character can feel.
 *
 * <p>This class is the heart of the body-sense screen. The screen is a body sense, not a
 * chart, so the output is allowed to be incomplete and misleading:
 *
 * <ul>
 *   <li>Adrenaline and shock dull pain, so a serious injury can feel mild or like nothing.</li>
 *   <li>Numb limbs (cold or nerve damage) report nothing, not even wetness from bleeding.</li>
 *   <li>A bad arm or leg injury can be felt in the chest instead (referred pain).</li>
 * </ul>
 *
 * <p>Ported from the body-sense screen design, keyed onto {@link BodyRegion} instead of the
 * sample's own limb enum. Pure logic with no Minecraft imports, so it can be unit tested.
 * Tune the thresholds here, and nowhere else.
 */
public final class PerceptionFilter {

    private PerceptionFilter() {
    }

    public static EnumMap<BodyRegion, LimbFeel> feel(BodyInjurySnapshot t) {
        float dull = clamp(t.adrenaline() * 0.7f + t.shock() * 0.8f, 0f, 0.95f);
        float feverBody = clamp((t.coreTemp() - 37.8f) / 2.5f, 0f, 1f);
        float chill = clamp((36.0f - t.coreTemp()) / 4.0f, 0f, 1f);
        long seed = seedOf(t);
        float referred = referredPain(t, seed, dull);

        EnumMap<BodyRegion, LimbFeel> out = new EnumMap<>(BodyRegion.class);
        for (BodyRegion region : BodyRegion.values()) {
            TrueLimbState s = TrueLimbState.from(t.limb(region));
            EnumSet<Sensation> kinds = EnumSet.noneOf(Sensation.class);
            float strength = 0f;
            int painLevel = 0;
            boolean numb = s.nerve() > 0.5f || s.cold() > 0.75f;

            if (numb) {
                kinds.add(Sensation.NUMB);
                strength = 1f;
            } else {
                float pain = Math.max(s.fracture(), Math.max(s.bruise() * 0.5f, s.infection() * 0.6f))
                        * (1f - dull);
                if (region == BodyRegion.CHEST) {
                    pain = Math.max(pain, referred);
                }
                if (pain > 0.15f) {
                    kinds.add(Sensation.PAIN);
                    strength = Math.max(strength, pain);
                    painLevel = Math.max(1, Math.min(3, (int) Math.ceil(clamp(pain, 0f, 1f) * 3f)));
                }

                boolean swollen = s.fracture() > 0.3f || s.bruise() > 0.5f;
                boolean bleedingPulse = s.bleeding() > 0.3f;
                if (dull < 0.7f && (swollen || bleedingPulse)) {
                    kinds.add(Sensation.THROB);
                    strength = Math.max(strength, bleedingPulse ? s.bleeding() * 0.8f : 0.4f);
                }

                float cold = s.cold();
                if (region == BodyRegion.CHEST) {
                    cold = Math.max(cold, chill);
                }
                if (cold > 0.3f) {
                    kinds.add(Sensation.COLD);
                    strength = Math.max(strength, cold);
                }

                float fever = Math.max(feverBody, s.infection() > 0.5f ? s.infection() : 0f);
                if (fever > 0.1f) {
                    kinds.add(Sensation.FEVER);
                    strength = Math.max(strength, fever);
                }

                boolean weak = s.nerve() > 0.25f
                        || (isLeg(region) && s.fracture() > 0.6f)
                        || (region == BodyRegion.HEAD && (t.bloodLoss() > 0.3f || t.shock() > 0.4f || chill > 0.3f))
                        || (region == BodyRegion.CHEST && t.shock() > 0.4f);
                if (weak) {
                    kinds.add(Sensation.WEAK);
                    strength = Math.max(strength, 0.35f);
                }
            }

            // A numb limb cannot feel wetness. Unnoticed bleeding is part of the danger.
            boolean wet = !numb && s.bleeding() > 0.2f;
            if (wet) {
                strength = Math.max(strength, s.bleeding() * 0.7f);
            }

            int level = 0;
            if (!kinds.isEmpty() || wet) {
                level = (int) Math.ceil(clamp(strength, 0f, 1f) * 3f);
                level = Math.max(1, Math.min(3, level));
            }
            out.put(region, new LimbFeel(kinds, level, wet, painLevel));
        }
        return out;
    }

    /**
     * Strength of pain felt in the chest because of a badly broken arm or leg. Whether it
     * happens is decided once from a seed derived from the truth itself, so the same injury
     * always produces the same referred pain while the screen refreshes.
     */
    private static float referredPain(BodyInjurySnapshot t, long seed, float dull) {
        float referred = 0f;
        for (BodyRegion region : BodyRegion.values()) {
            if (!(isArm(region) || isLeg(region))) {
                continue;
            }
            if (TrueLimbState.from(t.limb(region)).fracture() > 0.6f) {
                Random r = new Random(seed ^ (region.ordinal() * 0x9E3779B97F4A7C15L));
                if (r.nextFloat() < 0.5f) {
                    referred = Math.max(referred, 0.4f * (1f - dull));
                }
            }
        }
        return referred;
    }

    /**
     * A stability seed for the current injury, hashed from the wound contents of the
     * snapshot. Nothing here is random across refreshes: the same truth always gives the
     * same seed, and therefore the same feel and the same phrasing. The screen passes this
     * same seed to {@code FeltText} so the chosen variant stays consistent.
     */
    public static long seedOf(BodyInjurySnapshot t) {
        long seed = 0x2545F4914F6CDD1DL;
        for (int i = 0; i < t.count(); i++) {
            seed = seed * 31L + 0x1000L + i;
            for (String wound : t.limb(i).wounds()) {
                seed = seed * 31L + wound.hashCode();
            }
        }
        return seed;
    }

    private static boolean isArm(BodyRegion region) {
        return region == BodyRegion.LEFT_ARM || region == BodyRegion.RIGHT_ARM;
    }

    private static boolean isLeg(BodyRegion region) {
        return region == BodyRegion.LEFT_LEG || region == BodyRegion.RIGHT_LEG;
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
