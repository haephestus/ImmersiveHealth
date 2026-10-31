package com.haephestus.immersiveHealth.sim;

/**
 * The shock ladder: how far a body has fallen down the haemorrhage classes, and what that
 * costs it.
 *
 * <p><b>Pure.</b> No events, no entities, no config reads — every rate arrives as an
 * argument. Same contract as {@link Bleeding} and {@link Hydration}, and for the same reason:
 * the shape of a dying body is testable without a Minecraft runtime, and this is the part
 * that has to be right.
 *
 * <h2>Why the classes at all</h2>
 *
 * <p>The pre-D-079 model had one shape: blood leaves, the vascular space empties, the thirst
 * ladder reads it and the player gets progressively debuffed. Two things were wrong with that.
 * The <em>pace</em> was uniform, and the <em>outcome</em> was never death — a body could
 * bleed out completely and keep living on debuffs, which is the worst of both worlds: the
 * maths was a sprint to zero with no compensation phase, and the consequence was cosmetic.
 *
 * <p>Clinical haemorrhage is not uniform either. The four ATLS classes are a description of
 * <em>compensated</em> versus <em>decompensated</em> loss, and the body's response changes
 * shape at each threshold:
 *
 * <ul>
 *   <li><b>Class I (to 15%)</b> — the body shifts fluid into the vascular space and
 *       compensates. No organ failure. This is the phase that gives a player the minutes
 *       they need to notice a wound and reach for a bandage.</li>
 *   <li><b>Class II (15-30%)</b> — the compensation breaks; kidney stress, tachycardia, the
 *       body starts paying for the loss. Organ failure over hours, death over hours if
 *       untreated.</li>
 *   <li><b>Class III (30-40%)</b> — critical hypoperfusion. Kidneys and liver begin failing
 *       within minutes to hours; the large majority of bleeding deaths happen in this
 *       window.</li>
 *   <li><b>Class IV (over 40%)</b> — pre-terminal. The brain, heart and kidneys are
 *       oxygen-starved; cardiovascular collapse in minutes.</li>
 * </ul>
 *
 * <p>Two properties of that list are the design, not the decoration:
 *
 * <ol>
 *   <li><b>The thresholds are on blood volume lost, not on time.</b> A body that has lost
 *       40% of its blood is in Class IV whether it took ten minutes or three hours. Time
 *       matters only through how fast the volume goes, and the rate is the config's job.</li>
 *   <li><b>The classes are reversible while the volume is.</b> A Class II body that gets
 *       fluid and stops bleeding comes back down the ladder. The damage already taken does
 *       not come back with it, but the <em>rate</em> of further damage does — which is the
 *       whole reason resuscitative play is worth doing in the field, and the reason this
 *       model measures a deficit rather than a timer.</li>
 * </ol>
 *
 * <h2>What the classes mean here</h2>
 *
 * <p>Class fractions are of <b>blood volume</b> ({@link #BLOOD_VOLUME_LITRES}), which is the
 * clinical denominator: a 5 L adult loses 750 mL to reach the end of Class I. The deficit
 * this class reads is the <em>circulating</em> volume — the vascular compartment of {@code
 * BodyVolumes.State}, against its 5 L setpoint — and nothing else. Whole-body water lost by
 * sweat, kidney and diuresis is the thirst system's business ({@code Hydration}); ordinary
 * thirst never ladders here, because {@link com.haephestus.immersiveHealth.sim.BodyVolumes#redistribute}
 * defends plasma against every drain on the body at up to the tissue-shift rate. Shock
 * begins where a drain beats that refill — a bleeding wound, an anticoagulation window, or
 * a reservoir already dry — and reverses as the body resuscitates, because a stabilised
 * bleed that has been drunk back climbs the volume back from behind.
 *
 * <p><b>The dead body is not the drained one.</b> This class decides how fast the body is
 * <em>losing</em> ground; it does not decide the death. Death is the body's own authority
 * ({@code Injury#isDead}) reading the regional pools, exactly as it is for starvation — the
 * haemorrhage ladder spends health on the regions, and the region pools decide when the
 * heart stops. Keeping those two separate is what makes "resuscitate before the pulse goes"
 * expressible: a Class III body can be pulled back if it is still alive, and the class only
 * tells you how fast it is being spent.
 */
public final class Hemorrhage {

    /**
     * Clinical blood volume, in litres — the denominator every class fraction is taken of.
     *
     * <p>Matches {@link BodyVolumes#VASCULAR_SETPOINT}: the model's vascular space is the
     * blood, and this is the volume the four classes are written against.
     */
    public static final double BLOOD_VOLUME_LITRES = 5.0;

    /** Class I boundary: at 15% of blood volume lost the body is still compensating. */
    public static final double CLASS_I_FRACTION = 0.15;

    /** Class II boundary: 30% lost, the compensation breaks and organs begin to suffer. */
    public static final double CLASS_II_FRACTION = 0.30;

    /** Class III boundary: 40% lost, critical hypoperfusion — where most bleeding deaths happen. */
    public static final double CLASS_III_FRACTION = 0.40;

