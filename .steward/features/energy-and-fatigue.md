# Feature: Energy & Fatigue

> Phase: features
> Status: done
> Created: 2026-10-09
> Files: `sim/Kinesis.java`, `capabilities/Stamina.java`, `capabilities/Endurance.java`, `capabilities/Musculature.java`, `physiology/ConditionTracker.java`, `events/KinesisEvents.java`, `events/CombatEvents.java`, `compat/parcool/ParCoolActionHandler.java`, `config/IHConfig.java`

## Goals
- [x] **Stamina** is the fast anaerobic pool (glucose-fed): explosive work only, and it is what
      allows *true* sprint speed.
- [x] **Endurance** is the slow aerobic reserve (fat-fed, beta-oxidation): carries sub-maximal
      work. Its capacity scales with conditioning from ~10 min to ~one Better Days day of
      continuous jog, with a **hard upper bound** no fitness can pass.
- [x] **Speed is the readout of which fuel is active**, not a potion icon:
      anaerobic → full sprint; aerobic → jog (≈ −15% at unfit, easing toward ≈ −3% at elite);
      both empty → exhausted (0.70 speed modifier, replacing the old Slowness potion).
- [x] **Recovery is additive, never gated.** Stamina regens from rest **+ water + glucose**;
      endurance from rest **+ eating + sleeping well**. No single one is a blocker.
- [x] **Central `Fatigue`** is its own body-wide system: a debuff that accumulates from sleep
      debt, insufficient rest, dehydration and sustained exertion, and does not clear by simply
      standing still.
- [x] `Musculature` per-group conditioning trains by use and decays by disuse; **running reads
      `CHEST` + `LEGS`**.
- [x] One shared drain helper replaces the three `drainStaminaThenEndurance` copies
      (`KinesisEvents`, `CombatEvents`, `ParCoolActionHandler`) — they currently disagree on the
      spill ratio.

## Scope
- In: the two fuel pools, their recovery, conditioning/training, central fatigue, speed tiering,
  and every consumer (movement, combat, parkour).
- Out: skeleton/age ([[features/physical-development]]); musculature→melee damage (that is the
  strength half of physical-development); electrolyte modulation of recovery
  ([[features/hydration-and-thirst]], deferred).

## Dependencies
- Requires: none hard. Reads `Nutrition.carbohydrate` / `Nutrition.fat` (both already exist, as
  does `Nutrition.FAT_QUICK_ENERGY_EFFICIENCY = 0.25` — the "fat produces less power" number) and
  `Musculature` conditioning. Feeds [[features/physical-development]].

## Schedule
- Start: 2026-10-09
- Due: —

## Notes
### Settled model (2026-10-09)
The shipped architecture treats endurance as a spill bucket behind stamina, and the spill rule
disagrees across its three copies (`enduranceSpillRatio = 0.4` only in `KinesisEvents`; full
overflow in `CombatEvents` and `ParCoolActionHandler`). The settled model keeps the **sequential**
drain (stamina first, overflow to endurance — endurance is not drained directly by movement) but:

- **Anaerobic (stamina):** short bursts; explosive movements (sprint, jump, combat, parkour) draw
  it. Full sprint speed while available.
- **Aerobic (endurance):** tapped once stamina is dry. The player can still move, but the
  *ceiling* drops to a jog. Fuelled by fat (beta-oxidation).
- The two are **not** a strict on/off handoff — aerobic metabolism always contributes. This is a
  *dominant-fuel / ceiling* model, not a binary switch. Recorded so the simplification is honest.

### Endurance has a hard cap — do not let it become overpowered
Even the most trained human cannot jog indefinitely. The limiters, all of which apply regardless
of fitness: glycogen depletion (~90–120 min real, compressed in game), musculoskeletal stress
(tendons/joints adapt slowly — overuse injury risk on sudden ramp), hydration/electrolyte loss, and
central/mental fatigue. Consequences for the model:
- Fitness moves the endurance *duration* between its two configured endpoints but never past
  `enduranceMaxSeconds`.
- **Refuelling mid-run extends the tank**: carbohydrate + water during the jog refill endurance.
  This is the lever that makes "how far can I go" a supply decision, not just a stats check.

### Speed tiering
Applied as a `MOVEMENT_SPEED` attribute modifier, not `MobEffects.MOVEMENT_SLOWDOWN` (precise, no
icon, no particle noise). Values live in config; the *shape* is: anaerobic 1.0, aerobic
`lerp(0.85, 0.97, conditioning)`, depleted 0.70. The aerobic floor is deliberately < 1.0 even at
elite: fat oxidation cannot match glycolysis for peak power, which is the whole reason the jog is
a jog.

### Central fatigue (resolves the `ConditionTracker` overlap)
`ConditionTracker` currently carries a body-wide `fatigue` bucket (minutes) *and* the
`physical-development` spec puts fatigue inside `Musculature` (per-group). That is two fatigue
meters with different scopes. Settlement: fatigue is **central and body-wide**, its own system,
drawn from sleep/rest/hydration/exertion debt, and applies a debuff; `Musculature` owns
**conditioning/strength only** (local adaptation), not fatigue. `ConditionTracker.breathDebt`
(fast, seconds) stays as acute oxygen debt. The old `ConditionTracker.fatigue` is replaced by the
central system.

### Open
- Training rates: how many game-days of jogging to move conditioning 0→1, and the decay half-life.
- Whether the anaerobic pool should be a *derived* read of `Nutrition.carbohydrate` or a separate
  stamina pool that carbohydrate feeds (current plan: separate pool, carbohydrate is one
  additive recovery contribution).
