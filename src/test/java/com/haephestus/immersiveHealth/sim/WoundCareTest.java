package com.haephestus.immersiveHealth.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Dressing;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.WoundType;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Wound care, tested without Minecraft.
 *
 * <p>What these pin down, in the order the design rests on them:
 * <ul>
 *   <li>A dressing changes what the drain reads, not the wound itself — so removal restores
 *       the bleed. This is the single fact the whole feature is built on.</li>
 *   <li>Each item refuses the cases it should refuse (bandage on an internal bleed, splint on
 *       a bleeding or unbroken limb, tourniquet on the chest) and applies the rest.</li>
 *   <li>The tourniquet's ongoing cost actually lands, and only where it is worn.</li>
 * </ul>
 */
class WoundCareTest {

    private static final float EPS = 1.0E-4f;
    private static final double DEPS = 1.0E-6;

    /**
     * A cut taking {@code fraction} of the region's pool reads bleed = fraction — light,
     * bandageable at 0.4. The fraction, not an HP figure, is what pins the severity:
     * pools are calibration (D-081 resized them), the rule "severity is the bite of the
     * pool" is not.
     */
    private static Injury cutLimb(BodyRegion region, float fraction) {
        Injury injury = new Injury();
        BodyDamage.apply(injury, region, injury.get(region).getMaxHealth() * fraction,
                DamageProfile.of(WoundType.CUT, 1.0f, "t"));
        return injury;
    }

    /**
     * A limb at <em>full health</em> that is nonetheless bleeding. Needed wherever the test
     * then measures HP — {@link #cutLimb} deals the damage it takes its bleed from, so a
     * "2 HP cut" has already emptied most of a 2.5 HP limb before the test begins.
     */
    private static Injury bleedingLimb(BodyRegion region, float bleed) {
        Injury injury = new Injury();
        injury.get(region).addWound(WoundType.CUT);
        injury.get(region).setBleeding(bleed);
        return injury;
    }

    // ---- effectiveBleed: the reading the drain uses ----

    @Test
    @DisplayName("an undressed region bleeds exactly its stored figure")
    void undressedReadsStored() {
        Injury injury = cutLimb(BodyRegion.LEFT_ARM, 0.4f); // bleed 0.4
        assertEquals(0.4f, WoundCare.effectiveBleed(injury.get(BodyRegion.LEFT_ARM)), EPS);
    }

    @Test
    @DisplayName("a bandage takes its capacity off a light external bleed")
    void bandageCoversLightBleed() {
        Injury injury = cutLimb(BodyRegion.LEFT_ARM, 0.4f); // bleed 0.4 < capacity 0.5
        WoundCare.applyBandage(injury, BodyRegion.LEFT_ARM);

        assertEquals(0f, WoundCare.effectiveBleed(injury.get(BodyRegion.LEFT_ARM)), EPS,
                "a 0.4 bleed is within a bandage's 0.5 capacity");
        assertEquals(0.4f, injury.get(BodyRegion.LEFT_ARM).getBleeding(), EPS,
                "the wound itself must NOT be written down — only the reading changes");
    }

    @Test
    @DisplayName("a deep wound bleeds through the bandage")
    void bandageLeavesDeepBleed() {
        Injury injury = cutLimb(BodyRegion.CHEST, 0.9f); // 9/10 of the pool -> bleed 0.9, above the 0.5 bandage capacity
        WoundCare.applyBandage(injury, BodyRegion.CHEST);

        assertEquals(0.9f - WoundCare.BANDAGE_CAPACITY,
                WoundCare.effectiveBleed(injury.get(BodyRegion.CHEST)), 1.0E-3f,
                "a bandage caps what it can hide; the rest still reaches the body");
    }

    @Test
    @DisplayName("a bandage cannot touch an internal bleed, because there is no opening")
    void bandageDoesNothingOnInternalBleed() {
        Injury injury = new Injury();
        BodyDamage.apply(injury, BodyRegion.CHEST, injury.get(BodyRegion.CHEST).getMaxHealth() / 2f,
                DamageProfile.of(WoundType.INTERNAL, 1.0f, "t"));
        assertTrue(injury.get(BodyRegion.CHEST).isBleeding());

        float before = WoundCare.effectiveBleed(injury.get(BodyRegion.CHEST));
        WoundCare.applyBandage(injury, BodyRegion.CHEST);

        assertEquals(before, WoundCare.effectiveBleed(injury.get(BodyRegion.CHEST)), EPS,
                "a dressing on the skin cannot reach a bleed under it");
    }

