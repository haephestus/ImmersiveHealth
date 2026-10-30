# Feature: Injury Types & Bleeding

> Phase: features
> Status: done
> Created: 2026-09-29

## Goals
- [x] Damage source -> injury profile routing table, data-driven
- [x] Cut / puncture / blunt / burn / fall-sprain / internal wound types
- [x] External bleeding: per-wound bleed rate, escalating severity
- [x] Internal bleeding: no visible wound, presents only as escalating symptoms
- [x] Medical items: bandage, clotting agent, tourniquet (bleeding) + splint (fracture)
- [x] Fracture from falls and explosions; sprain as a non-zero limb wound flag
- [x] Fracture healing is slow and real-world shaped, not a timer

## Scope
- In: wound classification, bleed state, wound progression, medical items.
- Out: muscle/strength (next), atmosphere.

## Dependencies
- Requires: [[regional-damage-pipeline]].

## Notes
### Routing is NOT possible from Forge damage-type tags
Verified against 1.20.1 `net.minecraft.tags.DamageTypeTags`: 26 tags, of which only ~6 are usable here (IS_PROJECTILE, IS_FIRE, IS_FALL, IS_EXPLOSION, IS_DROWNING, IS_FREEZING). **There is no melee, blade, or blunt tag.** Sword, axe, pickaxe and hoe all arrive as indistinguishable `playerAttack` / `mobAttack` with no differentiating tag. So the table cannot be auto-populated from tags as originally proposed.

Actual discriminators available in 1.20.1:
- `DamageSource.getMsgId()` — String, reliable for vanilla ids
- `DamageSource.getEntity()` / `getDirectEntity()` — attacker entity
- the attacking **item's Java class** — this is the real cut/crush/puncture discriminator and it maps cleanly onto vanilla tool classes: `ItemSword`, `ItemAxe` -> cut; `PickaxeItem` -> puncture + crush; `ItemHoe` -> cut; `ShovelItem` / `BlockItem` -> blunt; `TaczProjectileWeapon` (mod) -> gunshot, via soft compat.

Routing cascade: item class -> `getMsgId()` -> Forge damage tag -> user config override. Modded weapons get a sensible default without per-mod rules.

### Medical items — four, split across two problems
Bleeding is stopped three ways of escalating cost; fracture has one tool.

| item | handles | cost / failure mode |
|---|---|---|
| Bandage | light external bleed (CUT, low severity) | must be applied and left on; the wound re-bleeds if you resume activity |
| Clotting agent | hard external bleed, and slows INTERNAL bleeding | consumed on use; wrong wound wastes it |
| Tourniquet | arterial bleeding, the emergency stop | **stops bleeding by cutting off circulation** — saves you now, damages the limb it is on |
| Splint | FRACTURE only | must be applied to a limb that has stopped bleeding; does nothing to a wound |

Two deliberate non-universals: the tourniquet is **not** a strict upgrade on the
clotting agent (it is faster and more certain, and it costs you the limb), and the
splint is useless while the region is still bleeding. A limb at 0 HP therefore has no
one-shot fix — you have to stop the bleeding first, then splint, then wait for slow
endogenous bone repair. That ordering is the feature, not friction to remove.

**"Stent" resolved** — the user meant two separate items, a splint and a clotting
agent, not a cardiovascular stent. The item registry above reflects that; no arterial
stent is in scope.

### Internal bleeding
Reuses the symptom channel already present in `ExhaustionHandler` (dizziness, nausea). An occult accumulator drains invisibly and only reveals itself as escalating symptoms — which is also the discovery mechanic, since nothing tells the player they have it.

### Fracture vs sprain
Fracture = limb health at 0 = limb contributes 0 to the aggregate (vanilla cap drops to 17.5 for one limb). Sprain = a non-zero wound flag on the limb; does not zero the limb, gates recovery rate and movement instead.

### Bleeding state landed — Slice B, part 1 (D-051)
Bleeding is now **stored state**, not a derived flag. `Injury.RegionState` carries a per-region
`bleeding` float (0..1, NBT key `"bleeding"`, absent on old saves, read as 0), set at the hit by
`BodyDamage` (`severity × worst wound weight`, saturating so a second slash escalates it) and cleared
by `TissueRepair` when the region fills. `sim/Bleeding` owns the per-`WoundType` weights and the
drain; `BleedingEvents` removes the lost volume **isotonically** from the vascular space at
`Phase.START` (before the water model runs at `Phase.END`), so a wound causes real hypovolemia on the
existing drive ladder rather than a bolted-on symptom. The blood-scent `BleedingEvent` now reports
summed severity instead of a wound-count proxy. Tests: `BleedingTest`, `BodyDamageTest`, plus NBT and
`TissueRepair` cases (suite 298, green).

**Deliberate deviation from the goal wording:** the goal says *per-wound* rate; the state is
**per-region**. Treatment is per-body-part (the medical items below all apply to a region), so a
per-wound rate buys nothing yet — YAGNI. A per-region aggregate can still distinguish a bandaged
region from an open one, which a flag set cannot.

