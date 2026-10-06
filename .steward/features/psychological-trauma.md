# Feature: Psychological Trauma

> Phase: features
> Status: todo
> Created: 2026-09-29

## Goals
- [ ] `Trauma` capability with a bounded severity value
- [ ] Severity increases on each death by a configurable amount
- [ ] Severity DECAYS while the player lives well — this is not optional, see Notes
- [ ] Effects scale with severity, not as a binary flag
- [ ] Trauma is per-player and persists across respawns and across dimensions
- [ ] Gated on `enableTrauma`

## Scope
- In: the counter, its decay, and its couplings to stamina/endurance/healing/sleep.
- Out: any psychological *content* (voice lines, cinematics, dreams).

## Dependencies
- Requires: [[injury-data-model]] (new capability). Reads [[physical-development]] for decay-rate scaling.

## Notes
### This is the one stat in the mod that is not physiology
Everything else is a property of a body that respawns fresh. Trauma persists through
respawn, so it is a property of the *mind*, attached to a body that gets rebuilt. That
is a deliberate departure from the realism thesis and it should stay visibly separate —
its own capability, its own HUD line, its own name — rather than being folded into the
body model where it would quietly break the "the body resets" rule.

### Decay is mandatory, not a nice-to-have
A counter that only ratchets upward is a death spiral: die once, fight worse, die more,
fight worse. Every serious player will hit a floor they cannot climb out of, and the
mod's own thesis (healing is slow but real, nutrition matters, rest matters) gets
contradicted by an irreversible stat.

Proposed decay: severity falls slowly while alive, and faster when the player is
well-nourished and sleeping well. That reuses the existing sleep-quality and nutrition
models rather than inventing a new currency — being genuinely taken care of is the way
back. Bound it hard (0..100) and never let it go negative.

### Effect candidates — NEEDS USER PICK
Roughly physiological-first, deliberately not a debuff soup:
- **max endurance reduced** — the capacity is trained away, not the will
- **slower healing** — cortisol genuinely delays tissue repair, and it compounds with
  the nutrition gate in [[nutrition-and-healing]]
- **worse sleep quality** — nightmares, so rest recovery is less effective
- **slower stamina regen** — the same channels as musculature fatigue
- at high severity only: panic responses, reduced damage output

Pick which of these actually land. Do not ship all five by default; the last one is a
combat penalty and will read as "the game got harder", not as psychology.