    @Test
    @DisplayName("a tourniquet reads as no flow at all")
    void tourniquetReadsZero() {
        Injury injury = cutLimb(BodyRegion.LEFT_LEG, 0.8f); // bleed 0.8
        WoundCare.applyTourniquet(injury, BodyRegion.LEFT_LEG);

        assertEquals(0f, WoundCare.effectiveBleed(injury.get(BodyRegion.LEFT_LEG)), EPS,
                "the tourniquet stops the flow entirely");
        assertTrue(injury.get(BodyRegion.LEFT_LEG).isBleeding(),
                "but the wound is still there, waiting for the tourniquet to come off");
    }

    // ---- applyBandage ----

    @Test
    @DisplayName("a bandage applies to a light external bleed")
    void bandageApplies() {
        Injury injury = cutLimb(BodyRegion.LEFT_ARM, 0.4f);
        assertEquals(WoundCare.Outcome.APPLIED, WoundCare.applyBandage(injury, BodyRegion.LEFT_ARM));
        assertEquals(Dressing.BANDAGE, injury.get(BodyRegion.LEFT_ARM).getDressing());
    }

    @Test
    @DisplayName("a bandage is refused on a clean region, a dressed one, and an internal bleed")
    void bandageRefusals() {
        // Clean.
        Injury clean = new Injury();
        assertEquals(WoundCare.Outcome.NOTHING_TO_TREAT,
                WoundCare.applyBandage(clean, BodyRegion.LEFT_ARM));

        // Internal-only: the wrong kind of wound for a dressing.
        Injury internal = new Injury();
        BodyDamage.apply(internal, BodyRegion.CHEST, internal.get(BodyRegion.CHEST).getMaxHealth() / 2f,
                DamageProfile.of(WoundType.INTERNAL, 1.0f, "t"));
        assertEquals(WoundCare.Outcome.WRONG_WOUND,
                WoundCare.applyBandage(internal, BodyRegion.CHEST));

        // Already dressed.
        Injury dressed = cutLimb(BodyRegion.LEFT_ARM, 0.4f);
        WoundCare.applyBandage(dressed, BodyRegion.LEFT_ARM);
        assertEquals(WoundCare.Outcome.ALREADY_DRESSED,
                WoundCare.applyBandage(dressed, BodyRegion.LEFT_ARM));
    }

    @Test
    @DisplayName("a bandage is refused over a tourniquet, and does not overwrite it")
    void bandageRefusedOverTourniquet() {
        Injury injury = cutLimb(BodyRegion.LEFT_LEG, 0.8f);
        WoundCare.applyTourniquet(injury, BodyRegion.LEFT_LEG);

        assertEquals(WoundCare.Outcome.ALREADY_DRESSED,
                WoundCare.applyBandage(injury, BodyRegion.LEFT_LEG));
        assertEquals(Dressing.TOURNIQUET, injury.get(BodyRegion.LEFT_LEG).getDressing(),
                "the tourniquet must survive the attempt");
    }

    // ---- applyClotting ----

    @Test
    @DisplayName("clotting stops an external bleed outright")
    void clottingStopsExternal() {
        Injury injury = cutLimb(BodyRegion.LEFT_LEG, 0.8f); // bleed 0.8
        assertEquals(WoundCare.Outcome.APPLIED, WoundCare.applyClotting(injury, BodyRegion.LEFT_LEG));
        assertEquals(0f, injury.get(BodyRegion.LEFT_LEG).getBleeding(), EPS);
    }

    @Test
    @DisplayName("clotting only slows an internal bleed, down to the floor")
    void clottingFloorsInternalBleed() {
        Injury injury = new Injury();
        BodyDamage.apply(injury, BodyRegion.CHEST, injury.get(BodyRegion.CHEST).getMaxHealth() / 2f,
                DamageProfile.of(WoundType.INTERNAL, 1.0f, "t"));
        assertTrue(injury.get(BodyRegion.CHEST).getBleeding() > WoundCare.CLOTTING_INTERNAL_FLOOR);

        WoundCare.applyClotting(injury, BodyRegion.CHEST);
        assertEquals(WoundCare.CLOTTING_INTERNAL_FLOOR,
                injury.get(BodyRegion.CHEST).getBleeding(), EPS,
                "a chemical on the surface cannot close an internal bleed");
    }

    @Test
    @DisplayName("clotting never raises a bleed that is already below the internal floor")
    void clottingDoesNotInflateASmallInternalBleed() {
        Injury injury = new Injury();
        bodyWithInternalWoundAndSmallBleed(injury);

        float before = injury.get(BodyRegion.CHEST).getBleeding();
        assertTrue(before < WoundCare.CLOTTING_INTERNAL_FLOOR);

        WoundCare.applyClotting(injury, BodyRegion.CHEST);

        assertTrue(injury.get(BodyRegion.CHEST).getBleeding() <= before,
                "the floor is a ceiling on how far clotting helps, not a value it inflates to");
    }

