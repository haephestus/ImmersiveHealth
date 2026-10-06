package com.haephestus.immersiveHealth.damage;

import java.util.Optional;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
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
 * Instead it works out where the attack physically connected: for a melee attacker, where
 * their line of sight crosses the victim's box; for a projectile, where the projectile is;
 * for a fall, a leg. That point is then mapped to a region by proportion. For a player
 * standing still and being attacked from where the attacker is looking, this picks the
 * right limb. It is wrong when someone is attacking something they are not looking at,
 * which is acceptable.
 */
public final class HitLocationResolver {

    /** Above this fraction of body height is the head. ~1.47/1.8 on a standing player. */
    private static final double HEAD_FROM = 0.82;

    /** Below this fraction is a limb; between is the chest. */
    private static final double CHEST_FROM = 0.45;

    private HitLocationResolver() {}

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
     *       the latter is where the hit physically landed.
     *   <li><b>Falls</b> have no entity at all and must be measured from the ground, so
     *       they take the explicit leg route below.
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
        // someone's face, say). Use that rather than giving up on positioning.
        Entity causing = source.getEntity();
        if (causing != null) {
            return fromEntity(victim, causing);
        }

        return BodyRegion.CHEST;
    }

    /**
     * Where a given attacker or projectile actually connected.
     *
     * <p><b>The melee case is a ray, and it has to be.</b> The obvious shortcut — take the
     * attacker's eye position and map its height onto the victim's box — is wrong in a way
     * that is not subtle: two players standing on the same ground have eyes at ~1.62,
     * which is 0.9 of the victim's 1.8 height, so every sword fight in the game lands on
     * the head. Clamping the ray to the box would fix the arithmetic and still be a lie,
     * because the height of the strike has nothing to do with the height of the attacker.
     *
     * <p>So it shoots the attacker's actual line of sight at the victim's box and uses
     * where it lands. That is the same question the client answers when it renders the
     * hit, and it makes a head hit mean "they aimed at your head".
     *
     * <p>Projectiles skip the ray: the projectile <em>is</em> the contact point, it is
     * already at the victim, and it has no meaningful forward direction at impact.
     */
    private static BodyRegion fromEntity(LivingEntity victim, Entity source) {
        AABB box = victim.getBoundingBox();

        if (source instanceof Projectile projectile) {
            return fromPoint(box, projectile.position());
        }

        if (source instanceof LivingEntity living) {
            Vec3 eye = living.getEyePosition();
            return box.clip(eye, living.getLookAngle())
                    .map(point -> fromPoint(box, point))
                    // Looking somewhere else entirely. Unmeasurable, so it takes the same
                    // answer as every other unmeasurable hit rather than a lucky one.
                    .orElse(BodyRegion.CHEST);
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
}
