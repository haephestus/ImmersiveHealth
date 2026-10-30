package com.haephestus.immersiveHealth.damage;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import javax.annotation.Nullable;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.capabilities.WoundType;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.sim.DamageProfile;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;

/**
 * Turns a vanilla {@link DamageSource} into a {@link DamageProfile}.
 *
 * <p>The only place that knows a {@code SwordItem} exists, which is the whole reason it
 * is not in the sim layer.
 *
 * <p><b>Cascade, in priority order:</b>
 * <ol>
 *   <li><b>Config override</b> on damage message id — the escape hatch for any source
 *       the rungs below get wrong, and for modded weapons.
 *   <li><b>Attacking item class.</b> For weapons this is not just the best rung, it is
 *       the <em>only</em> one — see the note below.
 *   <li><b>Damage type tag</b> — environmental sources only.
 *   <li><b>Message id</b> — the coarse catch-all.
 *   <li>{@link DamageProfile#NONE} — unclassified damage costs health and leaves no
 *       wound, rather than inventing one.
 * </ol>
 *
 * <p><b>Why item class outranks the tag, and why the tag rung is smaller than expected.</b>
 * 1.20.1's {@code DamageTypeTags} contains fifteen tags and <em>none</em> of them
 * describe a weapon — there is no {@code IS_SWORD}, {@code IS_PICKAXE} or {@code IS_BLADE}
 * on this version. (Those arrive in 1.20.5.) The full set is {@code is_fire},
 * {@code is_projectile}, {@code is_explosion}, {@code is_fall}, {@code is_drowning},
 * {@code is_freezing}, {@code is_lightning}, and the seven {@code bypasses_*} tags. So a
 * damage tag physically cannot distinguish a sword from a shovel here, and any cascade
 * that leans on tags for weapon wounds is a cascade that silently does nothing. Item
 * class is the load-bearing rung; tags cover fire, freezing, lightning, falls, explosions
 * and drowning.
 *
 * <p>This is why modded weapons need the config override rather than a tag: a TACZ round
 * or a GSW blade will not be an instance of {@code SwordItem} and carries no useful
 * vanilla tag, so there is nothing in the game to detect it by except its id.
 */
public final class DamageSourceClassifier {

    /** What a lightning strike leaves behind, all at once. */
    private static final Set<WoundType> LIGHTNING_WOUNDS =
            EnumSet.of(WoundType.BURN, WoundType.NEUROLOGICAL);

    private DamageSourceClassifier() {}

    public static DamageProfile classify(DamageSource source, @Nullable Entity attacker) {
        // 1. Config override beats everything — that is what makes it an escape hatch.
        DamageProfile override = fromConfig(source);
        if (override != null) return override;

        // 2. A weapon in the attacker's hand. The only reliable weapon signal in 1.20.1.
        Item weapon = heldWeapon(attacker);
        if (weapon != null) {
            DamageProfile byClass = byItemClass(weapon);
            if (byClass != null) return byClass;
        }

        // 3. Damage type tags. Environmental sources only, per the note above.
        DamageProfile byTag = byDamageTag(source);
        if (byTag != null) return byTag;

        // 4. Message id, for anything the tags and item class both missed.
        DamageProfile byId = byMessageId(source);
        if (byId != null) return byId;

        // 5. Drowning, starvation, the void, potions: they cost health and leave nothing
        //    behind. Modelled properly by the nutrition and atmosphere features.
        return DamageProfile.NONE;
    }

    // ---- step 1: config ----