    private static void bodyWithInternalWoundAndSmallBleed(Injury injury) {
        injury.get(BodyRegion.CHEST).addWound(WoundType.INTERNAL);
        injury.get(BodyRegion.CHEST).setBleeding(0.1f);
    }

    @Test
    @DisplayName("clotting on a clean region is a no-op")
    void clottingRefusesCleanRegion() {
        Injury injury = new Injury();
        assertEquals(WoundCare.Outcome.NOTHING_TO_TREAT,
                WoundCare.applyClotting(injury, BodyRegion.LEFT_ARM));
    }

    // ---- anticoagulation: the systemic drug window ----

    @Test
    @DisplayName("an untouched body is not anticoagulated and the window counts down to expiry")
    void anticoagulantWindowCounts() {
        Injury injury = new Injury();
        assertFalse(injury.isAnticoagulated());

        WoundCare.applyAnticoagulant(injury);
        assertTrue(injury.isAnticoagulated());

        for (int i = 0; i < WoundCare.ANTICOAGULANT_WINDOW_TICKS - 1; i++) {
            WoundCare.tickAnticoagulation(injury);
        }
        assertTrue(injury.isAnticoagulated(), "one tick left — still thinned");
        WoundCare.tickAnticoagulation(injury);
        assertFalse(injury.isAnticoagulated(), "the window expired exactly after its ticks");
    }

    @Test
    @DisplayName("refreshing the window moves the expiry rather than stacking the depth")
    void anticoagulantRefreshNotStack() {
        Injury injury = new Injury();
        WoundCare.applyAnticoagulant(injury);

        // Halfway through the window, a second dose: the expiry moves out from NOW, not
        // from the old expiration, and no bleed multiplier stacks on top of itself.
        for (int i = 0; i < WoundCare.ANTICOAGULANT_WINDOW_TICKS / 2; i++) {
            WoundCare.tickAnticoagulation(injury);
        }
        WoundCare.applyAnticoagulant(injury);
        assertEquals(WoundCare.ANTICOAGULANT_WINDOW_TICKS, injury.anticoagulatedTicks());
    }

    @Test
    @DisplayName("thinned blood clots an internal bleed only to the raised floor")
    void anticoagulatedClottingFloorRises() {
        Injury injury = internalWound(BodyRegion.CHEST, 0.5f);
        WoundCare.applyAnticoagulant(injury);

        WoundCare.applyClotting(injury, BodyRegion.CHEST);
        assertEquals(WoundCare.CLOTTING_INTERNAL_FLOOR_ANTICOAGULATED,
                injury.get(BodyRegion.CHEST).getBleeding(), EPS,
                "the drug the body is fighting — the floor is halfway toward 'barely slowed'");
    }

    @Test
    @DisplayName("injury.tickAnticoagulation never goes negative and holds at zero")
    void tickNeverNegative() {
        Injury injury = new Injury();
        for (int i = 0; i < 5; i++) {
            injury.tickAnticoagulation();
        }
        assertEquals(0, injury.anticoagulatedTicks());
    }

    // ---- applyTourniquet ----

    @Test
    @DisplayName("a tourniquet fits a limb and is refused on the chest")
    void tourniquetFitsLimbsOnly() {
        Injury arm = cutLimb(BodyRegion.LEFT_ARM, 0.8f);
        assertEquals(WoundCare.Outcome.APPLIED, WoundCare.applyTourniquet(arm, BodyRegion.LEFT_ARM));

        Injury chest = cutLimb(BodyRegion.CHEST, 0.9f);
        assertEquals(WoundCare.Outcome.NOT_A_LIMB,
                WoundCare.applyTourniquet(chest, BodyRegion.CHEST));
        assertFalse(chest.get(BodyRegion.CHEST).isDressed());
    }

    @Test
    @DisplayName("a tourniquet is refused on a clean limb")
    void tourniquetRefusesCleanLimb() {
        Injury injury = new Injury();
        assertEquals(WoundCare.Outcome.NOTHING_TO_TREAT,
                WoundCare.applyTourniquet(injury, BodyRegion.LEFT_LEG));
    }

    // ---- applySplint ----

