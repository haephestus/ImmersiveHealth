# Feature: Hospital Content (Health & Disease absorption)

> Phase: features
> Status: in_progress
> Created: 2026-09-29

## Goals
- [x] Absorb the static + animated Health and Disease block/item assets with an MIT credit line
- [x] Reimplement its nutrition, disease and treatment mechanics against the six-region body — mechanics landed (see status note); open: the surgical-treatment path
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

### Absorption audit — 2026-10-16 (G1, closed)

The block/item assets were absorbed from **Health & Disease 1.4.2 (Forge 1.20.1)**,
not 1.2.x. Audited against the extracted 1.4.2 jar: 19/19 `blockstates`, 15/15
`geo`, every `models/**` and `textures/**` file, and all 20 `animations/**` are
present; zero files unique to 1.2.6 are carried. The 1.2.x inventory quoted in the
Notes above (36 blockstates / 18 geo / 183 models / 18 geo) is **that** version's,
not the absorbed one.

`NOTICE` had cited `1.20.1-1.2.6` and omitted `animations/**` — both corrected. The
deliberately-skipped upstream assets (Patchouli guide book, sounds, custom
particles, `de_de` lang, legacy nutrient-HUD item models `h_1`..`h_7`/`diseaseicon`)
are recorded in `NOTICE`; the mod draws its own panel natively and has no Patchouli
dependency, so they carry no weight here.

### G2 status — disease/treatment mechanics

The three mechanics are reimplemented against the six-region body: nutrition
([[features/nutrition-and-healing]]), the disease model (`sim/disease`, D-048+), and
treatment (wound care + medications, D-072/D-074). Two things remain before the goal
is closed:

- **Roster is intentionally short.** `DiseaseRegistry.predefined()`'s own comment
  reads "not the full roster, which is a later commit" — it ships one exemplar per
  cause plus the nutritional/mechanical set (flu, cholera, dysentery, wound
  infection, bone dislocation).
- **The surgical-treatment path is declared but unbuilt.** `DiseaseMedicine.BY_CLASS`
  routes `SURGICAL` to `surgicalinstruments`, and `bone_dislocation` is cured by
  `SURGICAL` — but `surgicalinstruments` is an inert staged item (D-072), so a
  fall/sprain seeds a dislocation that cannot be treated in game. Either wire a real
  treatment (the working splint is the canonical vehicle) or stop advertising it, as
  D-074 did for `ANTISEPTIC`.