    @Nullable
    private static DamageProfile fromConfig(DamageSource source) {
        List<String> lines = IHConfig.DAMAGE_TYPE_WOUND_OVERRIDES.get();
        if (lines.isEmpty()) return null;

        for (String line : lines) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue; // no separator, or an empty id

            if (!line.substring(0, eq).trim().equals(source.getMsgId())) continue;

            WoundType wound = WoundType.byName(line.substring(eq + 1).trim());
            // A typo in a config file must not become a crash or a silent mis-class.
            if (wound == null) {
                warnOnce("bad override '" + line.trim() + "' - unknown wound type");
                return null;
            }
            return wound == WoundType.NONE
                    ? DamageProfile.NONE
                    : DamageProfile.of(wound, 1.0f, "config:" + source.getMsgId());
        }
        return null;
    }

    private static final java.util.Set<String> WARNED = new java.util.HashSet<>();

    private static void warnOnce(String message) {
        if (WARNED.add(message)) {
            ImmersiveHealth.LOGGER.warn("[damageRouting] {}", message);
        }
    }

    // ---- step 2: item class ----

    @Nullable
    private static DamageProfile byItemClass(Item item) {
        // Bone scales (D-081): how much of the hit's force reaches the skeleton. Edged
        // weapons separate tissue; the bone barely notices. Wedges (axes) and spikes
        // (picks) concentrate force and crack. Blunt instruments transmit everything.
        if (item instanceof SwordItem)   return wound(WoundType.CUT, 0.9f, 0.1f, "sword");
        if (item instanceof AxeItem)     return wound(WoundType.CUT, 1.0f, 0.35f, "axe");
        if (item instanceof HoeItem)     return wound(WoundType.CUT, 0.6f, 0.05f, "hoe");
        if (item instanceof ShearsItem)  return wound(WoundType.CUT, 0.5f, 0.0f, "shears");
        if (item instanceof PickaxeItem) return wound(WoundType.PUNCTURE, 0.7f, 0.2f, "pickaxe");
        if (item instanceof TridentItem) return wound(WoundType.PUNCTURE, 0.8f, 0.2f, "trident");
        if (item instanceof ShovelItem)  return wound(WoundType.BLUNT, 0.6f, 0.5f, "shovel");
        return null;
    }

    /** The item the attacker is actually swinging. */
    @Nullable
    private static Item heldWeapon(@Nullable Entity attacker) {
        if (!(attacker instanceof Player player)) return null;

        ItemStack main = player.getMainHandItem();
        if (!main.isEmpty()) return main.getItem();

        ItemStack off = player.getOffhandItem();
        return off.isEmpty() ? null : off.getItem();
    }

    // ---- step 3: damage type tags ----

    /**
     * Environmental damage, keyed on the vanilla 1.20.1 damage-type tags.
     *
     * <p><b>The ordering here is load-bearing and it was wrong once.</b> Freezing is
     * checked before the others because a freezing source is frequently also tagged as
     * something else, and it is the only tag on this version that needs to be evaluated
     * for what it does NOT wound. If {@code is_freezing} were allowed to fall through to
     * {@code is_projectile} or a message-id match, a cold arrow would puncture you
     * instead of freezing you.
     *
     * <p>Lightning produces two wounds on purpose. A bolt cooks the surface it crosses
     * and scrambles the nerves underneath in the same instant; picking one would be a
     * fiction the player notices the first time they get struck in the rain.
     */
    @Nullable
    private static DamageProfile byDamageTag(DamageSource source) {
        if (source.is(DamageTypeTags.IS_FREEZING)) {
            return DamageProfile.cold(1.0f, "is_freezing");
        }
        if (source.is(DamageTypeTags.IS_LIGHTNING)) {
            return DamageProfile.of(LIGHTNING_WOUNDS, 0.9f, 0.1f, "is_lightning");
        }
        if (source.is(DamageTypeTags.IS_FIRE)) return wound(WoundType.BURN, 0.8f, 0.0f, "is_fire");
        // A fall is the classic bone-breaker: heels, wrists, vertebrae. Flesh bruising
        // plus most of the force straight into the skeleton.
        if (source.is(DamageTypeTags.IS_FALL)) return wound(WoundType.SPRAIN, 0.5f, 0.7f, "is_fall");
        if (source.is(DamageTypeTags.IS_EXPLOSION)) return wound(WoundType.BLUNT, 0.8f, 0.9f, "is_explosion");
        if (source.is(DamageTypeTags.IS_DROWNING)) return DamageProfile.NONE;
        if (source.is(DamageTypeTags.IS_PROJECTILE)) return wound(WoundType.PUNCTURE, 0.6f, 0.15f, "is_projectile");
        return null;
    }

    // ---- step 4: message id ----

    @Nullable
    private static DamageProfile byMessageId(DamageSource source) {
        String id = source.getMsgId().toLowerCase(Locale.ROOT);

        // Fire-adjacent ids that predate the is_fire tag covering all of them.
        if (id.contains("lava") || id.contains("hotfloor") || id.contains("magma")
                || id.contains("fireball")) {
            return wound(WoundType.BURN, 0.8f, 0.0f, id);
        }

        // Crushing.
        if (id.contains("anvil") || id.contains("cactus") || id.contains("cramming")
                || id.contains("fall")) {
            return wound(WoundType.BLUNT, 0.7f, 0.7f, id);
        }

        // Sharp things swung or thrown by something without a recognised item.
        if (id.contains("thorns")) return wound(WoundType.PUNCTURE, 0.5f, 0.05f, id);
        // Mob and player fists. THE zombie rule (D-081): a punch mauls flesh, it does not
        // break bone. boneScale 0.1 means a zombie needs dozens of hits on the same limb
        // to fracture it — flesh damage and bleeding are what zombies deal, and the shock
        // ladder is what they kill with. Two chest hits no longer kill: the chest pool is
        // 15 and a fist puts a tenth of its force into the ribs.
        if (id.contains("mobattack") || id.contains("playerattack")) {
            return wound(WoundType.BLUNT, 0.6f, 0.1f, id);
        }

        return null;
    }

    private static DamageProfile wound(WoundType type, float severity, String id) {
        return DamageProfile.of(type, severity, id);
    }

    private static DamageProfile wound(WoundType type, float severity, float boneScale, String id) {
        return DamageProfile.of(type, severity, boneScale, id);
    }
}
