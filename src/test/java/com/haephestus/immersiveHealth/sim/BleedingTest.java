package com.haephestus.immersiveHealth.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.Thirst;
import com.haephestus.immersiveHealth.capabilities.WoundType;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Bleeding, tested without Minecraft.
 *
 * <p>The three things that must not silently break: the per-type weights have to agree with
 * which wounds bleed at all (they are the same fact written twice); a bleed has to leave
 * the body <em>isotonic</em> — blood carries its own solute, so an untreated wound is a pure
 * volume problem, and the concentration reading must not move; and the <em>occult</em> part
 * of a bleed (a wound that bleeds inward with no opening) has to be separable from the drain,
 * because that is the figure the haemorrhagic presentation reads.
 */
class BleedingTest {

    private static final double EPS = 1.0E-9;

    @Test
    @DisplayName("a wound bleeds exactly when WoundType says it does")
    void weightsAgreeWithTheBleedingFlag() {
        // The invariant. factorFor lives in sim (a magnitude is not vocabulary) and
        // isBleedingType lives on the enum (a predicate the scent code reads); nothing ties
        // them together except this test. If the two lists drift, one of them is lying.
        for (WoundType type : WoundType.values()) {
            assertEquals(type.isBleedingType(), Bleeding.factorFor(type) > 0f,
                    type + ": factor and isBleedingType must agree");
        }
    }

    @Test
    @DisplayName("the worst wound in a hit decides the region's bleed, not the sum")
    void severityForTakesTheWorstNotTheSum() {
        assertEquals(1.0f, Bleeding.severityFor(EnumSet.of(WoundType.CUT, WoundType.PUNCTURE)), 0f,
                "a cut plus a puncture bleeds like the cut, not like 1.0 + 0.8");
    }

    @Test
    @DisplayName("nothing that does not bleed contributes no loss")
    void nonBleedingWoundsLoseNothing() {
        Injury injury = new Injury();
        injury.get(BodyRegion.CHEST).addWound(WoundType.BURN);
        injury.get(BodyRegion.HEAD).addWound(WoundType.SPRAIN);
        assertEquals(0.0, Bleeding.lossPerTick(injury, 1.0), EPS);
    }

    @Test
    @DisplayName("loss sums the region severities and scales by the rate")
    void lossSumsRegionsTimesRate() {
        Injury injury = new Injury();
        injury.get(BodyRegion.LEFT_ARM).setBleeding(0.5f);
        injury.get(BodyRegion.RIGHT_ARM).setBleeding(0.25f);

        assertEquals(0.75, Bleeding.lossPerTick(injury, 1.0), 1.0E-6,
                "0.5 + 0.25 severity at 1 L/tick per unit");
        assertEquals(0.075, Bleeding.lossPerTick(injury, 0.1), 1.0E-9);
    }

    @Test
    @DisplayName("a bleed drains the vascular space first, and leaves osmolality untouched")
    void drainIsIsotonicAndVascularFirst() {
        Injury injury = new Injury();
        injury.get(BodyRegion.CHEST).setBleeding(1.0f);
        Thirst thirst = new Thirst();

        double before = BodyVolumes.osmolality(thirst.state());
        double removed = Bleeding.tick(injury, thirst, 1.0);

        assertEquals(1.0, removed, EPS, "1 unit severity at 1 L/tick loses exactly 1 L");
        assertEquals(4.0, thirst.getVascular(), EPS, "the litre comes out of the blood first");
        assertEquals(37.0, thirst.getTissue(), EPS, "the reservoir is untouched while blood remains");
        assertEquals(before, BodyVolumes.osmolality(thirst.state()), EPS,
                "an isotonic bleed must not concentrate the body");
    }

    @Test
    @DisplayName("once the vascular space is empty the bleed draws on tissue")
    void drainFallsThroughToTissue() {
        Injury injury = new Injury();
        injury.get(BodyRegion.CHEST).setBleeding(1.0f);
        Thirst thirst = new Thirst();
        // Empty the blood so the next loss has nowhere to come from but the reservoir.
        thirst.setState(new BodyVolumes.State(0.0, 37.0, 37.0));

        double removed = Bleeding.tick(injury, thirst, 1.0);

        assertEquals(1.0, removed, EPS, "the body still loses the litre, from wherever it can");
        assertEquals(0.0, thirst.getVascular(), EPS);
        assertEquals(36.0, thirst.getTissue(), EPS, "the loss falls through to the reservoir");
    }