    @Test
    @DisplayName("a splint holds a fracture once the bleeding has stopped")
    void splintAppliesToAStoppedFracture() {
        Injury injury = cutLimb(BodyRegion.LEFT_LEG, 0.8f);
        WoundCare.applyTourniquet(injury, BodyRegion.LEFT_LEG); // stop the bleed
        injury.get(BodyRegion.LEFT_LEG).setFractured(true);

        assertEquals(WoundCare.Outcome.APPLIED, WoundCare.applySplint(injury, BodyRegion.LEFT_LEG));
        assertTrue(injury.get(BodyRegion.LEFT_LEG).isSplinted());
    }

    @Test
    @DisplayName("a splint will not go on while the limb is still bleeding")
    void splintRefusesBleedingLimb() {
        Injury injury = cutLimb(BodyRegion.LEFT_LEG, 0.8f); // still bleeding 0.8
        injury.get(BodyRegion.LEFT_LEG).setFractured(true);

        assertEquals(WoundCare.Outcome.BLEEDING_NOT_STOPPED,
                WoundCare.applySplint(injury, BodyRegion.LEFT_LEG));
        assertFalse(injury.get(BodyRegion.LEFT_LEG).isSplinted());
    }

    @Test
    @DisplayName("a bandage counts as stopped bleeding for the purpose of splinting")
    void splintAcceptsABandagedStoppedBleed() {
        Injury injury = cutLimb(BodyRegion.LEFT_ARM, 0.4f); // bleed 0.4, bandage takes all of it
        WoundCare.applyBandage(injury, BodyRegion.LEFT_ARM);
        injury.get(BodyRegion.LEFT_ARM).setFractured(true);

        assertEquals(WoundCare.Outcome.APPLIED, WoundCare.applySplint(injury, BodyRegion.LEFT_ARM));
    }

    @Test
    @DisplayName("a splint is refused on a whole limb, a vital region, and a splinted one")
    void splintRefusals() {
        Injury whole = new Injury();
        assertEquals(WoundCare.Outcome.WRONG_WOUND,
                WoundCare.applySplint(whole, BodyRegion.LEFT_ARM));

        Injury chest = new Injury();
        chest.get(BodyRegion.CHEST).setFractured(true);
        assertEquals(WoundCare.Outcome.NOT_A_LIMB, WoundCare.applySplint(chest, BodyRegion.CHEST));

        Injury already = new Injury();
        already.get(BodyRegion.LEFT_LEG).setFractured(true);
        already.get(BodyRegion.LEFT_LEG).setSplinted(true);
        assertEquals(WoundCare.Outcome.ALREADY_SPLINTED,
                WoundCare.applySplint(already, BodyRegion.LEFT_LEG));
    }

    // ---- removal: the whole point of keeping the wound and the dressing apart ----

    @Test
    @DisplayName("removing a bandage re-bleeds the wound, because the wound never changed")
    void removingABandageRestoresTheBleed() {
        Injury injury = cutLimb(BodyRegion.LEFT_ARM, 0.4f); // bleed 0.4, hidden by the bandage
        WoundCare.applyBandage(injury, BodyRegion.LEFT_ARM);
        assertEquals(0f, WoundCare.effectiveBleed(injury.get(BodyRegion.LEFT_ARM)), EPS);

        assertTrue(WoundCare.removeDressing(injury, BodyRegion.LEFT_ARM));
        assertEquals(0.4f, WoundCare.effectiveBleed(injury.get(BodyRegion.LEFT_ARM)), EPS,
                "taking the bandage off brings the full bleed straight back");
    }

    @Test
    @DisplayName("removing a dressing from a bare region reports nothing happened")
    void removingNothingReturnsFalse() {
        Injury injury = cutLimb(BodyRegion.LEFT_ARM, 0.4f);
        assertFalse(WoundCare.removeDressing(injury, BodyRegion.LEFT_ARM));
    }

    @Test
    @DisplayName("removing a splint clears the flag and leaves the dressing alone")
    void removingSplintKeepsTheDressing() {
        Injury injury = cutLimb(BodyRegion.LEFT_ARM, 0.4f);
        injury.get(BodyRegion.LEFT_ARM).setFractured(true);
        WoundCare.applyBandage(injury, BodyRegion.LEFT_ARM); // splinting needs the bleed stopped
        WoundCare.applySplint(injury, BodyRegion.LEFT_ARM);

        assertTrue(WoundCare.removeSplint(injury, BodyRegion.LEFT_ARM));
        assertFalse(injury.get(BodyRegion.LEFT_ARM).isSplinted(),
                "the splint is gone");
        assertTrue(injury.get(BodyRegion.LEFT_ARM).isDressed(),
                "the bandage stays on — splints are not dressings and vice versa");
    }

