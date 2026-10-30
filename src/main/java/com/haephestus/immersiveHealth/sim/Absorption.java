package com.haephestus.immersiveHealth.sim;

import org.jetbrains.annotations.Nullable;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.Musculature;

/**
 * Absorption: the reward for training a region, and the one place impact is soaked up before it
 * becomes injury (D-010).
 *
 * <p><b>Pure.</b> No {@code Player}, no Minecraft types, no config reads — the capacity's shape,
 * the cap and the regen rate all arrive as arguments. The pool itself lives on
 * {@link Injury.RegionState} because it is state that must survive a save; everything <em>about</em>
 * it is computed here.
 *
 * <h2>Why capacity is derived and the pool is stored</h2>
 * The ceiling is a function of the region's musculature and is therefore recomputed at the point
 * of use: a body that has lost conditioning should lose the ceiling with it, without a migration or
 * a stale number persisted from when it was fit. What cannot be derived is how much of that ceiling
 * has already been spent, so the spent part is the stored float.
 *
 * <h2>The three rules, and where each one lives</h2>
 * <ul>
 *   <li><b>Capacity is base + per-unit &times; toughness, clamped to a hard cap.</b> The cap is
 *       independent of the per-unit rate on purpose: raising the rate must not be able to push a
 *       limb past the ceiling. "Crazy levels of absorption are a no go" is the premise of the whole
 *       mod, and a ceiling that a config knob can lift is not a ceiling. The number is the guard;
 *       the shape is {@link #capacity}.</li>
 *   <li><b>It is spent before health.</b> {@link #absorb} is called by the damage pipeline ahead of
 *       {@link BodyDamage}. Deliberately NOT inside {@code BodyDamage} itself: that class is also
 *       the path for tourniquet necrosis and starvation, and no amount of muscle soaks up your own
 *       tissue dying for want of blood or food.</li>
 *   <li><b>It comes back slowly.</b> {@link #tick} is a per-tick trickle toward capacity, not a
 *       post-fight refill — an arm that has spent its toughness is soft for minutes, which is what
 *       makes absorbing a hit a decision rather than a permanent buff.</li>
 * </ul>
 *
 * <h2>Open: does an absorbed hit still bruise?</h2>
 * D-010 records this as unresolved and this class does not decide it — absorption here is silent.
 * The measurements a contusion would need are all on the table (how much was absorbed, by which
 * region), so it stays a caller's choice rather than something baked into the pool.
 */
public final class Absorption {

    /** Ticks in a second, for the per-second regen knob. */
    public static final int TICKS_PER_SECOND = 20;

    private Absorption() {}

    /**
     * The muscle group whose development toughens this region, or {@code null} where no group does.
     *
     * <p>Arms read ARMS, legs read LEGS, the torso reads CHEST. <b>HEAD reads nothing, and that is
     * deliberate:</b> there is no muscle group for the skull, and inventing one — or quietly
     * pointing the head at CORE, which is trunk stability — would be a fabrication the rest of the
     * sim would then have to honour. A head takes what it takes. CORE likewise reads nothing today;
     * it stays the reserved group the spec describes rather than being spent on a region it does
     * not describe.
     */
    @Nullable
    public static Musculature.Group groupFor(BodyRegion region) {
        return switch (region) {
            case CHEST -> Musculature.Group.CHEST;
            case LEFT_ARM, RIGHT_ARM -> Musculature.Group.ARMS;
            case LEFT_LEG, RIGHT_LEG -> Musculature.Group.LEGS;
            case HEAD -> null;
        };
    }

    /**
     * A region's absorption ceiling: {@code base + perUnit &times; toughness}, clamped to
     * {@code cap} and never negative.
     *
     * @param base            capacity for a body that has trained nothing (0 = no baseline soak)
     * @param toughness       0..1, the region's own group development ({@code 0} for HEAD)
     * @param perUnit         capacity added at full toughness
     * @param cap             the hard ceiling; the point of the exercise
     */
    public static float capacity(float base, double toughness, float perUnit, float cap) {
        float ceiling = Math.max(0f, cap);
        double raw = Math.max(0f, base) + Math.max(0f, perUnit) * clamp01(toughness);
        return (float) Math.min(ceiling, raw);
    }

    /**
     * Spend the region's pool against an incoming hit.
     *
     * <p>Returns how much of the hit was soaked, so the caller can pass the remainder on to
     * {@link BodyDamage} — what is absorbed is <em>not</em> damage, it does not touch region health,
     * and it is not silently redistributed. The pool is clamped at zero rather than the hit being
     * clamped at the pool: a spent limb takes the full remainder, which is what makes the ceiling
     * matter.
     *
     * @return the amount absorbed, 0..amount
     */
    public static float absorb(Injury.RegionState state, float amount) {
        if (amount <= 0f) return 0f;
        float available = state.getAbsorption();
        float absorbed = Math.min(amount, available);
        if (absorbed <= 0f) return 0f;
        state.setAbsorption(available - absorbed);
        return absorbed;
    }

    /**
     * One tick of recovery: the pool creeps toward capacity and is clamped to it.
     *
     * <p><b>The clamp matters as much as the refill.</b> Capacity is derived, so it falls when
     * conditioning decays; without clamping here, a body that lost its fitness would keep banking
     * against a ceiling it no longer has, and the pool would be larger than the body could justify.
     * Recovery is never gated on anything (no food, no rest, no wound) — this is tissue resilience
     * returning, not a resource being spent, and the mod's "recovery is additive, never gated" rule
     * applies to it like everything else.
     *
     * @param capacity        the derived ceiling for the region right now
     * @param regenPerSecond  pool restored per second; values &le; 0 hold the pool at capacity only
     */
    public static void tick(Injury.RegionState state, float capacity, float regenPerSecond) {
        float ceiling = Math.max(0f, capacity);
        float pool = Math.min(state.getAbsorption(), ceiling);
        float gain = Math.max(0f, regenPerSecond) / TICKS_PER_SECOND;
        state.setAbsorption(Math.min(ceiling, pool + gain));
    }

    private static double clamp01(double v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }
}
