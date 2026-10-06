package com.haephestus.immersiveHealth.capabilities;

/**
 * The six regions of the body that carry independent health.
 *
 * <p>Deliberately SIX, not eight. First Aid splits feet out as their own pools;
 * this mod does not. A sprained ankle is a {@link WoundType#SPRAIN} wound located
 * inside a leg, not a separate reserve of hit points. Splitting feet out would
 * halve the resolution at which a leg can be modelled for no gameplay gain.
 *
 * <p>HEALTH SHARES. The six regions partition a full 20 HP of vanilla health:
 * <pre>
 *   HEAD        10 HP  (5 hearts)   vital
 *   CHEST       10 HP  (5 hearts)   vital
 *   LEFT_ARM     5 HP (2.5 hearts)
 *   RIGHT_ARM    5 HP (2.5 hearts)
 *   LEFT_LEG     5 HP (2.5 hearts)
 *   RIGHT_LEG    5 HP (2.5 hearts)
 *   --------------------------------
 *              20 HP  (10 hearts)   = a vanilla player's full health
 * </pre>
 *
 * <p>VITALITY. Only {@link #HEAD} and {@link #CHEST} are lethal at zero. A limb at
 * zero is a fracture: it contributes 0 to the aggregate, so the vanilla health bar
 * caps at 17.5, and the player loses the use of that limb — but keeps living.
 *
 * <p>Hit location, damage typing and the aggregate write-back are the
 * regional-damage-pipeline feature. This enum is the data model only.
 */
public enum BodyRegion {

    HEAD(4.0f, true),
    CHEST(6.0f, true),
    LEFT_ARM(2.5f, false),
    RIGHT_ARM(2.5f, false),
    LEFT_LEG(2.5f, false),
    RIGHT_LEG(2.5f, false);

    /** HP converted to hearts, for HUD and tooltip display. Minecraft: 1 heart = 2 HP. */
    public static final float HP_PER_HEART = 2.0f;

    private final float defaultMaxHealth;
    private final boolean vital;

    BodyRegion(float defaultMaxHealth, boolean vital) {
        this.defaultMaxHealth = defaultMaxHealth;
        this.vital = vital;
    }

    /** A new player's starting (and full) health for this region. */
    public float getDefaultMaxHealth() {
        return defaultMaxHealth;
    }

    /** True if this region reaching 0 HP kills the player. */
    public boolean isVital() {
        return vital;
    }

    public float defaultMaxHealthInHearts() {
        return defaultMaxHealth / HP_PER_HEART;
    }

    public float toHearts(float hp) {
        return hp / HP_PER_HEART;
    }

    public static BodyRegion byName(String name) {
        for (BodyRegion region : values()) {
            if (region.name().equals(name)) return region;
        }
        return null;
    }
}