    @Test
    @DisplayName("a bleed cannot empty a body past zero")
    void drainClampsAtAnEmptyBody() {
        Injury injury = new Injury();
        injury.get(BodyRegion.CHEST).setBleeding(1.0f);
        Thirst thirst = new Thirst();
        thirst.setState(new BodyVolumes.State(0.1, 0.1, 0.2));

        double removed = Bleeding.tick(injury, thirst, 5.0);

        assertEquals(0.2, removed, 1.0E-9, "only the 0.2 L the body held can leave");
        assertEquals(0.0, thirst.getVascular(), EPS);
        assertEquals(0.0, thirst.getTissue(), EPS);
    }

    @Test
    @DisplayName("no bleeding and no rate are both a no-op")
    void noBleedOrNoRateDoesNothing() {
        Injury dry = new Injury();
        Thirst thirst = new Thirst();
        assertEquals(0.0, Bleeding.tick(dry, thirst, 1.0), EPS);
        assertEquals(5.0, thirst.getVascular(), EPS);

        Injury wet = new Injury();
        wet.get(BodyRegion.CHEST).setBleeding(1.0f);
        Thirst thirst2 = new Thirst();
        assertEquals(0.0, Bleeding.tick(wet, thirst2, 0.0), EPS);
        assertEquals(5.0, thirst2.getVascular(), EPS, "a disabled bleed rate loses nothing");
    }

    @Test
    @DisplayName("addBleeding escalates and saturates at 1")
    void addBleedingEscalatesAndSaturates() {
        Injury injury = new Injury();
        Injury.RegionState arm = injury.get(BodyRegion.LEFT_ARM);

        arm.addBleeding(0.4f);
        assertEquals(0.4f, arm.getBleeding(), 1.0E-6f);
        arm.addBleeding(0.4f);
        assertEquals(0.8f, arm.getBleeding(), 1.0E-6f);
        arm.addBleeding(0.9f);
        assertEquals(1.0f, arm.getBleeding(), 1.0E-6f, "bleeding saturates at fully open");

        arm.setBleeding(-1f);
        assertEquals(0.0f, arm.getBleeding(), 1.0E-6f, "clamped at zero");
        assertFalse(arm.isBleeding());

        arm.setBleeding(0.3f);
        assertTrue(arm.isBleeding());
    }

    // ---- occult severity: the bleed that has no wound to see ----

    @Test
    @DisplayName("an external cut drains the body but presents no occult bleed")
    void aVisibleCutIsNotOccult() {
        Injury injury = new Injury();
        BodyDamage.apply(injury, BodyRegion.LEFT_ARM, 1f,
                DamageProfile.of(WoundType.CUT, 1.0f, "t")); // bleed 0.4

        assertEquals(0.0, Bleeding.occultSeverity(injury), EPS,
                "a cut bleeds out of a wound the player can see, so it is not the hidden kind");
        assertTrue(Bleeding.lossPerTick(injury, 1.0) > 0.0,
                "but it still leaves the body — the volume drain reads the whole bleed");
    }

    @Test
    @DisplayName("an internal bleed is occult, and still drains")
    void anInternalBleedIsOccultAndDrains() {
        Injury injury = new Injury();
        // Half the chest's pool: severity exactly 0.5, whatever the pool's calibration.
        BodyDamage.apply(injury, BodyRegion.CHEST, injury.get(BodyRegion.CHEST).getMaxHealth() / 2f,
                DamageProfile.of(WoundType.INTERNAL, 1.0f, "t")); // 0.5 severity * 1.0

        assertEquals(0.5, Bleeding.occultSeverity(injury), EPS,
                "the presentation figure is the inward part of the bleed");
        assertEquals(0.5, Bleeding.lossPerTick(injury, 1.0), EPS,
                "the body cannot tell where its blood went, so the whole bleed still drains");
    }

    @Test
    @DisplayName("occult severity saturates at 1, it is a presentation not a count")
    void occultSeveritySaturatesAtOne() {
        Injury injury = new Injury();
        // Two inward bleeds on limbs — a full pool's worth (severity 1.0) plus half of
        // another (0.5). Sum 1.5, presented as 1.0. Limbs rather than the chest so the
        // setup is not itself lethal; saturation is about presentation, not death.
        BodyDamage.apply(injury, BodyRegion.LEFT_LEG, injury.get(BodyRegion.LEFT_LEG).getMaxHealth(),
                DamageProfile.of(WoundType.INTERNAL, 1.0f, "t"));
        BodyDamage.apply(injury, BodyRegion.RIGHT_LEG, injury.get(BodyRegion.RIGHT_LEG).getMaxHealth() / 2f,
                DamageProfile.of(WoundType.INTERNAL, 1.0f, "t"));

        assertEquals(1.0, Bleeding.occultSeverity(injury), EPS,
                "a body with more than one inward bleed reads as bad as one, not worse");
    }

