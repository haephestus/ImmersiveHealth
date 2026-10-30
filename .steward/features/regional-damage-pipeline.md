# Feature: Regional Damage Pipeline

> Phase: core feature
> Status: done
> Created: 2026-09-29

## Goals
- [x] All damage to a player is intercepted at `LivingDamageEvent` (**not** `LivingHurtEvent` — D-014), routed into a `BodyRegion`, and vanilla is neutralised
- [x] Hit location resolved by raycast from attacker to victim, with a fallback for non-positional sources
- [x] `setHealth`/`heal` write-back produces the aggregate so the vanilla bar reads `sum(region health)` — both directions are live: damage via `syncAggregate`, healing via the nutrition tick (`TissueRepair.healPass` → `BodyMirror.syncAggregate`)
- [x] Vital region at 0 -> death; non-vital at 0 -> fracture, not death
- [x] Projectile and indirect sources raycast from the projectile, not the shooter
- [x] `IS_FREEZING` stacks into `FROSTBITE` through a persisted per-region cold accumulator
- [x] `IS_LIGHTNING` applies burn + neurological in one hit (`DamageProfile` carries a wound set)

## Scope
- In: the damage path, hit location, aggregate write-back, death and fracture transitions.
- Out: wound typing (next feature), bleeding, healing rates.

## Dependencies
- Blocks: [[injury-types-and-bleeding]], [[nutrition-and-healing]], [[physical-development]].

## IMPLEMENTED (2026-09-29) — with two corrections
Built and compiling. See D-014 and D-015 for the corrections the build forced.

- `sim/DamageProfile` — immutable, knows no Minecraft types
- `sim/BodyDamage` — applies a profile to a region, decides lethal vs fracture
- `damage/HitLocationResolver` — raycast/proximity hit location, box-proportion mapping
- `damage/DamageSourceClassifier` — the 4-rung cascade
- `events/DamageEvents` — LivingDamageEvent interception, lethal hand-off, aggregate sync

**Tested:** 18 JUnit tests, all passing (`./gradlew test`). The sim layer is free of
Minecraft runtime state precisely so this is possible without launching the game.

**BUG FOUND AND FIXED by the tests:** `Injury.saveNBTData` wrote each region into
`root.getCompound(name)` and discarded the result — `getCompound` on a missing key
returns a *detached* tag that is never inserted into the parent. Every player's entire
injury state was being thrown away on save. The todo had "NBT round-trip verified"
ticked; it was not, and now it is.

## RESOLVED — was the 40 HP blocker, see D-013 / D-016
The region shares used to total 40 HP, which made the vanilla bar read half-full. The
user settled on **HEAD 4, CHEST 6, four limbs at 2.5** = 20 HP total, a destroyed limb
leaving 17.5. `aggregateTotalIsPinned` asserts 20 and `destroyedLimbLeavesSeventeenAndAHalf`
asserts 17.5, so neither figure can drift again.

## Notes
### Architecture decision: aggregate mirror, not vanilla-as-truth
Vanilla health is NOT the source of truth. It is recomputed from the sum of region health
and written back purely as a presentation value, so other mods and the HUD still read
something sane. Design: head 4, chest 6, 2.5 each limb.

Consequence that must be handled: with the aggregate, ANY damaged region makes `health < maxHealth`, which is exactly vanilla natural-regeneration's trigger condition (`foodLevel >= 18 && saturation == foodLevel`). The suppression of food healing and natural regen is therefore **not free** — it is a separate, required mechanism. See [[decisions]] for the `LivingHealEvent` design that handles it.

### Hit location
Melee casts the attacker's look ray at the target AABB; projectiles use their own
position via `getDirectEntity()` (not `getEntity()`, which is the shooter); falls route
to a leg explicitly. Sources with no meaningful origin (void, starvation, drowning) take
CHEST, the documented "unmeasurable damage is still lethal" default. Config override per
damage id remains the escape hatch.

The eye-position shortcut that was here first was wrong — it mapped the attacker's eye
*height* onto the victim's box, so every sword fight landed on the head. See D-018.

### Freezing and lightning
Freezing **stacks**: `DamageProfile.cold(...)` banks exposure on the region and crossing
`BodyDamage.FROSTBITE_THRESHOLD` leaves a `FROSTBITE` wound. The accumulator is a real
NBT field so it survives a reload. Lightning applies **two** wounds at once (burn +
neurological), which is why `DamageProfile` carries a set rather than a single wound.
See D-017. The gameplay *effects* of a neurological injury are deliberately out of scope
here and belong to physical-development.

### Death
`HEAD` or `CHEST` at 0 -> `setHealth(0)` and vanilla death handling runs. A limb at 0 must NOT kill: it transitions to fracture, contributes 0 to the aggregate, and applies its own penalty (see [[physical-development]]).