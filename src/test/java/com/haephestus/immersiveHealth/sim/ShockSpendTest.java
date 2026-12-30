package com.haephestus.immersiveHealth.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.WoundType;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The shock ladder's charge, tested without Minecraft.
 *
 * <p>The contract: the class rate is paid by the regions doing the bleeding, in proportion to
 * their effective bleed; whatever they cannot absorb spills into the chest then the head — so
 * Class IV still ends in organ failure and {@code Injury#isDead()} still fires. The vital pools
 * are the wall the ladder runs into, not a flat tax on every body.
 */
class ShockSpendTest {

    private static final float EPS = 1.0E-4f;

    private static Injury bleedingLimb(BodyRegion region, float bleed) {
        Injury injury = new Injury();
        injury.get(region).setBleeding(bleed);
        return injury;
    }

    @Test
    @DisplayName("a limb-only bleed pays its own share; the vitals are untouched")
    void limbBearsItsOwnCharge() {
        Injury injury = bleedingLimb(BodyRegion.LEFT_LEG, 0.8f);
        float chestBefore = injury.get(BodyRegion.CHEST).getHealth();
        float headBefore = injury.get(BodyRegion.HEAD).getHealth();

        float spent = ShockSpend.charge(injury, 1.0f, true);

        assertEquals(1.0f, spent, EPS, "the whole charge was absorbed by the limb");
        assertEquals(chestBefore, injury.get(BodyRegion.CHEST).getHealth(), EPS,
                "a leg bleeding must not drain the heart's pool");
        assertEquals(headBefore, injury.get(BodyRegion.HEAD).getHealth(), EPS,
                "a leg bleeding must not drain the skull's pool");
        assertEquals(injury.get(BodyRegion.LEFT_LEG).getMaxHealth() - 1.0f,
                injury.get(BodyRegion.LEFT_LEG).getHealth(), EPS);
    }

    @Test
    @DisplayName("two bleeding regions split the charge in proportion to their bleed")
    void chargeSplitsProportionalToBleed() {
        Injury injury = new Injury();
        injury.get(BodyRegion.LEFT_ARM).setBleeding(0.75f);
        injury.get(BodyRegion.RIGHT_ARM).setBleeding(0.25f);

        ShockSpend.charge(injury, 1.0f, true);

        assertEquals(0.75f, injury.get(BodyRegion.LEFT_ARM).getBleeding(), EPS,
                "proportion lives in the charge, not in the stored figure");
        assertEquals(injury.get(BodyRegion.LEFT_ARM).getMaxHealth() - 0.75f,
                injury.get(BodyRegion.LEFT_ARM).getHealth(), 1.0E-3f);
        assertEquals(injury.get(BodyRegion.RIGHT_ARM).getMaxHealth() - 0.25f,
                injury.get(BodyRegion.RIGHT_ARM).getHealth(), 1.0E-3f);
    }

    @Test
    @DisplayName("a limb at zero flesh spills its share into the chest")
    void dryLimbSpillsIntoChest() {
        Injury injury = bleedingLimb(BodyRegion.LEFT_LEG, 0.8f);
        injury.get(BodyRegion.LEFT_LEG).setHealth(0f); // nothing left to take
        float chestBefore = injury.get(BodyRegion.CHEST).getHealth();

        float spent = ShockSpend.charge(injury, 1.0f, true);

        assertEquals(1.0f, spent, EPS);
        assertEquals(chestBefore - 1.0f, injury.get(BodyRegion.CHEST).getHealth(), EPS,
                "the vitals pick up what the limb cannot pay");
    }

    @Test
    @DisplayName("chest at zero too: the head is where Class IV ends")
    void chestAlsoDrySpillsIntoHead() {
        Injury injury = bleedingLimb(BodyRegion.LEFT_LEG, 0.8f);
        injury.get(BodyRegion.LEFT_LEG).setHealth(0f);
        injury.get(BodyRegion.CHEST).setHealth(0f);
        float headBefore = injury.get(BodyRegion.HEAD).getHealth();

        ShockSpend.charge(injury, 1.0f, true);

        assertEquals(headBefore - 1.0f, injury.get(BodyRegion.HEAD).getHealth(), EPS,
                "when neither the limb nor the chest can pay, the skull does");
        assertTrue(injury.isDead(),
                "a vital region at zero is lethal however it got there");
    }

    @Test
    @DisplayName("nothing bleeding, deficit unpaid: the chest pays first, then the head")
    void noCurrentBleedFallsBackToVitals() {
        Injury injury = new Injury();
        float chestBefore = injury.get(BodyRegion.CHEST).getHealth();

        ShockSpend.charge(injury, 0.75f, true);

        assertEquals(chestBefore - 0.75f, injury.get(BodyRegion.CHEST).getHealth(), EPS,
                "blood left and nothing holding it — the core pays");
        assertEquals(injury.get(BodyRegion.HEAD).getMaxHealth(),
                injury.get(BodyRegion.HEAD).getHealth(), EPS);
    }

    @Test
    @DisplayName("nothing bleeding and empty vitals: the charge simply stops")
    void nothingCanBeSpentWhenVitalsAreGone() {
        Injury injury = new Injury();
        injury.get(BodyRegion.CHEST).setHealth(0f);
        injury.get(BodyRegion.HEAD).setHealth(0f);

        float spent = ShockSpend.charge(injury, 1.0f, true);

        assertEquals(0f, spent, EPS,
                "a body with no flesh in the core and nothing bleeding pays nothing");
        assertTrue(injury.isDead());
    }

    @Test
    @DisplayName("internal off: a body bleeding only inward is not charged at all — the chest pays instead")
    void internalOffDoesNotChargeTheOccultRegion() {
        Injury injury = new Injury();
        injury.get(BodyRegion.LEFT_LEG).addWound(WoundType.INTERNAL);
        injury.get(BodyRegion.LEFT_LEG).setBleeding(0.8f);
        float chestBefore = injury.get(BodyRegion.CHEST).getHealth();

        ShockSpend.charge(injury, 1.0f, false);

        assertEquals(injury.get(BodyRegion.LEFT_LEG).getMaxHealth(),
                injury.get(BodyRegion.LEFT_LEG).getHealth(), EPS,
                "off — the occult bleed carries no charge either");
        assertEquals(chestBefore - 1.0f, injury.get(BodyRegion.CHEST).getHealth(), EPS,
                "off — with nothing to charge for, the fallback pays");
    }

    @Test
    @DisplayName("internal off: an open wound on another region is still charged")
    void internalOffKeepsTheOpenWoundCharged() {
        Injury injury = new Injury();
        injury.get(BodyRegion.LEFT_LEG).addWound(WoundType.INTERNAL);
        injury.get(BodyRegion.LEFT_LEG).setBleeding(0.8f);
        injury.get(BodyRegion.RIGHT_ARM).setBleeding(0.4f); // bare region, stored figure only
        injury.get(BodyRegion.CHEST).setBleeding(0f);
        float chestBefore = injury.get(BodyRegion.CHEST).getHealth();

        // A bare region carrying a stored bleed presents exactly as it does in the drain:
        // the effective figure is the stored one. The occult region is skipped entirely,
        // so the bare region takes the whole charge on its own.
        ShockSpend.charge(injury, 1.0f, false);

        assertEquals(injury.get(BodyRegion.LEFT_LEG).getMaxHealth(),
                injury.get(BodyRegion.LEFT_LEG).getHealth(), EPS,
                "the occult half is uncharged");
        assertEquals(injury.get(BodyRegion.RIGHT_ARM).getMaxHealth() - 1.0f,
                injury.get(BodyRegion.RIGHT_ARM).getHealth(), EPS,
                "the only charged region takes the whole rate");
        assertEquals(chestBefore, injury.get(BodyRegion.CHEST).getHealth(), EPS);
    }

    @Test
    @DisplayName("an anticoagulated drain does not change who gets charged — the drain and the charge are different facts")
    void anticoagulantDoesNotShuffleTheCharge() {
        Injury injury = bleedingLimb(BodyRegion.LEFT_LEG, 0.8f);
        WoundCare.applyAnticoagulant(injury);
        float chestBefore = injury.get(BodyRegion.CHEST).getHealth();

        ShockSpend.charge(injury, 1.0f, true);

        assertEquals(chestBefore, injury.get(BodyRegion.CHEST).getHealth(), EPS);
        assertEquals(injury.get(BodyRegion.LEFT_LEG).getMaxHealth() - 1.0f,
                injury.get(BodyRegion.LEFT_LEG).getHealth(), EPS,
                "the drug speeds the drain; it does not buy the charge a new address");
    }
}