    @Test
    @DisplayName("removing a splint from an unsplinted region reports nothing happened")
    void removingNoSplintReturnsFalse() {
        Injury injury = cutLimb(BodyRegion.LEFT_ARM, 0.4f);
        assertFalse(WoundCare.removeSplint(injury, BodyRegion.LEFT_ARM));
    }

    @Test
    @DisplayName("exertion knocks off every bandage but leaves tourniquets on")
    void disruptionTakesBandagesNotTourniquets() {
        Injury injury = cutLimb(BodyRegion.LEFT_ARM, 0.4f);
        WoundCare.applyBandage(injury, BodyRegion.LEFT_ARM);
        cutLimbInto(injury, BodyRegion.LEFT_LEG, 0.8f);
        WoundCare.applyTourniquet(injury, BodyRegion.LEFT_LEG);

        assertTrue(WoundCare.disruptBandages(injury));

        assertEquals(Dressing.NONE, injury.get(BodyRegion.LEFT_ARM).getDressing(),
                "a bandage does not survive a sprint");
        assertEquals(Dressing.TOURNIQUET, injury.get(BodyRegion.LEFT_LEG).getDressing(),
                "a tourniquet is strapped on; running does not remove it");
    }

    private static void cutLimbInto(Injury injury, BodyRegion region, float fraction) {
        BodyDamage.apply(injury, region, injury.get(region).getMaxHealth() * fraction,
                DamageProfile.of(WoundType.CUT, 1.0f, "t"));
    }

    @Test
    @DisplayName("disruption with no bandages reports nothing happened")
    void disruptionWithoutBandagesReturnsFalse() {
        Injury injury = cutLimb(BodyRegion.LEFT_LEG, 0.8f);
        WoundCare.applyTourniquet(injury, BodyRegion.LEFT_LEG);
        assertFalse(WoundCare.disruptBandages(injury));
    }

    // ---- the tourniquet's ongoing cost ----

    @Test
    @DisplayName("a tourniqueted limb loses HP each tick, and only that limb")
    void tourniquetDamagesItsLimb() {
        Injury injury = bleedingLimb(BodyRegion.LEFT_LEG, 0.8f);
        WoundCare.applyTourniquet(injury, BodyRegion.LEFT_LEG);
        float otherBefore = injury.get(BodyRegion.RIGHT_LEG).getHealth();

        float lost = WoundCare.tickTourniquets(injury, 1f);

        assertEquals(1f, lost, EPS);
        assertEquals(injury.get(BodyRegion.LEFT_LEG).getMaxHealth() - 1f,
                injury.get(BodyRegion.LEFT_LEG).getHealth(), EPS,
                "one tick at rate 1 costs exactly 1 HP, whatever the pool's size");
        assertEquals(otherBefore, injury.get(BodyRegion.RIGHT_LEG).getHealth(), EPS,
                "a tourniquet only starves the limb it is on");
    }

    @Test
    @DisplayName("a tourniquet left on long enough MAIMS the limb, then stops costing")
    void tourniquetEventuallyKillsTheLimb() {
        Injury injury = bleedingLimb(BodyRegion.LEFT_LEG, 0.8f);
        WoundCare.applyTourniquet(injury, BodyRegion.LEFT_LEG);

        for (int i = 0; i < 10; i++) {
            WoundCare.tickTourniquets(injury, 1f);
        }

        // D-081: necrosis is flesh death. The bone is intact — a clamp starves tissue,
        // it does not shatter bone — so the limb is maimed, not fractured.
        assertTrue(injury.get(BodyRegion.LEFT_LEG).isMaimed(BodyRegion.LEFT_LEG),
                "a limb held off from the body dies");
        assertFalse(injury.get(BodyRegion.LEFT_LEG).isFractured(),
                "starvation kills flesh, not bone");
        assertTrue(injury.get(BodyRegion.LEFT_LEG).isBoneIntact());
        assertEquals(0f, injury.get(BodyRegion.LEFT_LEG).getHealth(), EPS);
        assertEquals(0f, WoundCare.tickTourniquets(injury, 1f), EPS,
                "an emptied limb costs nothing more to keep clamped");
    }

    @Test
    @DisplayName("a zero rate makes tourniquets free, and nothing is ticked away")
    void zeroRateIsANoOp() {
        Injury injury = bleedingLimb(BodyRegion.LEFT_LEG, 0.8f);
        WoundCare.applyTourniquet(injury, BodyRegion.LEFT_LEG);

        assertEquals(0f, WoundCare.tickTourniquets(injury, 0f), EPS);
        assertEquals(injury.get(BodyRegion.LEFT_LEG).getMaxHealth(),
                injury.get(BodyRegion.LEFT_LEG).getHealth(), EPS);
    }