**Not done in this slice, and why:** internal bleeding's symptom presentation (`HAEMORRHAGIC`
currently only fed by `Dysentery`, needs a host-driven contribution path in `DiseaseEngine`); and
the `LIQUIDITY`/`OSMOTIC_PRESSURE` marker emission (the marker consumer isn't wired, so a producer
would be speculative). See D-051 for the full rationale.

### Medical items landed — Slice C (D-052)
The four items in the table above are now wired, model-first. The rules live in
`sim/WoundCare` (pure, tested); each item's `use` is only an adapter (`content/instinct/Treatment`).
The key design facts:

- **A dressing is stored state, kept apart from the wound.** `Injury.RegionState` gained
  `dressing` (`Dressing` enum: NONE/BANDAGE/TOURNIQUET, NBT key `"dressing"`) and `splinted`
  (`"splinted"`). A bandage does **not** write the bleed down — it changes what `Bleeding.lossPerTick`
  reads (`WoundCare.effectiveBleed`). That is why removing a bandage (or sweating it off under
  exertion) brings the full bleed straight back. Tourniquet → effective 0; bandage → `max(0, bleed − 0.5)`
  and only when an external wound exists; bare → the stored figure.
- **Clotting is the exception: it mutates the wound, it is not a dressing.** Consumed on any use
  ("wrong wound wastes it"), stops external bleeding outright, and floors internal bleeding at
  `CLOTTING_INTERNAL_FLOOR = 0.25` — it only slows what it cannot reach.
- **The tourniquet's cost is real and ongoing.** `WoundCareEvents` (player tick, END) charges
  `tourniquetDamagePerSecond` (default 0.02, once per second) to every tourniqueted limb through
  `BodyDamage.apply(..., DamageProfile.NONE)`, so a limb left clamped fractures by the ordinary rule.
- **Bandages fall off under exertion.** Same event clears all bandages when the player is
  sprinting or swimming; tourniquets stay on.
- **Splint ordering enforced:** fits a limb, needs a fracture, and refuses while `effectiveBleed > 0`
  (a tourniquet counts as stopped).
- **Interim targeting:** with no per-body-part menu yet, each item acts on the worst region it can
  (or first fracture). The menu is the eventual home; only the targeting function changes.
- **Two items are new** (`clotting_agent`, `tourniquet` — the pack shipped neither);
  `bonefixationbands` is the splint (its geo item became `SplintItem`). All five moved from the
  STAGED tab to the working tab. **Art for the two new items is provisional** — temporary models
  reusing existing sprites, not final; see D-052.

Tests: `WoundCareTest` (32), `InjuryNbtTest` +3 (suite 333, green).

### Internal bleeding presents — Slice D (D-058)
The presentation path D-051 deferred is landed. `WoundCare.hasInternalBleed` / `occultBleed` read
internal-ness off the region's **wound set** — a region carrying `INTERNAL` or `BLUNT` with no
opening bleeds where the player cannot see — and `Bleeding.occultSeverity` sums it, saturating at 1.
`DiseaseEvents.applyInjurySymptoms` is a host-driven contribution shaped exactly like
`applyAtmosphereSymptoms`: gated on `enableInjuries` and the new `injurySymptomStrength` under `[injury]`,
independently of `enableDiseases`, and folded into `syncSymptomsToClient` so the HUD's pain icon reads
what the body applies. External bleeding deliberately does **not** come through here — a cut bleeds out
of a wound the player can see, and its consequence is the volume loss driving the thirst ladder.

**The stored bleed figure was NOT split into external and internal.** `WoundCare`'s comment called that
"the natural home of the internal-bleeding feature"; the presentation turned out not to need it, because
the wound set already carries the distinction for every region except the both-wounds corner, where the
visible wound is what presents. The class comment records the reasoning and when to revisit it.

### Fracture healing — Slice D (D-059)
Each fractured region carries `fractureHealing` (0..1, NBT `"fractureHealing"`, written only when
non-default so old saves stay byte-identical). `sim/BoneHealing.healPass` advances it only while the
limb is **splinted** (immobilization, the spec's "stop the bleeding, then splint, then wait"),
protein is available, and the region is actually broken; union restores the limb to full and closes
its wounds. Called from `NutritionEvents.healRegions` alongside `TissueRepair`, over the same pool,
with both returns accumulated so one mirror sync covers whichever changed something.

The curve is two-phase — callus fast, consolidation four times slower — and
`BoneHealing.progressPerPassFor` converts a configured union time into the callus rate *against* the
curve, so `fractureProgressPerPass` cannot silently drift from the shape. At the shipped defaults a
splinted, fed fracture takes about 2 game-days to unite, against ~6.7 minutes for a full soft-tissue
repair. The fracture stays a clean binary until union, which keeps the aggregate's "a fractured region
contributes 0" invariant true.

**Scoped out:** the calcium / vitamin D rate coupling. Those stores carry the right syndromes and are
the honest gate, but `Micronutrients` records that its consumers are the next slices — building them
here would put the nutrition feature inside injury repair. The seam (the rate is an argument) makes it
a small later edit.

**All goals in this spec are now complete.**
