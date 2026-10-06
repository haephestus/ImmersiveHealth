# Feature: Injury Types & Bleeding

> Phase: features
> Status: todo
> Created: 2026-09-29

## Goals
- [ ] Damage source -> injury profile routing table, data-driven
- [ ] Cut / puncture / blunt / burn / fall-sprain / internal wound types
- [ ] External bleeding: per-wound bleed rate, escalating severity
- [ ] Internal bleeding: no visible wound, presents only as escalating symptoms
- [ ] Medical items: bandage, clotting agent, tourniquet (bleeding) + splint (fracture)
- [ ] Fracture from falls and explosions; sprain as a non-zero limb wound flag
- [ ] Fracture healing is slow and real-world shaped, not a timer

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
