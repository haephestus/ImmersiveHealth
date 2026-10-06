# Feature: Surface, HUD & Mod Compatibility

> Phase: hardening
> Status: todo
> Created: 2026-09-29

## Goals
- [ ] Body-part HUD becomes the PRIMARY readout; the vanilla bar is demoted to secondary
- [ ] `DebugHudEvents` extended with nutrition, region health, bleed state, acclimatization
- [ ] Thin Air: air quality contribution, soft dep
- [ ] Health and Disease: block assets reused (MIT, credit line required)
- [ ] createair: Create integration
- [ ] Pollution of the Realms: soft dep
- [ ] Clash policy decided and documented for First Aid (explicitly NOT supported)

## Scope
- In: rendering, HUD, and all external mod integration.
- Out: gameplay balance.

## Dependencies
- Requires all gameplay features.

## Notes
### The vanilla health bar is now misleading and cannot be the primary HUD
With an aggregate sum, a lethal head wound looks like "3/4 health" until it isn't. The aggregate gives the player no warning that the specific region they need is nearly gone. So the region diagram has to be a first-class, always-visible readout, not an optional overlay. This is a direct consequence of the aggregate-mirror decision in [[regional-damage-pipeline]].

### Asset licensing, verified from the jars
| mod | code | assets | action |
|---|---|---|---|
| HealthDisease | MIT | MIT | reuse block textures WITH credit line |
| ThinAir | MIT | **All Rights Reserved** | approach only, never textures |
| FirstAid | **GPLv3** (API LGPL v2.1) | GPLv3 | API may be called; code/textures may NOT be copied |
| createair | MIT | MIT | integrate |

### Health and Disease — audited, and the answer is "yes, mostly, with a boundary"
It is an MCreator-generated mod (`net/mcreator/health_and_disease/`, 1334 classes) and
MIT licensed, so its assets are reusable **with an MIT credit line**. What is actually
in the jar:

- **Reusable, dependency-free:** the whole static asset tree ships cleanly —
  **19 blockstates, 164 model JSONs, 15 `.geo.json` files, 20 animation files, 41 block
  textures, 85 item textures**, plus 282 `lang` entries in `en_us` and `zh_cn`.
  The 19 blockstates and 7 GeckoLib block models are both covered.
- **NOT free:** the full 1,334-class mod, 720 of which are `*Procedure` classes
  operating on raw NBT. Rebuilding on top of it was **REJECTED** (D-022) — it would
  invert the `capabilities/Injury` layering and drag the nutrition/disease systems in
  ahead of them. The 7 geo models and 20 animations are in scope and ported, since
  GeckoLib was accepted as a hard dependency (D-021).
- **Directly relevant to the medical items:** it already ships `bengdai.png`
  (绷带 = bandage), `toolkit.png`, `fracture.png`, `broken.png`, `fester.png`,
  `bloodcollection.png`, `surgicalinstrument.png`, `breathingmask.png`, plus a full
  pharmacology set (antibiotics, painkillers, protein, vitamins). Roughly 70 of the 86
  item textures are usable medical vocabulary — this is the single richest source in
  the four jars.
- **Content overlap to be careful of:** its nutrition/disease mechanics are NOT being
  absorbed. Only assets and item vocabulary. Reimplementing its mechanics next to its
  assets would be confusing to players who have both installed.

This repo is MIT. Copying First Aid's code or textures into it would make the project GPL. Regional health here is an **independent implementation** of a common mechanic, not a port of First Aid's model — First Aid's `EnumPlayerPart` (8 regions incl. feet) was read as a reference for the shape of the problem, and this project deliberately diverges by using 6 regions and by making only head/chest lethal.

Explicitly out of scope: compatibility with First Aid. If both mods are installed they will conflict, and that is accepted rather than mitigated. Worth a README line before release.
