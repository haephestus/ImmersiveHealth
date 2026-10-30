package com.example.bodysense;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Random;

/**
 * Turns the truth about the body into what the character can feel.
 *
 * This class is the heart of the design. The screen is a body sense, not a chart, so the output
 * is allowed to be incomplete and misleading:
 *
 *  - Adrenaline and shock dull pain, so a serious injury can feel mild or like nothing.
 *  - Numb limbs (cold or nerve damage) report nothing, not even wetness from bleeding.
 *  - A bad arm or leg injury can be felt in the chest instead (referred pain).
 *
 * It is pure logic with no Minecraft imports, so it can be unit tested. Tune the thresholds here.
 */
public final class PerceptionFilter {

    private PerceptionFilter() {
    }

    public static EnumMap<Limb, LimbFeel> feel(BodyTruth t) {
        EnumMap<Limb, LimbFeel> out = new EnumMap<>(Limb.class);

        float dull = clamp(t.adrenaline * 0.7f + t.shock * 0.8f, 0f, 0.95f);
        float feverBody = clamp((t.coreTemp - 37.8f) / 2.5f, 0f, 1f);
        float chill = clamp((36.0f - t.coreTemp) / 4.0f, 0f, 1f);
        float referred = referredPain(t, dull);

        for (Limb limb : Limb.values()) {
            TrueLimbState s = t.get(limb);
            EnumSet<Sensation> kinds = EnumSet.noneOf(Sensation.class);
            float strength = 0f;
            int painLevel = 0;
            boolean numb = s.nerve() > 0.5f || s.cold() > 0.75f;

            if (numb) {
                kinds.add(Sensation.NUMB);
                strength = 1f;
            } else {
                float pain = Math.max(s.fracture(), Math.max(s.bruise() * 0.5f, s.infection() * 0.6f)) * (1f - dull);
                if (limb == Limb.TORSO) {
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
                if (limb == Limb.TORSO) {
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
                        || (limb.isLeg() && s.fracture() > 0.6f)
                        || (limb == Limb.HEAD && (t.bloodLoss > 0.3f || t.shock > 0.4f || chill > 0.3f))
                        || (limb == Limb.TORSO && t.shock > 0.4f);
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
            out.put(limb, new LimbFeel(kinds, level, wet, painLevel));
        }
        return out;
    }

    /**
     * Strength of pain felt in the chest because of a badly broken arm or leg.
     * Whether it happens is decided once from the seed, so it stays stable for the same injury.
     */
    private static float referredPain(BodyTruth t, float dull) {
        float referred = 0f;
        for (Limb limb : Limb.values()) {
            if (!(limb.isArm() || limb.isLeg())) {
                continue;
            }
            if (t.get(limb).fracture() > 0.6f) {
                Random r = new Random(t.seed ^ (limb.ordinal() * 0x9E3779B97F4A7C15L));
                if (r.nextFloat() < 0.5f) {
                    referred = Math.max(referred, 0.4f * (1f - dull));
                }
            }
        }
        return referred;
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
