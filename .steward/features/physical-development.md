# Feature: Physical Development (Musculature, Skeleton, Age)

> Phase: features
> Status: todo
> Created: 2026-09-29

## Goals
- [ ] `Musculature` capability, per-group: `ARMS`, `LEGS`, `CORE` — conditioning + fatigue, not a scalar
- [ ] `Skeleton` capability: bone density, matures with age, gates fracture chance
- [ ] Age is **config-driven, not a capability** (no in-game aging unless explicitly requested later)
- [ ] Exercising grows the muscle group actually used, and raises injury resistance
- [ ] Musculature feeds BOTH stamina drain efficiency and melee attack damage
- [ ] `CombatEvents` coupling becomes bidirectional (currently it only ever reduces damage)

## Scope
- In: the three slow-moving stats, their progression, and their consumers.
- Out: bone fracture generation logic (that is [[injury-types-and-bleeding]]).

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
### Age is config, per explicit user instruction
User asked for age to be a toggleable config value, so it is a static scalar read at the point of use — no capability, no per-player persistence. If in-game aging over real time is ever wanted, that is a new capability and a new decision, not a config tweak.

Age gates: achievable musculature (cap), fracture chance, and regen rate.

### This is one system, not three capabilities
Musculature, skeleton and age all move on the order of game-days and gate each other, so they are designed together even though two of them persist per player.

Musculature is per-group because arms and legs develop independently and the user wants arm strength and leg strength to diverge. This is the one case that does NOT fit the pre-existing `KinesisModifiers` seam cleanly, because that seam returns a single `double` for stamina drain and is shared by all groups.

### The musculature -> attack damage coupling is a real change
`CombatEvents` currently only reduces damage when exhausted. Making arm musculature scale attack damage means that class gains a second, additive input, and exhaustion interacts with it. Not a config change.