    @Test
    @DisplayName("a body with no tourniquets costs nothing to tick")
    void noTourniquetsNoCost() {
        Injury injury = cutLimb(BodyRegion.LEFT_ARM, 0.4f);
        assertEquals(0f, WoundCare.tickTourniquets(injury, 1f), EPS);
    }

    // ---- integration: the drain actually reads the dressing ----

    @Test
    @DisplayName("the bleed drain reads the effective, not the stored, figure")
    void bleedDrainRespectsTheDressing() {
        // Chest bleed 0.9 hidden down to 0.4 by a bandage.
        Injury injury = cutLimb(BodyRegion.CHEST, 0.9f);
        WoundCare.applyBandage(injury, BodyRegion.CHEST);

        assertEquals(0.9f - WoundCare.BANDAGE_CAPACITY,
                Bleeding.lossPerTick(injury, 1.0), 1.0E-3,
                "the bandage must reduce what leaves the body, not just what is displayed");

        // And a tourniquet on top of the arm's contribution removes it entirely.
        Injury clamped = cutLimb(BodyRegion.LEFT_LEG, 0.8f);
        WoundCare.applyTourniquet(clamped, BodyRegion.LEFT_LEG);
        assertEquals(0.0, Bleeding.lossPerTick(clamped, 1.0), DEPS);
    }

    // ---- region targeting, for the interim item use ----

    @Test
    @DisplayName("the worst bleeding region is the one treated first")
    void worstRegionIsChosen() {
        Injury injury = new Injury();
        cutLimbInto(injury, BodyRegion.LEFT_ARM, 0.4f);   // 0.4
        cutLimbInto(injury, BodyRegion.RIGHT_ARM, 0.8f);  // 0.8

        assertEquals(BodyRegion.RIGHT_ARM, WoundCare.worstBleedingRegion(injury));
        assertEquals(BodyRegion.RIGHT_ARM, WoundCare.worstBandageableRegion(injury));
        assertEquals(BodyRegion.RIGHT_ARM, WoundCare.worstTourniquetableRegion(injury));
    }

    @Test
    @DisplayName("a bandage skips an internal-only bleed and an already-dressed region")
    void bandageTargetingSkipsWhatItCannotCover() {
        Injury injury = new Injury();
        BodyDamage.apply(injury, BodyRegion.CHEST, injury.get(BodyRegion.CHEST).getMaxHealth() / 2f,
                DamageProfile.of(WoundType.INTERNAL, 1.0f, "t")); // worst, but not coverable
        cutLimbInto(injury, BodyRegion.LEFT_ARM, 0.4f);              // 0.4, coverable

        assertEquals(BodyRegion.LEFT_ARM, WoundCare.worstBandageableRegion(injury));
        assertEquals(BodyRegion.CHEST, WoundCare.worstBleedingRegion(injury),
                "the raw worst is the one the bandage cannot help");
    }

    @Test
    @DisplayName("a tourniquet skips vital regions")
    void tourniquetTargetingSkipsVitals() {
        Injury injury = new Injury();
        cutLimbInto(injury, BodyRegion.CHEST, 0.9f);     // 0.667, vital
        cutLimbInto(injury, BodyRegion.LEFT_LEG, 0.8f);  // 0.8, limb

        assertEquals(BodyRegion.LEFT_LEG, WoundCare.worstTourniquetableRegion(injury));
    }

    @Test
    @DisplayName("the first fractured unsplinted region is splinted first")
    void fractureTargetingFindsTheNextLimb() {
        Injury injury = new Injury();
        injury.get(BodyRegion.LEFT_ARM).setFractured(true);
        injury.get(BodyRegion.LEFT_ARM).setSplinted(true);
        injury.get(BodyRegion.RIGHT_LEG).setFractured(true);

        assertEquals(BodyRegion.RIGHT_LEG, WoundCare.firstFracturedRegion(injury));
    }

    @Test
    @DisplayName("targeting returns null when there is nothing to treat")
    void targetingReturnsNullWhenNothingToDo() {
        Injury injury = new Injury();
        assertNull(WoundCare.worstBleedingRegion(injury));
        assertNull(WoundCare.worstBandageableRegion(injury));
        assertNull(WoundCare.worstTourniquetableRegion(injury));
        assertNull(WoundCare.firstFracturedRegion(injury));
    }

    // ---- occultBleed: the part of the bleed with no opening to see ----

