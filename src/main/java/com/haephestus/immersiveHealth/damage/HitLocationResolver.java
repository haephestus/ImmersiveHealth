package com.haephestus.immersiveHealth.damage;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Works out <em>which</em> {@link BodyRegion} a hit landed on.
 *
 * <p>Lives in the adapter layer, not {@code sim}, because it reaches into entities and
 * bounding boxes. The sim asks "which region?", this answers, and the sim never learns
 * what a projectile is.
 *
 * <p><b>Approximation, stated plainly.</b> This is not a per-vertex hit test against the
 * player model — that would need the animation pose, which is not available to a server.
 * And the two melee cases do not share one rule, because one of them knows where it meant
 * to hit and the other does not:
 *
 * <ul>
 *   <li><b>A player swing is aim.</b> The ray is the swing's crosshair, so it resolves
 *       where the attacker put it and the exact rules apply ({@link #fromEntity}: a ray
 *       into the victim's box, and "they aimed at your head" stays a real possibility).</li>
 *   <li><b>A mob swing is not aim.</b> A taller mob walking toward you points its eyes
 *       at your head as a camera behaviour, not a choice — LookControl aims at the
 *       target to walk and fight, and the geometry of "eye above victim, looking down"
 *       makes the entry ray graze the crown band almost every time. That is why mob
 *       melee is a weighted {@link #bandFor(double)} pick rather than a ray at all.</li>
 *   <li><b>A projectile is a landing point.</b> The dark marker is the region.</li>
 *   <li><b>Anything else</b> reads from the entity's own position.</li>
 * </ul>
 *
 * <p>Layers of clamp-down form a hierarchy. There is no {@code default: CHEST} meat
 * floor replacing melee resolution: the old version's {@code orElse} fallback bled
 * through the mob case too, routing nearly every zombie swipe into the chest vital
 * share (see fromEntity's history for how), and a hit with a known entity owes an
 * honest answer, not a default.
 */
public final class HitLocationResolver {

    /** Above this fraction of body height is the head. ~1.47/1.8 on a standing player. */
    private static final double HEAD_FROM = 0.82;

    /** Below this fraction is a limb; between is the chest. */
    private static final double CHEST_FROM = 0.45;

    /**
     * Length of the player-aim ray, in blocks. The region answer is the ray's <em>entry
     * face</em> into the victim's box; extra length past the box does not move that
     * answer. Anything reaching past every plausible follow-through is enough, and 64
     * comfortably is — long enough that the old bug here (a unit direction passed where
     * the {@code clip} overload wanted an endpoint, collapsing the ray to a one-block
     * stub) can never re-enter carelessly.
     */
    private static final double AIM_RAY_LENGTH = 64.0;

    HitLocationResolver() {}

    /**
     * Resolve the region a hit belongs to.
     *
     * <p>Takes the whole {@link DamageSource} rather than a bare entity, because two
     * damage types have to be routed on the source itself and cannot be answered by
     * looking at positions:
     * <ul>
     *   <li><b>Projectiles</b> must be measured from the projectile, not the shooter.
     *       {@code DamageSource#getEntity} returns the <em>causing</em> entity — the
     *       player who fired — while {@code getDirectEntity} is the arrow in flight. Only
     *       the latter is where the hit physically landed.</li>
     *   <li><b>Falls</b> have no entity at all and must be measured from the ground, so
     *       they take the explicit leg route below.</li>
     * </ul>
     *
     * @param source the damage being applied; never null
     */
    public static BodyRegion resolve(LivingEntity victim, DamageSource source) {
        if (source.is(DamageTypeTags.IS_FALL)) {
            // You land on your legs. No attacker, no eye position, no ambiguity.
            return victim.getId() % 2 == 0 ? BodyRegion.LEFT_LEG : BodyRegion.RIGHT_LEG;
        }

        // getDirectEntity first, deliberately. It is the entity the hit physically
        // travelled from; getEntity is whoever is ultimately to blame for it. Those are the
        // same entity for a sword and different entities for every arrow ever fired,
        // which is exactly the distinction this method exists to make.
        Entity direct = source.getDirectEntity();
        if (direct != null) {
            return fromEntity(victim, direct);
        }

        // No direct entity: the source only names a causing entity (a bed exploding in
        // someone's face, say). Use that rather than giving up on positioning. A null
        // causing entity is systemic damage — starve, generic, out-of-world — and reads
        // on the torso for the same reason it reads anywhere: no body surface was struck.
        return fromEntity(victim, source.getEntity());
    }

    /**
     * Where a given attacker or projectile actually connected.
     *
     * <p><b>Why the player case is a ray, and why it has to be a real ray.</b> The obvious
     * shortcut — take the attacker's eye position and map its height onto the victim's box —
     * is wrong in a way that is not subtle: two players standing on the same ground have
     * eyes at ~1.62, which is 0.9 of the victim's 1.8 height, so every sword fight in the
     * game lands on the head. So the ray is the swing's own line instead: <b>the attacker's
     * eye, along the attack's look direction, far enough to enter the victim's box</b>. That
     * is what {@code clip}'s two arguments mean (from, to — a segment), which is also how
     * the historical one-block stub bug arose: a unit direction passed where an endpoint
     * was wanted. The entry point the ray takes into the box is the same question the
     * attacking client answers when it renders the hit, and it makes a head hit mean
     * "they aimed at your head".
     *
     * <p><b>Why the non-player case is not a ray at all.</b> Every mob path above the
     * player is subject to LookControl: mobs look at their target to walk and fight, a
     * taller mob therefore looks <em>down</em> at whatever it attacks, and a downward ray
     * from 1.94 enters the victim's box at its crown band unconditionally. Keeping aim
     * semantics for mobs would head-lock them; removing the positional ray entirely is
     * what {@link #bandFor(double)} is for.
     */
    private static BodyRegion fromEntity(LivingEntity victim, Entity source) {
        AABB box = victim.getBoundingBox();

        if (source == null) {
            // Systemic damage — starve, generic, out-of-world: there is no attacker to
            // read a body surface from, so it reads on the torso. Not a melee fallback;
            // every case with an entity is answered by its own branch above.
            return BodyRegion.CHEST;
        }

        if (source instanceof Projectile projectile) {
            return fromPoint(box, projectile.position());
        }

        if (source instanceof Player shooter) {
            Vec3 eye = shooter.getEyePosition();
            Vec3 end = eye.add(shooter.getLookAngle().scale(AIM_RAY_LENGTH));
            return box.clip(eye, end)
                    .map(point -> fromPoint(box, point))
                    // Looking somewhere else entirely — the swing has no registerable
                    // point of contact anyway. Same answer as every other unmeasurable
                    // hit, rather than a lucky one.
                    .orElse(BodyRegion.CHEST);
        }

        if (source instanceof LivingEntity) {
            // Mob: a mindless band pick, not a ray (see the class comment for why look
            // rays head-lock).
            return bandFor(victim.getRandom().nextDouble());
        }

        return fromPoint(box, source.position());
    }

    /**
     * Map a world point onto a region using the victim's box proportions.
     *
     * <p>Y decides head / chest / limb. Within a limb, whichever axis the hit is nearer
     * to decides arm from leg — you hit the side of someone, you hit their arm; you hit
     * them front or back below the waist, you hit their leg. The remaining axis picks
     * left from right.
     */
    public static BodyRegion fromPoint(AABB box, Vec3 point) {
        double height = box.getYsize();
        double relY = height <= 0 ? 0.0 : (point.y - box.minY) / height;

        if (relY >= HEAD_FROM) return BodyRegion.HEAD;
        if (relY >= CHEST_FROM) return BodyRegion.CHEST;

        double width = box.getXsize();
        double depth = box.getZsize();
        double relX = width <= 0 ? 0.5 : (point.x - box.minX) / width;
        double relZ = depth <= 0 ? 0.5 : (point.z - box.minZ) / depth;

        // 0 at the centre line, 1 at the outer edge.
        double lateral = Math.abs(relX - 0.5) * 2.0;
        double foreAft = Math.abs(relZ - 0.5) * 2.0;

        boolean left = relX < 0.5;
        return foreAft > lateral
                ? (left ? BodyRegion.LEFT_LEG : BodyRegion.RIGHT_LEG)
                : (left ? BodyRegion.LEFT_ARM : BodyRegion.RIGHT_ARM);
    }

    // ---- the mob melee band ----

    /**
     * The regions a mob swipe may land on, in band order. {@link BodyRegion#CHEST} first
     * (largest band), then the arms, then the head, then the legs. Order carries meaning
     * only through the widths — {@link #bandFor(double)} walks the array once with the
     * running total — but keeping it listed largest-of-the-torso-first keeps the head
     * band visibly bounded so the "head hits stay rare" contract stays readable.
     */
    static final BodyRegion[] BAND_REGIONS = {
            BodyRegion.CHEST,
            BodyRegion.LEFT_ARM,
            BodyRegion.RIGHT_ARM,
            BodyRegion.HEAD,
            BodyRegion.LEFT_LEG,
            BodyRegion.RIGHT_LEG,
    };

    /**
     * Band widths, paired with {@link #BAND_REGIONS} by index and summing to one.
     *
     * <p>The clinical shape:<ul>
     *   <li><b>CHEST 0.55</b> — dominant: a swipe against an upright mass most plausibly
     *       opens the torso, and the chest is the sharpest vital read there is.</li>
     *   <li><b>ARMS 0.075 each</b> — cheaper than legs, whatever the swing passes through
     *       on the way in.</li>
     *   <li><b>HEAD 0.10</b> — a caught-up jaw swing happens, but <em>never dominates</em>:
     *       the head is 4 of the body's 20 HP (D-016), so no mob arithmetic should ever
     *       route mob melee onto it often enough to be the defining kill route.</li>
     *   <li><b>LEGS 0.10 each</b> — set deliberately equal to arms and legs so the band
     *       stays readable rather than carrying a thin mixed spread of mass.</li>
     * </ul>
     */
    static final double[] BAND_WIDTHS = { 0.55, 0.075, 0.075, 0.10, 0.10, 0.10 };

    /**
     * The region a random fraction {@code roll} in {@code [0,1)} reads on.
     *
     * <p>Pure: the roll is the caller's (a {@link LivingEntity#getRandom()} draw in live
     * code, a chosen constant under test), so the band arithmetic itself is JUnit-pinnable
     * without an entity. Out-of-range rolls are clamped — a {@code roll} of exactly 1.0
     * reads the final band rather than defecting to a failure state.
     *
     * <p>Cumulative semantics: each band owns {@code [before, before + width)}; a roll at
     * a band boundary reads the <em>later</em> band, so a roll of exactly 0.55 reads the
     * first arm band and an ε below it reads the chest.
     */
    public static BodyRegion bandFor(double roll) {
        double r = roll <= 0.0 ? 0.0 : Math.min(roll, 1.0);
        double acc = 0.0;
        for (int i = 0; i < BAND_REGIONS.length; i++) {
            acc += BAND_WIDTHS[i];
            if (r < acc) {
                return BAND_REGIONS[i];
            }
        }
        // The widths sum to one; reaching here means the roll was >= the total, so it
        // clamps onto the final band instead of returning null.
        return BAND_REGIONS[BAND_REGIONS.length - 1];
    }
}
