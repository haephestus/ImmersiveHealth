# Feature: Physical Development (Musculature, Skeleton, Age)

> Phase: features
> Status: done
> Created: 2026-09-29
> Files: `capabilities/Musculature.java`, `capabilities/Skeleton.java`, `physiology/KinesisModifiers.java`, `events/CombatEvents.java`, `config/IHConfig.java`

## Goals
- [x] `Musculature` capability, per-group: `CHEST`, `LEGS`, `CORE`, `ARMS` — **conditioning + strength**, not a scalar. (Fatigue is NOT here; it is central, see [[features/energy-and-fatigue]].)
- [x] `Skeleton`: **resolved by transfer, not built here.** "Gates fracture chance" belongs to [[injury-types-and-bleeding]] — this spec's own Scope already says fracture generation is out — so there is no `Skeleton` capability. With the fracture read gone it would have no consumer, and an unread capability is the dead scaffolding Phase 1 deleted. Built there, if that feature ever wants a bone-density caller.
- [x] Age is **config-driven, not a capability** (no in-game aging unless explicitly requested later) — `physicalDevelopment.enableAge` + `ageYears`, read through `sim.Age`; it gates the musculature ceiling and the absorption-regen rate.
- [x] Exercising grows the muscle group actually used, and raises injury resistance — growth is `KinesisEvents` (CHEST/LEGS conditioning) and `CombatEvents` (ARMS strength); injury resistance is `sim.Absorption` (D-066).
- [x] Musculature feeds BOTH stamina drain efficiency and melee attack damage — drain efficiency is `sim.Kinesis.drainEfficiency` (untrained = 1.0, elite = 0.6); melee is `sim.CombatForce` with `physicalDevelopment.strengthDamageBonus`.
- [x] Running endurance scales with `CHEST` + `LEGS` conditioning, per [[features/energy-and-fatigue]].
- [x] `CombatEvents` coupling becomes bidirectional — it now reads strength back as well as training it, and the exhausted penalty still composes multiplicatively.

## Scope
- In: the three slow-moving stats, their progression, and their consumers.
- Out: bone fracture generation logic (that is [[injury-types-and-bleeding]]); the fuel/speed/fatigue
  model itself (that is [[features/energy-and-fatigue]]).

## Dependencies
- Requires: [[injury-data-model]]. Feeds stamina via the existing `KinesisModifiers` seam.

## Absorption — SETTLED
Absorption **exists** and is the main reward for training a region. It is not a
vanilla-style flat buff:

- Capacity is a function of that region's musculature, plus a hard cap.
- The cap is the point. Uncapped, a sufficiently trained limb trivialises damage, and
  "crazy levels of absorption are a no go" — the whole premise of the mod is that
  damage means something.
- Absorbed damage is *not* damage immunity. A limb that soaks up a hit without losing
  health should still log a contusion, because muscular toughness is resilience, not
  invulnerability. Open question below.

- [x] `absorptionCapacity(region) = base + f(musculature)`, clamped to a config cap
- [ ] Damage absorbed this way still leaves a bruise on the region
- [x] Absorption is consumed before region health, and the pool regenerates slowly

**Open question:** should absorbed damage leave a visible contusion (bruise wound) on
the region, or should absorption be completely silent? The user described absorption as
"resistant to damage", which supports the silent reading; physiologically a contusion is
closer to the truth. Cheap to make it a config toggle either way.

**Implemented as silent (D-066).** The measurement a contusion would need — how much was soaked, on
which region — is still available at the call site, so this stays a caller's choice rather than
something baked into the pool. `WoundType.BLUNT` is documented as "crushing / contusion", so a bruise
would need no new vocabulary.

## Notes
### Groups were widened to include CHEST (2026-10-09)
The original spec had `ARMS`, `LEGS`, `CORE`. Locomotion conditioning is a **chest + legs** story
(chest fitness and leg fitness are the primary limiters of continuous running), and melee needs
`ARMS`. So the group set is `CHEST`, `LEGS`, `CORE`, `ARMS`. `CORE` remains for stability; nothing
reads it yet. This is a spec change recorded here rather than in a decision because it does not
reopen a settled architecture question — it adds a group.

