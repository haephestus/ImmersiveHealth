package com.haephestus.immersiveHealth.sim;

/**
 * The outgoing half of the combat model: how a body's own muscle changes the hit it lands.
 *
 * <p><b>Pure.</b> No {@code Player}, no Minecraft types, no config reads — the strength, the
 * config-supplied bonus and the exhaustion penalty all arrive as arguments. Same contract as
 * {@link Kinesis} and {@link Bleeding}, for the same reason: the arithmetic unit-tests in
 * milliseconds and {@code CombatEvents} is left as plumbing.
 *
 * <p><b>Why this exists at all.</b> {@code CombatEvents} only ever <em>reduced</em> damage — an
 * exhausted body hit softer, and that was the entire coupling. Musculature was trained by landed
 * hits and never read back, so a player who had spent game-days fighting swung for exactly the
 * same damage as one who had never raised a fist; {@code Musculature#meleeStrength} had no callers
 * at all. The design ([[features/physical-development]], [[features/energy-and-fatigue]]) says
 * musculature feeds <em>both</em> stamina-drain efficiency and melee attack damage. This class is
 * the second half, and it is what makes the combat coupling bidirectional: training now pays out
 * where it was earned.
 *
 * <h2>Shape of the curve</h2>
 * Damage is <b>baseline at zero strength</b> and rises linearly to {@code 1 + bonus} at full
 * strength. Baseline is deliberately unchanged rather than "untrained is penalised": an untrained
 * body is the vanilla-damage reference the rest of the balance is read against, and a penalised
 * start makes every early fight feel broken before any training could fix it. Training is a
 * reward, never a debt.
 *
 * <p>The exhaustion penalty composes multiplicatively and unchanged — a strong exhausted body
 * still swings at half. Strength does not rescue an empty tank; it only raises what the tank
 * buys.
 */
public final class CombatForce {

    private CombatForce() {}

    /**
     * Outgoing melee damage multiplier from arm strength alone.
     *
     * @param armStrength   0 (untrained) to 1 (fully trained); clamps outside that range
     * @param strengthBonus fraction added at full strength (0.5 = +50%); negatives read as 0
     * @return 1.0 at zero strength, {@code 1 + strengthBonus} at full
     */
    public static float meleeMultiplier(double armStrength, double strengthBonus) {
        return (float) (1.0 + clamp01(armStrength) * Math.max(0.0, strengthBonus));
    }

    /**
     * The damage a body actually lands: strength scaling, then the exhaustion penalty.
     *
     * <p>Both factors are multiplicative and therefore order-independent. The exhaustion case is
     * spelled out rather than left to the caller precisely because it is the easy one to
     * double-apply — this method is the single copy of the rule, the same discipline
     * {@link Kinesis#spend} enforces for the drain.
     *
     * @param base                the hit's damage before this body's own development is read
     * @param armStrength         0..1, clamped
     * @param strengthBonus       fraction added at full strength
     * @param exhausted           true when the body is running on no stamina
     * @param exhaustedMultiplier the penalty applied when {@code exhausted} (e.g. 0.5)
     * @return the damage to write back; never negative
     */
    public static float meleeDamage(float base, double armStrength, double strengthBonus,
                                    boolean exhausted, float exhaustedMultiplier) {
        float damage = Math.max(0f, base) * meleeMultiplier(armStrength, strengthBonus);
        if (exhausted) {
            damage *= Math.max(0f, exhaustedMultiplier);
        }
        return damage;
    }

    private static double clamp01(double v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }
}
