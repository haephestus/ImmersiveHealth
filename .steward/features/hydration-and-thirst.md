# Feature: Hydration & Thirst

> Phase: features
> Status: in_progress
> Created: 2026-10-09
> Files: `sim/Hydration.java`, `capabilities/Thirst.java`, `events/ThirstEvents.java`, `client/ThirstHudOverlay.java`, `config/IHConfig.java`

## Goals
- [x] **Hydration is total body water** (ICF + ECF + plasma): slow, and homeostatic — loss slows
      as the reservoir empties (ADH concentrates urine), because a hydrated body defends itself.
- [x] **Thirst is its own fast, small pool** — a separate reservoir from hydration. Drinking fills
      it quickly; it **percolates into hydration** on a slower cycle. It is *not* relaxed by rest.
- [x] **Hydration deficit drives the thirst signal** (rising osmolality), tempered by the fast
      pool's immediate relief — which is why a drink quenches in seconds while rehydration takes
      longer.
- [x] **Rest does not cure thirst at all.** Nothing but drinking moves it.
- [ ] Absorption into hydration is hydration/osmolality-driven. **Electrolyte (sodium/potassium)
      and glucose modulation is DEFERRED to a follow-up** — this slice uses hydration deficit only.
- [x] The HUD shows the fast pool / drive; the reservoir belongs on the nutrition panel `MOISTURE`
      row.

## Scope
- In: the two-pool water model, the thirst pool→hydration transfer, the symptom ladder, and the
  drink/open-water paths.
- Out: electrolyte/ORS absorption depth (deferred, explicitly); the disease exposure path, which is
  already shipped (D-048).

## Dependencies
- Requires: none. Touches `DrinkEffects` and the `Thirst` capability. Reads the same `Micronutrients`
  sodium/potassium stores later, when electrolytes land.

## Schedule
- Start: 2026-10-09
- Due: —

## Notes
### Settled model (2026-10-09)
- **Hydration (TBW):** slow tank. Drained by activity (sweat) + baseline loss, with the baseline
  loss decreasing as hydration falls (homeostasis).
- **Thirst (fast pool):** filled by drinking; drained each tick by percolation into hydration.
- **Drive/symptom:** a *consequence* of hydration deficit. The fast pool provides the immediate
  relief: a drink drops the drive almost at once (oropharyngeal/gastric stretch) while hydration
  climbs slowly underneath. Neither is reduced by rest.

This is the user's "fast cycle of drinking / slow homeostatic cycle": the thirst pool is the fast
loop that pours into the slow loop (body water maintained across ICF/ECF/plasma).

### Why the shipped model is wrong
`sim/Hydration` currently relaxes the drive toward a target dominated by *current activity*
(`thirstActivityGain = 0.55`, `thirstRelaxRate = 0.01` → τ ≈ 5 s), with the reservoir deficit a
weak floor. The visible bar therefore reports what you did five seconds ago: fight/sprint crosses
the dry-throat threshold in ~5 s, while the reservoir takes ~7–11 min to reach the same deficit.
The `<1.0f` attack-strength fix already in the tree removed the *permanent*-fighting form of the
bug, but the structure still snaps. The rewrite makes the reservoir the driver and removes the
rest term entirely.

### Open
- Percolation rate shape (per-tick absorption from the fast pool into hydration) and whether it
  saturates.
- Whether the thirst pool has a max (a "full stomach of water") beyond which drinking is refused.
- Electrolyte/glucose absorption factors — explicitly the next slice.