### Fatigue moved out to [[features/energy-and-fatigue]]
This spec originally put "conditioning + fatigue" on each muscle group. That collided with the
body-wide fatigue bucket in `ConditionTracker`. Settlement: `Musculature` owns **conditioning and
strength** (local adaptation) only; fatigue is a **central, body-wide** system in
[[features/energy-and-fatigue]].

### Age is config, per explicit user instruction
User asked for age to be a toggleable config value, so it is a static scalar read at the point of use — no capability, no per-player persistence. If in-game aging over real time is ever wanted, that is a new capability and a new decision, not a config tweak.

Age gates: achievable musculature (cap), fracture chance, and regen rate.

### This is one system, not three capabilities
Musculature, skeleton and age all move on the order of game-days and gate each other, so they are designed together even though two of them persist per player.

Musculature is per-group because arms and legs develop independently and the user wants arm strength and leg strength to diverge. This is the one case that does NOT fit the pre-existing `KinesisModifiers` seam cleanly, because that seam returns a single `double` for stamina drain and is shared by all groups.
### The musculature -> attack damage coupling is a real change
`CombatEvents` currently only reduces damage when exhausted. Making arm musculature scale attack
damage means that class gains a second, additive input, and exhaustion interacts with it. Not a config change.

Landed: the second input is `sim.CombatForce` (pure, unit-tested) reading
`Musculature.meleeStrength()`, with `physicalDevelopment.strengthDamageBonus` (default 0.5) and the
baseline-unchanged rule — zero strength swings for exactly vanilla damage. The coupling is melee
only: an arrow's `getDirectEntity` is the arrow, not the shooter, so ARMS training is now earned by
swinging rather than by shooting, and the strength bonus is not applied to a projectile at all.

### The "gates fracture chance" clause was transferred, not built (2026-10-14)
The Skeleton goal could not be built as written without reopening settled work. The user's ruling:
**fracture chance is [[injury-types-and-bleeding]]'s problem.** That is also what this spec's own
Scope already said ("Out: bone fracture generation logic"), so the goal is closed as a scope
transfer rather than a build. The reasoning, kept because it is why the transfer is the cheap
option rather than a punt:

1. **This spec's own Scope says it is out.** A skeleton that decides *whether a limb breaks* is
   fracture generation, which this feature explicitly hands to another spec.
2. **That other spec has no open item for it**, and documents the rule as the ordinary one:
   `BodyDamage.apply` at zero.
3. **A delivered phase DoD assumes determinism.** Phase 2's DoD is "vital region at 0 -> death;
   non-vital at 0 -> fracture, not death", and D-059 reasons about "the fracture stays a clean
   binary". A *chance* to fracture on a limb at 0 would make the second half probabilistic and
   reopen both.

No `Skeleton` capability is built. With the fracture read gone it would have no consumer at all,
and an unread capability is the dead scaffolding Phase 1 deleted. If `injury-types-and-bleeding`
wants a bone-density read, the capability is built *there*, when it has a caller.

### Age is the ceiling and the refill rate (2026-10-14)
Age gates what it can now that the fracture gate is gone: the **musculature ceiling** and the
**absorption-regen rate**, both from the pure `sim.Age`.

- The ceiling is a **cap on potential, never a grant**: training still starts at zero, and a young
  body is only allowed to earn more, not given more. It is enforced at the write
  (`Musculature#train(..., ceiling)`) *and* by `Musculature#cap`, because the ceiling is
  config-driven and can fall between sessions — a body trained to full under `ageYears=30` is above
  the ceiling the moment the config says 60, and strength does not decay on its own.
- The regen factor scales the **rate, never the ceiling**: an old body still banks the pool its
  musculature justifies, it just takes longer to get it back.
- **Anchored so the default changes nothing.** The default age, 30, is inside the peak window
  (18-40) where both factors are exactly 1.0; `enableAge=false` forces 1.0 everywhere. Aging is a
  switch a world turns on, never a penalty applied to everyone by default.
- Both floors are reached exactly at the top of the config range, so neither is decorative.