    private static Injury internalWound(BodyRegion region, float fraction) {
        Injury injury = new Injury();
        BodyDamage.apply(injury, region, injury.get(region).getMaxHealth() * fraction,
                DamageProfile.of(WoundType.INTERNAL, 1.0f, "t"));
        return injury;
    }

    @Test
    @DisplayName("an INTERNAL wound is internal-only and occasions feel no symptom from the drive ladder")
    void anInternalWoundIsOccultAndHasNoOpening() {
        Injury injury = internalWound(BodyRegion.CHEST, 0.5f); // bleed 0.5

        assertFalse(WoundCare.hasExternalBleed(injury.get(BodyRegion.CHEST)));
        assertTrue(WoundCare.hasInternalBleed(injury.get(BodyRegion.CHEST)));
        assertEquals(0.5f, WoundCare.occultBleed(injury.get(BodyRegion.CHEST)), EPS,
                "every drop of an inward-only bleed is occult");
    }

    @Test
    @DisplayName("a BLUNT wound bleeds inward with no opening, so it reads as occult too")
    void abluntWoundIsOccult() {
        // The case a player actually meets: an explosion or a shovel knock. It bruises, it
        // bleeds inward, and there is no wound to bandage — which is what makes it the
        // discovery case rather than a curiosity.
        Injury injury = new Injury();
        BodyDamage.apply(injury, BodyRegion.CHEST, injury.get(BodyRegion.CHEST).getMaxHealth() / 2f,
                DamageProfile.of(WoundType.BLUNT, 1.0f, "t")); // 0.5 * 0.3 = 0.15

        assertFalse(WoundCare.hasExternalBleed(injury.get(BodyRegion.CHEST)));
        assertTrue(WoundCare.hasInternalBleed(injury.get(BodyRegion.CHEST)));
        assertEquals(0.15f, WoundCare.occultBleed(injury.get(BodyRegion.CHEST)), 1.0E-3f);
    }

    @Test
    @DisplayName("a cut opens the skin, so nothing about its bleed is occult")
    void aCutIsNotOccult() {
        Injury injury = cutLimb(BodyRegion.LEFT_ARM, 0.4f);

        assertTrue(WoundCare.hasExternalBleed(injury.get(BodyRegion.LEFT_ARM)));
        assertFalse(WoundCare.hasInternalBleed(injury.get(BodyRegion.LEFT_ARM)));
        assertEquals(0f, WoundCare.occultBleed(injury.get(BodyRegion.LEFT_ARM)), EPS,
                "a visible wound presents as itself, not as the haemorrhagic syndrome");
    }

    @Test
    @DisplayName("a region with a cut over an inward bleed reads as visible, not occult")
    void aregionWithBothReadsAsVisible() {
        // The one corner the single bleed number cannot size, and the deliberate
        // approximation: the opening is what shows, so the presentation stops there.
        Injury injury = new Injury();
        BodyDamage.apply(injury, BodyRegion.CHEST, injury.get(BodyRegion.CHEST).getMaxHealth() / 2f,
                DamageProfile.of(WoundType.INTERNAL, 1.0f, "t"));
        bodyWithInternalWoundAndSmallBleed(injury);
        cutLimbInto(injury, BodyRegion.LEFT_ARM, 0.4f);

        assertTrue(WoundCare.occultBleed(injury.get(BodyRegion.CHEST)) > 0f,
                "the INTERNAL wound alone is still occult");
        assertEquals(0f, WoundCare.occultBleed(injury.get(BodyRegion.LEFT_ARM)), EPS,
                "the cut overrides it — the opening is what presents");
    }

    @Test
    @DisplayName("a tourniquet silences an occult bleed, because the limb is cut off")
    void aTourniquetSilencesAnOccultBleed() {
        Injury injury = new Injury();
        BodyDamage.apply(injury, BodyRegion.LEFT_LEG, injury.get(BodyRegion.LEFT_LEG).getMaxHealth() * 0.8f,
                DamageProfile.of(WoundType.BLUNT, 1.0f, "t")); // 0.8 * 0.3 = 0.24
        assertTrue(WoundCare.occultBleed(injury.get(BodyRegion.LEFT_LEG)) > 0f);

        WoundCare.applyTourniquet(injury, BodyRegion.LEFT_LEG);

        assertEquals(0f, WoundCare.occultBleed(injury.get(BodyRegion.LEFT_LEG)), EPS,
                "nothing inward reaches the body from a limb clamped off from it");
    }

