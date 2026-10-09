package com.haephestus.immersiveHealth.physiology;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.haephestus.immersiveHealth.config.IHConfig;

import net.minecraft.world.entity.player.Player;

/**
 * Acute, FAST (seconds) oxygen debt — the one transient condition bucket that
 * deliberately did NOT fold into the central Fatigue capability.
 *
 * <p>Per D-049, fatigue is central and slow (minutes-to-a-day, persistent enough to
 * survive within a session and only cleared by rest/sleep); breathDebt is the
 * immediate winded state that makes sprinting and then stopping feel different from
 * a steady jog. It suppresses stamina REGEN; it never adds drain, so walking stays
 * the recovery gait.
 *
 * <p>Transient per-player state: cleared on logout, never persisted. 0..1, advanced
 * once per tick from KinesisEvents via {@link #tick(Player, double)} and spiked by
 * {@link #jumpPulse(Player)}.
 */
public final class ConditionTracker {

    /** Activity scalars fed to tick(). Relative, not physical units. */
    public static final double ACTIVITY_IDLE   = 0.0;
    public static final double ACTIVITY_WALK   = 0.15;
    public static final double ACTIVITY_SPRINT = 1.0;

    /** A jump is a one-off high-intensity pulse, not a sustained activity. Fraction of a full bucket. */
    private static final double JUMP_BREATH_PULSE = 0.10;

    private static final Map<UUID, double[]> STATE = new ConcurrentHashMap<>();
    // index: [0] = breathDebt

    private ConditionTracker() {}

    /**
     * Advance the breath debt for one tick.
     *
     * @param activity ACTIVITY_IDLE / ACTIVITY_WALK / ACTIVITY_SPRINT
     */
    public static void tick(Player player, double activity) {
        double[] s = STATE.computeIfAbsent(player.getUUID(), k -> new double[]{0.0});

        s[0] += activity * IHConfig.BREATH_GAIN.get();
        s[0] -= IHConfig.BREATH_RECOVER.get();
        s[0] = clamp01(s[0]);
    }

    /** One-off spike from a jump: high-intensity for a couple of ticks' worth. */
    public static void jumpPulse(Player player) {
        double[] s = STATE.computeIfAbsent(player.getUUID(), k -> new double[]{0.0});
        s[0] = clamp01(s[0] + JUMP_BREATH_PULSE);
    }

    public static double breathDebt(Player player) {
        double[] s = STATE.get(player.getUUID());
        return s == null ? 0.0 : s[0];
    }

    public static void clear(Player player) {
        STATE.remove(player.getUUID());
    }

    private static double clamp01(double v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }
}