    /**
     * The bleed rate the config ships with: 0.0012 litres per tick is 0.024 litres per
     * second at severity 1.0 — deliberately far below the 0.2 l/s tissue-refill rate
     * ({@link com.haephestus.immersiveHealth.sim.BodyVolumes#redistribute}), which is the
     * homeostasis shield the ladder now respects. A lone wound of this severity cannot
     * de-compensate: the refill defends plasma faster than the wound drains it, the deficit
     * lands as falling total body water (the thirst system's readout), and the shock ladder
     * stays silent. The classes only gate on a drain that BEATS the refill — wounds summing
     * to roughly eight times this rate or more, an anticoagulation window multiplying the
     * drain, or a reservoir already at empty when the wound lands. The arithmetic timeline
     * of an unopposed drain (Class II at 31 s, III at 62 s, IV at 83 s) survives only as a
     * calibration card for that regime; the config comment in IHConfig quotes it.
     */
    public static final double DEFAULT_BLEED_RATE_LITRES_PER_TICK = 0.0012;

    /** The Class II spend the config ships with: 0.4 HP/s — organ failure over minutes. */
    public static final double DEFAULT_CLASS_II_DAMAGE_PER_SECOND = 0.4;

    /** The Class III spend the config ships with: 1.0 HP/s — the majority-death window. */
    public static final double DEFAULT_CLASS_III_DAMAGE_PER_SECOND = 1.0;

    /** The Class IV spend the config ships with: 3.0 HP/s — cardiovascular collapse in minutes. */
    public static final double DEFAULT_CLASS_IV_DAMAGE_PER_SECOND = 3.0;

    private Hemorrhage() {}

    /**
     * The haemorrhage class a body is in, from the volume it has lost.
     *
     * <p>Named for the clinical classes so the mapping is checkable against the literature
     * rather than against taste. The thresholds are on the fraction of blood volume lost.
     */
    public enum Stage {
        /** Class I: compensated. No organ failure; this is the window to stop the bleed. */
        COMPENSATED,
        /** Class II: 15-30% lost. Kidney stress and tachycardia; organ failure over hours. */
        CLASS_II,
        /** Class III: 30-40% lost. Critical hypoperfusion; kidneys and liver failing fast. */
        CLASS_III,
        /** Class IV: over 40% lost. Pre-terminal; cardiovascular collapse in minutes. */
        CLASS_IV
    }

    /**
     * The volume the body is short of full plasma, in litres — the vascular fill below its
     * setpoint.
     *
     * <p>Blood volume loss is the only signal the shock ladder prices. Total body water is
     * <em>not</em> a proxy for it: a body low on whole water is a thirsty body, and the
     * thirst system owns that ladder from drive to death. Clamped at zero: a distended or
     * over-filled vascular space has not lost anything.
     */
    public static double missingLitres(double vascularVolume) {
        return Math.max(0.0, BodyVolumes.VASCULAR_SETPOINT - vascularVolume);
    }

    /**
     * The class this loss puts the body in.
     *
     * <p>Class I is its own stage rather than a null: "compensated" is a clinical state with
     * consequences (the body is using reserves it will need later), and naming it keeps the
     * ladder readable at the call site.
     *
     * <p><b>Read the constants as the band you EXIT, not the band you enter.</b> The ATLS
     * cards write Class II as 15–30% lost, Class III as 30–40%, Class IV past 40% — so each
     * constant marks the cliff that ENDS the class it is named after:
     * <ul>
     *   <li>{@code CLASS_I_FRACTION} (15%) crossed → Class II
     *   <li>{@code CLASS_II_FRACTION} (30%) crossed → Class III
     *   <li>{@code CLASS_III_FRACTION} (40%) crossed → Class IV — the critical, most
     *       severe class, priced at the highest spend
     * </ul>
     */
    public static Stage stageFor(double missingBlood) {
        double fraction = Math.max(0.0, missingBlood) / BLOOD_VOLUME_LITRES;
        if (fraction >= CLASS_III_FRACTION) {
            return Stage.CLASS_IV;
        }
        if (fraction >= CLASS_II_FRACTION) {
            return Stage.CLASS_III;
        }
        if (fraction >= CLASS_I_FRACTION) {
            return Stage.CLASS_II;
        }
        return Stage.COMPENSATED;
    }

    /**
     * The class, from the vascular fill itself. Convenience over
     * {@link #missingLitres} plus {@link #stageFor}, named so the call site says what pool
     * feeds it — the vascular compartment, not total body water.
     */
    public static Stage stageForVascular(double vascularVolume) {
        return stageFor(missingLitres(vascularVolume));
    }

    /**
     * Whether this class costs the body anything, tick by tick.
     *
     * <p>Class I is free: the body compensates, and a player who is being compensated for
     * should feel exactly as able to run for the bandage as they did before the wound.
     * Everything above it spends health.
     */
    public static boolean isDebilitating(Stage stage) {
        return stage != Stage.COMPENSATED;
    }

    /**
     * The rate this class spends the body, in HP per second.
     *
     * <p>The ladder is a step function rather than a curve, because the classes are thresholds
     * on <em>volume lost</em> and the damage is the consequence of the class — a body in Class
     * III does not spend a little more than one in Class II, it is in a different clinical
     * state. The absolute rates are the config's job; this method is only the shape, taking
     * them as arguments so it stays pure.
     *
     * <p>Class I returns 0.0: the body compensates, so a wound that has not yet crossed the
     * threshold costs nothing and the player has time to stop it.
     */
    public static double damagePerSecond(Stage stage,
                                         double classII,
                                         double classIII,
                                         double classIV) {
        return switch (stage) {
            case COMPENSATED -> 0.0;
            case CLASS_II -> classII;
            case CLASS_III -> classIII;
            case CLASS_IV -> classIV;
        };
    }
}
