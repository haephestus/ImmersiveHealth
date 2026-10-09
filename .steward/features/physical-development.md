# Feature: Physical Development (Musculature, Skeleton, Age)

> Phase: features
> Status: in_progress
> Created: 2026-09-29
> Files: `capabilities/Musculature.java`, `capabilities/Skeleton.java`, `physiology/KinesisModifiers.java`, `events/CombatEvents.java`, `config/IHConfig.java`

## Goals
- [x] `Musculature` capability, per-group: `CHEST`, `LEGS`, `CORE`, `ARMS` — **conditioning +
      strength**, not a scalar. (Fatigue is NOT here; it is central, see
      [[features/energy-and-fatigue]].)
- [ ] `Skeleton` capability: bone density, matures with age, gates fracture chance
- [ ] Age is **config-driven, not a capability** (no in-game aging unless explicitly requested later)
- [ ] Exercising grows the muscle group actually used, and raises injury resistance
- [ ] Musculature feeds BOTH stamina drain efficiency and melee attack damage
- [x] Running endurance scales with `CHEST` + `LEGS` conditioning, per [[features/energy-and-fatigue]]
- [ ] `CombatEvents` coupling becomes bidirectional (currently it only ever reduces damage)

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

- [ ] `absorptionCapacity(region) = base + f(musculature)`, clamped to a config cap
- [ ] Damage absorbed this way still leaves a bruise on the region
- [ ] Absorption is consumed before region health, and the pool regenerates slowly

**Open question:** should absorbed damage leave a visible contusion (bruise wound) on
the region, or should absorption be completely silent? The user described absorption as
"resistant to damage", which supports the silent reading; physiologically a contusion is
closer to the truth. Cheap to make it a config toggle either way.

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
`CombatEvents` currently only reduces damage when exhausted. Making arm musculature scale attack damage means that class gains a second, additive input, and exhaustion interacts with it. Not a config change.
