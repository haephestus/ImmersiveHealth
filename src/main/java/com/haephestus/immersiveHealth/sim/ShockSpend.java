package com.haephestus.immersiveHealth.sim;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Injury;

/**
 * Where the haemorrhage ladder's charge lands. Pure: no events, no entities, no config reads.
 *
 * <p><b>Why the charge no longer goes straight to the chest and head.</b> The ladder exists to
 * kill a body that has lost the blood, and the vital pools are the authority on that
 * ({@link Injury#isDead()}). But draining the chest and skull for a bleed that started in a leg
 * means the player bleeds a leg and dies of their head — the HP goes nowhere near the wound.
 * The charge therefore goes where the bleeding is: each region pays in proportion to its
 * <em>effective</em> bleed ({@link WoundCare#effectiveBleed} with the internal-bleeding switch),
 * exactly the same figure the drain reads, so the bleed and its price stay the same fact.
 *
 * <p><b>What happens to the rate the classes advertise.</b> Exactly the configured HP/s leaves
 * the body per tick, no more. The previous wiring applied the full per-tick charge to <em>both</em>
 * the chest and the head — twice the HP/s every {@code hemorrhageClass*damagePerSecond} knob
 * documents. This distributes {@code charge} once; that is a nerf to the shipped numbers, and it
 * is recorded here, and in D-083, so it is not discovered as a drift.
 *
 * <p><b>Death still works, and the chain is short.</b> A region with no flesh left absorbs
 * nothing of its share; the shortfall cascades to the chest, then the head. So a limb-only
 * bleed empties the limb, and once the limb cannot pay, the heart picks up the bill — the
 * kill path survives untouched. The ceiling on what even an intact body can absorb is the sum
 * of the vital pools, as before.
 *
 * <p><b>Nothing currently bleeding, deficit not yet repaid</b> (the resuscitate-then-wait case D-079
 * preserves): the chest pays first, then the head, same cascade — at the configured rate, never
 * above it.
 */
public final class ShockSpend {

    /** Regions the charge spills into, in order — the artery first, then the brain. */
    private static final BodyRegion[] VITAL_SPILL = {
            BodyRegion.CHEST, BodyRegion.HEAD
    };

    private ShockSpend() {}

    /**
     * Charges {@code charge} HP for this tick, distributed across the bleeding regions in
     * proportion to their effective bleed. Whatever they cannot absorb cascades to the chest
     * and then the head — and if nothing is bleeding at all, the chest and then the head pay
     * the whole charge instead.
     *
     * <p>Damage goes through {@code BodyDamage#apply} with {@code DamageProfile.NONE}, so a
     * region reaching zero fractures by the ordinary rule and wounds are not invented — the
     * ladder spends, it does not maim.
     *
     * @return the HP actually spent — {@code charge}, minus whatever the body had no flesh left
     *         to pay at all
     */
    public static float charge(Injury injury, float charge, boolean internalBleeding) {
        if (charge <= 0f) return 0f;

        // The allocator reads the same effective-bleed figure the drain reads, so a region
        // silenced by its dressing (or by the internal-bleeding switch) is not charged for
        // volume it is not losing — while the open wound on another region still pays for it.
        float[] bleedByRegion = new float[BodyRegion.values().length];
        double total = 0.0;
        for (BodyRegion region : BodyRegion.values()) {
            float bleed = WoundCare.effectiveBleed(injury.get(region), internalBleeding);
            bleedByRegion[region.ordinal()] = bleed;
            total += bleed;
        }

        float spent = 0f;
        if (total > 0.0) {
            for (BodyRegion region : BodyRegion.values()) {
                float bleed = bleedByRegion[region.ordinal()];
                if (bleed <= 0f) continue;
                float share = (float) (charge * bleed / total);
                spent += applyUpToCapacity(injury, region, share);
            }
        }

        // Whatever the bleeding regions could not take — or all of it, when nothing is
        // bleeding and the deficit is just waiting to be repaid — spills to the organs.
        float remaining = charge - spent;
        for (BodyRegion region : VITAL_SPILL) {
            if (remaining <= 0f) break;
            float before = spent;
            spent += applyUpToCapacity(injury, region, remaining);
            remaining -= spent - before;
        }
        return spent;
    }

    /** Applies as much of {@code share} as the region's flesh pool holds; returns HP lost. */
    private static float applyUpToCapacity(Injury injury, BodyRegion region, float share) {
        float before = injury.get(region).getHealth();
        BodyDamage.apply(injury, region, share, DamageProfile.NONE);
        return Math.max(0f, before - injury.get(region).getHealth());
    }
}