    @Test
    @DisplayName("a clean body feels no occult bleed at all")
    void noInternalBleedIsNoOccultSeverity() {
        assertEquals(0.0, Bleeding.occultSeverity(new Injury()), EPS);
    }

    @Test
    @DisplayName("anticoagulated blood drains 1.5x, external and occult alike")
    void anticoagulatedBleedDrainsFaster() {
        Injury injury = new Injury();
        // Half the chest's pool: severity exactly 0.5, whatever the pool's calibration.
        BodyDamage.apply(injury, BodyRegion.CHEST, injury.get(BodyRegion.CHEST).getMaxHealth() / 2f,
                DamageProfile.of(WoundType.INTERNAL, 1.0f, "t")); // 0.5 severity * 1.0
        double sober = Bleeding.lossPerTick(injury, 1.0);

        WoundCare.applyAnticoagulant(injury);

        assertEquals(WoundCare.ANTICOAGULANT_BLEED_FACTOR,
                Bleeding.lossPerTick(injury, 1.0) / sober, 1.0E-9,
                "the factor hits the drain itself, so every region's bleed scales");
        assertEquals(0.5, Bleeding.occultSeverity(injury), EPS,
                "the presentation figure is the wound's own severity, NOT multiplied — the drug changes how fast blood leaves, not what shows on the surface");
    }

    // ---- enableInternalBleeding off: the occult half contributes nothing ----

    @Test
    @DisplayName("internal off: an inward-only bleed drains nothing, anticoagulant or not")
    void internalOffOccultDrainsNothing() {
        Injury injury = new Injury();
        // Half the chest's pool: severity exactly 0.5, whatever the pool's calibration.
        BodyDamage.apply(injury, BodyRegion.CHEST, injury.get(BodyRegion.CHEST).getMaxHealth() / 2f,
                DamageProfile.of(WoundType.INTERNAL, 1.0f, "t"));
        WoundCare.applyAnticoagulant(injury);

        assertEquals(0.0, Bleeding.lossPerTick(injury, 1.0, false), EPS,
                "off — the occult share of the drain does not exist, even at 1.5x");
        assertEquals(0.75, Bleeding.lossPerTick(injury, 1.0, true), 1.0E-6,
                "on — the default — drains 0.5 x 1.5 as before");
        assertEquals(0.0, Bleeding.occultSeverity(injury, false), EPS,
                "off — the presentation figure is zero, so the pain icon stays dark");
        assertTrue(Bleeding.occultSeverity(injury, true) > 0.0);
    }

    @Test
    @DisplayName("internal off: a body with both an open wound and inward bleeds drains only the open one")
    void internalOffMixedBodyDrainsOnlyTheOpenWound() {
        Injury injury = new Injury();
        BodyDamage.apply(injury, BodyRegion.LEFT_ARM, 1f,
                DamageProfile.of(WoundType.CUT, 1.0f, "t"));
        BodyDamage.apply(injury, BodyRegion.CHEST, injury.get(BodyRegion.CHEST).getMaxHealth() / 2f,
                DamageProfile.of(WoundType.INTERNAL, 1.0f, "t"));

        double withInternal = Bleeding.lossPerTick(injury, 1.0, true);
        double withoutInternal = Bleeding.lossPerTick(injury, 1.0, false);

        assertEquals(withInternal - 0.5, withoutInternal, 1.0E-6,
                "the switch removes exactly the occult share, and keeps the open wound's drain");
    }

    @Test
    @DisplayName("internal off: an inward-only bleed leaves the body's water untouched")
    void internalOffTickRemovesNothing() {
        Injury injury = new Injury();
        BodyDamage.apply(injury, BodyRegion.CHEST, injury.get(BodyRegion.CHEST).getMaxHealth() / 2f,
                DamageProfile.of(WoundType.INTERNAL, 1.0f, "t"));
        Thirst thirst = new Thirst();

        double removed = Bleeding.tick(injury, thirst, 1.0, false);

        assertEquals(0.0, removed, EPS);
        assertEquals(5.0, thirst.getVascular(), EPS,
                "off — the compartments must not move at all");
    }
}
