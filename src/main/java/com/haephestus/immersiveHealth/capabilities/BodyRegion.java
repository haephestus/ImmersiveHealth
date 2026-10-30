package com.haephestus.immersiveHealth.capabilities;

/**
 * The six regions of the body that carry independent health.
 *
 * <p>Deliberately SIX, not eight. First Aid splits feet out as their own pools;
 * this mod does not. A sprained ankle is a {@link WoundType#SPRAIN} wound located
 * inside a leg, not a separate reserve of hit points. Splitting feet out would
 * halve the resolution at which a leg can be modelled for no gameplay gain.
 *
 * <p>HEALTH SHARES. Two pools per region, and they answer different questions (D-081):
 * <b>flesh</b> — soft tissue, what bleeds, what a vital region dies from — and <b>bone</b>,
 * the skeletal pool that only impact and load touch, whose zero is a fracture. The flesh
 * pools no longer sum to 20: they are sized for the clinical model (a chest is a big
 * vascular space, a head is not), and {@code events.BodyMirror} writes the vanilla bar
 * proportionally instead of literally. The bar is a readout, not a partition.
 * <pre>
 *                flesh      bone
 *   HEAD          10 HP      6     vital — flesh 0 is death; bone 0 is a skull fracture
 *   CHEST         15 HP      8     vital — flesh 0 is death; bone 0 is broken ribs
 *   LEFT_ARM       8 HP      6
 *   RIGHT_ARM      8 HP      6
 *   LEFT_LEG       8 HP      6
 *   RIGHT_LEG      8 HP      6
 *   --------------------------------
 *   flesh total   57 HP   bone 38
 * </pre>
 *
 * <p>The old 4/6/2.5×4 partition (summing to exactly vanilla's 20) is why a zombie hit
 * one-shot a limb into a fracture and two chest hits killed: one small pool was doing two
 * jobs. It does not do that any more.
 *
 * <p>VITALITY. Only {@link #HEAD} and {@link #CHEST} are lethal at zero <em>flesh</em>.
 * A limb at zero flesh is maimed — it contributes nothing to the aggregate and bleeds
 * hard, but the bone is its own question. A limb at zero <em>bone</em> is a fracture,
 * wherever it happens.
 *
 * <p>Hit location, damage typing and the aggregate write-back are the
 * regional-damage-pipeline feature. This enum is the data model only.
 */
public enum BodyRegion {

    HEAD(10.0f, 6.0f, true),
    CHEST(15.0f, 8.0f, true),
    LEFT_ARM(8.0f, 6.0f, false),
    RIGHT_ARM(8.0f, 6.0f, false),
    LEFT_LEG(8.0f, 6.0f, false),
    RIGHT_LEG(8.0f, 6.0f, false);

    /** HP converted to hearts, for HUD and tooltip display. Minecraft: 1 heart = 2 HP. */
    public static final float HP_PER_HEART = 2.0f;

    private final float defaultMaxHealth;
    private final float defaultBoneMaxHealth;
    private final boolean vital;

    BodyRegion(float defaultMaxHealth, float defaultBoneMaxHealth, boolean vital) {
        this.defaultMaxHealth = defaultMaxHealth;
        this.defaultBoneMaxHealth = defaultBoneMaxHealth;
        this.vital = vital;
    }

    /** A new player's starting (and full) flesh health for this region. */
    public float getDefaultMaxHealth() {
        return defaultMaxHealth;
    }

    /** A new player's starting (and intact) skeletal integrity for this region. */
    public float getDefaultBoneMaxHealth() {
        return defaultBoneMaxHealth;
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
