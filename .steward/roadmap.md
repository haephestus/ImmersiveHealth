# ImmersiveHealth — Roadmap

Full physiological simulation. Vanilla's single 0-20 health float is replaced by a
six-region body; everything else (nutrition, bleeding, musculature, age,
atmosphere) follows from that one move.

Phase structure is the canonical ladder and is not editable. Subtask state lives
in `todo.md`; design detail lives in the feature specs linked below.

## Phase 1 — foundation
- [x] Delete the duplicate implementation and land the body data model

Spec: [[features/injury-data-model]]

## Phase 2 — core feature
- [x] Damage pipeline works end to end: intercept, raycast, aggregate, death, fracture

Spec: [[features/regional-damage-pipeline]]

## Phase 3 — features
- [ ] Energy and fatigue
- [ ] Hydration and thirst
- [ ] Nutrition and real healing
- [ ] Injury types and bleeding
- [ ] Physical development
- [x] Atmosphere and acclimatization
- [ ] Hospital content (Health & Disease absorption)
- [ ] Psychological trauma

Specs: [[features/energy-and-fatigue]], [[features/hydration-and-thirst]],
[[features/nutrition-and-healing]], [[features/injury-types-and-bleeding]],
[[features/physical-development]], [[features/atmosphere-and-acclimatization]],
[[features/hospital-content]], [[features/psychological-trauma]]

## Phase 4 — hardening
- [ ] Body-part HUD and all external mod integration

Spec: [[features/surface-and-compat]]

## Phase 5 — ship
- [ ] Balance pass, config audit, release packaging

## What this absorbs
Thin Air (atmosphere), First Aid (regional health), Health and Disease (nutrition
and block assets). These are reference evidence, not dependencies — the licensing
position and the deliberate First Aid non-support are recorded in [[decisions]].
