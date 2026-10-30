# Feature: Nutrition & Real Healing

> Phase: features
> Status: done
> Created: 2026-09-29

## Goals
- [x] Nutrition is a draining tank with its own capability, not a stateless read of vanilla `FoodData`
- [x] Protein / carbohydrate / fat tracked separately per food item
- [x] All vanilla healing neutralised via flat LivingHealEvent cancel (D-007)
- [x] Healing is time-based and gated on available protein, applied to individual regions — `sim/TissueRepair.healPass` (pure, `TissueRepairTest`), wired in `NutritionEvents`; protein is *spent*, wounds close at full. The open sub-question (repair does not require a wound) is a deliberate **non-requirement**, not a gap — gating on wounds makes every `DamageProfile.NONE` source a permanent deficit (D-018)
- [x] Nutrition values data-driven via datapack, with a config table as the default/fallback
- [x] Vanilla `FoodData` is no longer authoritative for sleep quality or saturation endurance; it is used only as the eating-detection cursor. `KinesisEvents.sleepQuality` and the saturation endurance bonus now read from the mod's own fuel pools. See Note.
- [x] Sodium is two-sided: a floor (hyponatraemia) and a toxicity ceiling (hypernatraemia), not the deficiency-only ramp (D-031)
- [x] Dietary fibre is a rolling intake average against a target, never a body store (D-032)
- [x] Fibre falls back to tag-derived category defaults for foods with no table row, marked estimated so D-026's contract holds
- [x] Every panel row maps onto a clinical 0-100 scale via a per-row safe floor and safe ceiling, so a full store never renders as excess (D-030)
- [x] The nutrition panel keeps the Health & Disease 1:1 layout (320x210 plate, seven slots) as **three** tabbed pages — bulk nutrition, minerals, vitamins — with the LED bank as the page indicator; **D-038 amends D-033's two tabs**
- [x] Radiation reads as tiers on the alienation gauge and muscle wasting on the protein row's tooltip; neither occupies a bar (D-033)
- [x] A row's bar goes red above its ceiling only when that nutrient is genuinely toxic in excess, so water-soluble vitamins stay white when full

## Scope
- In: nutrition tank, food value source, healing queue, region healing, removal of food-as-healing.
- Out: wound healing rates (that's [[injury-types-and-bleeding]]), stamina cost modifiers.

## Dependencies
- Requires: [[regional-damage-pipeline]] (healing targets a region).

## Notes
### Healing is time and nutrition, never instant
The mod's central thesis. A steak must not restore health on the spot; protein is spent over time to repair tissue.

### Mechanism for neutralising vanilla healing — SETTLED, see D-007
`net.minecraftforge.event.entity.living.LivingHealEvent` is `@Cancelable` and fires inside `LivingEntity.heal(float)`, which is the single funnel for BOTH natural regeneration and food/saturation healing. Verified against Forge 1.20.1-47.0.19 sources.

**Flat cancel, no queue.** An earlier design banked the healed amount as pending
heal-points and spent it slowly. That was rejected: it would have let a golden apple
heal slowly. Nothing heals — not food, not golden apples, not healing potions. Repair
is endogenous only, driven by nutrition over time.

Our own repair writes region health directly and never calls `LivingEntity.heal`, so
we do not cancel ourselves. Guard that: routing our repair through `heal()` would
make the player unhealable.

### Watch item
Absorption from golden apples / bottles is NOT healing and is not cancelled. Confirm
whether absorption should survive, or whether it too is a "buff that should not exist"
in a sim this strict.

### Data source
Datapack is authoritative and reloadable; `IHConfig` supplies the default/fallback table. Mod authors contribute their own food values. Single-scalar nutrition is rejected — "proteins heal" cannot be expressed in one number.

### FoodData policy (D-069)
Vanilla `FoodData` is kept solely as the **eating-detection cursor** — the tick that advances when the player successfully eats an item. All downstream uses (sleep quality, saturation endurance, any future hunger-linked mechanic) read from the mod's own fuel pools (`Nutrition`). This means a player's vanilla hunger bar is decorative and does not drive any ImmersiveHealth mechanic. The decision is deliberate: it makes the mod's nutrition system the single source of truth and avoids the double-accounting bug where vanilla hunger would silently disagree with the mod's tanks.
