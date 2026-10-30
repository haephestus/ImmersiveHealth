# Feature: Injury Data Model

> Phase: foundation
> Status: todo
> Created: 2026-09-29T14:39:17.445401+00:00
> Files: src/main/java/com/haephestus/immersiveHealth/capabilities/BodyRegion.java, capabilities/Injury.java, capabilities/InjuryProvider.java, config/IHConfig.java

## Goals
- [x] `BodyRegion` enum exists with exactly 6 regions and carries its own health share (4/6/2.5 x4 = 20, D-016)
- [x] `Injury` capability holds per-region `(current, max, fracture, woundFlags, coldExposure)` and is registered + attached to `Player`
- [x] NBT round-trips (serialize -> deserialize -> identical values)
- [x] `PlayerEvent.Clone` handles state on death (config-driven reset, D-006/D-009); `PlayerLoggedOutEvent` is NOT needed because state lives on the capability with no static per-player map
- [x] Gated behind `enableInjuries` in `IHConfig`
- [x] Dead `physiology/kinesis/**` scaffolding deleted; `StaminaHandler`/`EnduranceHandler` reduced to plain value holders or replaced
- [x] `KinesisModifiers` stops claiming a single seam is sufficient

## Scope
- In: data model, persistence, lifecycle, config, and the deletion of the duplicate implementation.
- Out: any damage interception, hit-location resolution, healing, or bleeding. This phase stores state and nothing else moves it.

## Dependencies
- None. This is the first thing built.
- Blocks: [[regional-damage-pipeline]], and through it everything else.

## Schedule
- Start: 2026-09-29
- Due: —

## Notes
### Health partition (6 regions, 20 total)
| region | HP | hearts | vital |
|---|---|---|---|
| HEAD | 4.0 | 2.0 | yes |
| CHEST | 6.0 | 3.0 | yes |
| LEFT_ARM | 2.5 | 1.25 | no |
| RIGHT_ARM | 2.5 | 1.25 | no |
| LEFT_LEG | 2.5 | 1.25 | no |
| RIGHT_LEG | 2.5 | 1.25 | no |

`BodyRegion` carries HP directly (4/6/2.5 x4 = 20, D-016). 1 heart = 2 HP, so the hearts
column is the display conversion, not a stored value. (This table previously read 10/10/5,
the pre-D-013 40-HP shares; corrected 2026-10-10 to match the code.)

### Resolution of the open "legs capped at 4/8" question
Reading: a limb at 0 contributes 0 to the vanilla aggregate, so one destroyed limb puts vanilla at a 17.5 cap (20 - 2.5). A fracture is that state. A *sprain* is a separate, non-zero wound flag on the leg that does not zero the limb — it gates recovery rate and movement. Flagged to user for confirmation.

Feet are NOT separate regions. "Sprained ankle" is a wound location inside LEFT_LEG/RIGHT_LEG, tracked in `woundFlags` / a wound-location field, not a health pool. Confirmed reading; 6 regions not 8.

### Why the dead code has to go first
`physiology/kinesis/**` is 572 lines that nothing constructs. `KinesisHandler` is never instantiated, `ExhaustionHandler` is a stub with a `// TODO: Im` body, and `StaminaHandler` is simultaneously a live value holder (used by the `Stamina` capability) and a dead gameplay class containing `CrouchingState()` which *adds* 2.0 stamina. Leaving it in place while adding a second, real body model guarantees the two diverge. See [[decisions]].

### Stale doc
`docs/P_HYSIOLOGY_PLAN.md` asserts "they plug in through one seam: KinesisModifiers, the tick loop never changes." True for musculature; false for wounds, nutrition, age, and atmosphere. That file is pre-doctrine and is NOT phase truth. Phase truth is the daemon. The file's central claim must not be relied on — it is being replaced by vault decisions rather than edited in place.
