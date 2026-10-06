# Feature: Hospital Content (Health & Disease absorption)

> Phase: features
> Status: todo
> Created: 2026-09-29

## Goals
- [ ] Absorb the static + animated Health and Disease block/item assets with an MIT credit line
- [ ] Reimplement its nutrition, disease and treatment mechanics against the six-region body
- [ ] Wire the surgery/examination blocks to the new sim instead of vanilla health
- [ ] Every content block and item is individually removable — see Modularity
- [ ] GeckoLib adopted as a dependency (approved) for the animated assets
- [ ] `JEDIGD` + MCreator MIT notice and CREDITS entry in this repo
- [ ] Core sim package contains no reference to any block, item or screen

## Scope
- In: assets, the block/item registry, nutrition and disease mechanics, treatment flows.
- Out: anything in First Aid or Thin Air.

## Dependencies
- Requires: [[injury-data-model]], [[nutrition-and-healing]], [[injury-types-and-bleeding]].
- GeckoLib is a new hard dependency.

## Notes
### The mechanics must be REWRITTEN, not ported
This is the finding that changes the plan. Health and Disease is MCreator-generated:
**756 `*Procedure` classes**, most with 12+ inner anonymous classes each, and no use of
Forge capabilities anywhere — all player state is raw NBT tags on the entity. None of it
is built around a six-region body, and copying it would mean shipping 756 unreadable
generated classes that know nothing about `BodyRegion`.

So the split is:
- **Assets: absorb.** MIT (independently confirmed via CurseForge; the jar carries only
  the `license="MIT License"` string and no LICENSE file). 31 block textures, 36
  blockstates, 183 models, 86 item textures, 18 GeckoLib geo models.
- **Mechanics: rewrite, using it as the specification.** It is a good spec — ~94 items
  covering antibiotics, syringes, bandages, bone-fixation bands, breath masks, protein
  and vitamin consumables, plus a disease model. That is a lot of already-thought-out
  medical vocabulary we would otherwise invent from nothing.

MIT still requires the copyright notice and permission notice to travel with the
copied material. Because the jar ships no LICENSE file, the notice has to come from
upstream and be recorded in this repo's credits. Do not skip that.

### MIT attribution obligation
`JEDIGD` (and MCreator, for the generated structure) must be credited in LICENSE/CREDITS
for both the assets and the borrowed design vocabulary. First Aid and Thin Air keep their
existing positions in `decisions.md` — neither is absorbed.

### Modularity — SETTLED, see D-011
No toggle, no second artifact, one jar. An `enableHospitalContent` flag was considered
and rejected: a flag hides coupling instead of preventing it.

The actual requirement is a **package-level layering constraint**:

```
com.haephestus.immersiveHealth.sim        <- regions, wounds, nutrition, trauma.
                                             Knows NOTHING about blocks or items.
com.haephestus.immersiveHealth.hospital   <- surgery table, monitor, 94 items,
                                             diseases. Depends on sim. Sim never
                                             depends back.
```

Content blocks implement a sim-defined interface (a treatment station, a diagnostic
station) so the sim dispatches on the interface, never on `SurgeryTableBlock`. Get that
backwards and extraction becomes a rewrite instead of a file move.

This is checkable: grep the sim package for `Block`/`Item`/screen references should come
back empty. Add it to the DoD so it cannot rot.