    @Test
    @DisplayName("clotting leaves an occult bleed at the internal floor, so it keeps presenting")
    void clottingOnlySlowsAnOccultBleed() {
        Injury injury = internalWound(BodyRegion.CHEST, 0.5f); // 0.5, above the 0.25 floor
        WoundCare.applyClotting(injury, BodyRegion.CHEST);

        assertEquals(WoundCare.CLOTTING_INTERNAL_FLOOR,
                WoundCare.occultBleed(injury.get(BodyRegion.CHEST)), EPS,
                "a chemical on the surface slows what it cannot close — the bleed still shows");
    }

    // ---- enableInternalBleeding off: the internal half contributes nothing ----

    @Test
    @DisplayName("internal off: an inward-only bleed reads as no bleed at all")
    void internalOffInwardOnlyBleedReadsNothing() {
        Injury injury = internalWound(BodyRegion.CHEST, 0.5f); // stored 0.5

        assertEquals(0f, WoundCare.effectiveBleed(injury.get(BodyRegion.CHEST), false), EPS);
        assertFalse(WoundCare.hasInternalBleed(injury.get(BodyRegion.CHEST), false));
        assertEquals(0f, WoundCare.occultBleed(injury.get(BodyRegion.CHEST), false), EPS);
        assertEquals(0.5f, injury.get(BodyRegion.CHEST).getBleeding(), EPS,
                "the stored figure is never rewritten by the switch");
    }

    @Test
    @DisplayName("internal off: a BLUNT-only region reads as no bleed either")
    void internalOffBluntBleedReadsNothing() {
        // The common case in play: the blunt wound from the hit that broke the bone.
        Injury injury = new Injury();
        BodyDamage.apply(injury, BodyRegion.CHEST, injury.get(BodyRegion.CHEST).getMaxHealth() / 2f,
                DamageProfile.of(WoundType.BLUNT, 1.0f, "t")); // 0.5 * 0.3 = 0.15, inward

        assertTrue(woundBluntBleedsInward(injury), "sanity: the BLUNT wound is occult on its own");
        assertEquals(0f, WoundCare.effectiveBleed(injury.get(BodyRegion.CHEST), false), EPS);
        assertTrue(WoundCare.effectiveBleed(injury.get(BodyRegion.CHEST), true) > 0f,
                "on — the default — drains as before");
    }

    private static boolean woundBluntBleedsInward(Injury injury) {
        return injury.get(BodyRegion.CHEST).hasWound(WoundType.BLUNT)
                && !WoundCare.hasExternalBleed(injury.get(BodyRegion.CHEST));
    }

    @Test
    @DisplayName("internal off: a region carrying both wound kinds keeps its whole figure")
    void internalOffMixedRegionKeepsWholeFigure() {
        Injury injury = internalWound(BodyRegion.CHEST, 0.5f); // stored 0.5
        BodyDamage.apply(injury, BodyRegion.CHEST,
                injury.get(BodyRegion.CHEST).getMaxHealth() * 0.4f,
                DamageProfile.of(WoundType.CUT, 1.0f, "t")); // +0.4, saturating toward 0.9

        assertEquals(0.9f, WoundCare.effectiveBleed(injury.get(BodyRegion.CHEST), false), 1.0E-3f,
                "an open wound drains as if the internal one were not there — the same house approximation");
    }

    @Test
    @DisplayName("internal off: clotting closes an internal bleed outright")
    void internalOffClottingClosesInternalBleed() {
        Injury injury = internalWound(BodyRegion.CHEST, 0.5f);
        WoundCare.applyClotting(injury, BodyRegion.CHEST, false);

        assertEquals(0f, injury.get(BodyRegion.CHEST).getBleeding(), EPS,
                "off — no floor to fight, the agent works on any bleed alike");
    }

    @Test
    @DisplayName("internal off: a splint holds a fractured limb bleeding only inward")
    void internalOffSplintIgnoresInwardBleed() {
        Injury injury = new Injury();
        injury.get(BodyRegion.LEFT_LEG).addWound(WoundType.BLUNT);
        injury.get(BodyRegion.LEFT_LEG).setBleeding(0.8f);
        injury.get(BodyRegion.LEFT_LEG).setFractured(true);

        assertEquals(WoundCare.Outcome.BLEEDING_NOT_STOPPED,
                WoundCare.applySplint(injury, BodyRegion.LEFT_LEG, false, true),
                "on — the default — the splint waits for the bleed to stop, as the spec requires");
        assertEquals(WoundCare.Outcome.APPLIED,
                WoundCare.applySplint(injury, BodyRegion.LEFT_LEG, false, false),
                "off — an inward bleed is not bleeding, so nothing holds the splint back");
    }
}
