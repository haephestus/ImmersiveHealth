package com.haephestus.immersiveHealth.capabilities;

import java.util.EnumSet;
import java.util.Set;

/**
 * The vocabulary of ways a body region can be hurt.
 *
 * <p>This is the data-side half of the damage-routing work: it names the outcomes a
 * damage source can produce. Which <em>outcome</em> a given damage source produces is
 * decided by {@code damage.DamageSourceClassifier}, and what that outcome does to the
 * region by {@code sim.BodyDamage}. This enum is only the vocabulary they both speak.
 */
public enum WoundType {

    /** Clean-edged separation. Sword, axe, hoe. Bleeds freely and visibly. */
    CUT,

    /** Penetrating stab with a small entry wound and a dirty track inside. Pickaxe, spear, arrow. */
    PUNCTURE,

    /** Crushing / contusion. Shovel, hammer, generic block hit. Low external bleed, real internal bleed. */
    BLUNT,

    /** Thermal or chemical tissue destruction. Fire, lava, potions. */
    BURN,

    /** Ligament/tendon damage from awkward force rather than a direct hit. Falls. Heals slowly. */
    SPRAIN,

    /**
     * Bleeding with no external wound to see. This is a MODIFIER on the region, not
     * a standalone wound: something internal is bleeding and the only evidence is
     * the deterioration of symptoms.
     */
    INTERNAL,

    /**
     * Cold damage that has accumulated past the point of rewarming. Freezing does not
     * wound you on contact — it stacks, and once the tissue has been frozen long enough
     * it is damaged for good. See {@code sim.BodyDamage}'s exposure accumulator.
     */
    FROSTBITE,

    /**
     * Damage to the nervous system rather than to flesh: a strike that cooks the nerves
     * as well as the skin. Recorded here as a wound because it is a lasting regional
     * injury that a hospital has to treat.
     *
     * <p>What it <em>does</em> to the player — reduced strength, slowed movement, a
     * lowered ceiling on attribute growth — is the neurology feature's job, not the
     * damage pipeline's. This pipeline only decides that it happened and how hard.
     */
    NEUROLOGICAL,

    /**
     * Explicitly no wound. Drowning, starvation, the void — damage that costs health and
     * leaves nothing behind, and that is a deliberate answer rather than a gap in the
     * classifier. Configurable per damage type so a mod author can say "this hurts, but
     * does not maim".
     *
     * <p>Not a member of {@code sim.DamageProfile}'s wound vocabulary by accident: it is
     * here because it has to be expressible in a config file, where the only legal values
     * are enum names.
     */
    NONE;

    /** Wounds that visibly and immediately lose blood. */
    public boolean isExternalBleeder() {
        return this == CUT || this == PUNCTURE;
    }

    /** Wounds that cause bleeding (external or internal). */
    public boolean isBleedingType() {
        return this == CUT || this == PUNCTURE || this == BLUNT || this == INTERNAL;
    }

    /**
     * Reverse lookup by name, for config and NBT. Case-sensitive on purpose — these are
     * enum identifiers, and silently accepting "cut" for CUT hides typos in a config
     * file that would otherwise be a loud no-op.
     *
     * @return the matching type, or null if the name is not one
     */
    public static WoundType byName(String name) {
        for (WoundType type : values()) {
            if (type.name().equals(name)) return type;
        }
        return null;
    }
}
