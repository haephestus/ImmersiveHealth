# ImmersiveHealth — PM todo

> Managed by Steward. Phase structure syncs to the tracker on save.
> Subtask checkboxes reflect current status. Edit freely — Steward
> keeps the DB in sync.

## foundation
- [x] Delete dead `physiology/kinesis/**` (KinesisHandler, ExhaustionHandler stub, StaminaHandler.CrouchingState)
- [x] Reduce Stamina/Endurance handlers to plain value holders, remove injected action retriever
- [x] `BodyRegion` enum: HEAD, CHEST, LEFT_ARM, RIGHT_ARM, LEFT_LEG, RIGHT_LEG with health shares
- [x] `Injury` capability: per-region current/max/fracture/woundFlags, registered + attached
- [x] Gated behind `enableInjuries` in `IHConfig`
- [x] Clone handling is config-driven: `injuriesPersistOnDeath` (default false = respawn heals) — D-006/D-009
- [x] `KinesisModifiers` no longer claims a single seam is sufficient
- [x] Correct the false single-seam claim in docs/PHYSIOLOGY_PLAN.md
- [x] ~~DECISION NEEDED (blocking): region health shares~~ **RESOLVED (D-016):** shares settled at HEAD 4 / CHEST 6 / limbs 2.5 = 20 HP. Bar no longer clamps. D-013 closed.
- [x] NBT round-trip actually verified — **93** JUnit tests in `src/test`, all passing. **Caught a real save-breaking bug** (see D-013 / regional-damage-pipeline).
- [x] Injury Data Model — `BodyRegion` enum exists with exactly 6 regions and carries its own health share (4/6/2.5 x4 = 20, D-016) [[features/injury-data-model]]
- [x] Injury Data Model — `Injury` capability holds per-region `(current, max, fracture, woundFlags, coldExposure)` and is registered + attached to `Player` [[features/injury-data-model]]
- [x] Injury Data Model — NBT round-trips (serialize -> deserialize -> identical values) [[features/injury-data-model]]
- [x] Injury Data Model — `PlayerEvent.Clone` handles state on death (config-driven reset, D-006/D-009); `PlayerLoggedOutEvent` is NOT needed because state lives on the capability with no static per-player map [[features/injury-data-model]]
- [x] Injury Data Model — Gated behind `enableInjuries` in `IHConfig` [[features/injury-data-model]]
- [x] Injury Data Model — Dead `physiology/kinesis/**` scaffolding deleted; `StaminaHandler`/`EnduranceHandler` reduced to plain value holders or replaced [[features/injury-data-model]]
- [x] Injury Data Model — `KinesisModifiers` stops claiming a single seam is sufficient [[features/injury-data-model]]

## core feature
- [x] Damage routing cascade (config -> item class -> damage tag -> msgId) — tag rung limited to environment only, 1.20.1 has no weapon tags (D-015)
- [x] `IS_FREEZING` stacks into `FROSTBITE` via a persisted per-region cold accumulator (D-017)
- [x] `IS_LIGHTNING` applies burn + neurological in one hit; `DamageProfile` carries a wound set (D-017)
- [x] Regional Damage Pipeline — All damage to a player is intercepted at `LivingDamageEvent` (**not** `LivingHurtEvent` — D-014), routed into a `BodyRegion`, and vanilla is neutralised [[features/regional-damage-pipeline]]
- [x] Regional Damage Pipeline — Hit location resolved by raycast from attacker to victim, with a fallback for non-positional sources [[features/regional-damage-pipeline]]
- [x] Regional Damage Pipeline — `setHealth`/`heal` write-back produces the aggregate so the vanilla bar reads `sum(region health)` — both directions are live: damage via `syncAggregate`, healing via the nutrition tick (`TissueRepair.healPass` → `BodyMirror.syncAggregate`) [[features/regional-damage-pipeline]]
- [x] Regional Damage Pipeline — Vital region at 0 -> death; non-vital at 0 -> fracture, not death [[features/regional-damage-pipeline]]
- [x] Regional Damage Pipeline — Projectile and indirect sources raycast from the projectile, not the shooter [[features/regional-damage-pipeline]]
- [x] Regional Damage Pipeline — `IS_FREEZING` stacks into `FROSTBITE` through a persisted per-region cold accumulator [[features/regional-damage-pipeline]]
- [x] Regional Damage Pipeline — `IS_LIGHTNING` applies burn + neurological in one hit (`DamageProfile` carries a wound set) [[features/regional-damage-pipeline]]

## features
- [x] Nutrition & Real Healing — Nutrition is a draining tank with its own capability, not a stateless read of vanilla `FoodData` [[features/nutrition-and-healing]] — `Nutrition` + `NutritionProvider`, registered/attached; the transient `lastFoodLevel` intake cursor lives on the capability, so there is no per-player static map to leak
- [x] Nutrition & Real Healing — Protein / carbohydrate / fat tracked separately per food item [[features/nutrition-and-healing]] — `NutritionValues` ships a built-in table keyed by namespaced item id, and the datapack override is **built**: `NutritionDataLoader` (registered `SimpleJsonResourceReloadListener`, authoritative per D-028)
- [x] Nutrition & Real Healing — Healing is time-based and gated on available protein, applied to individual regions [[features/nutrition-and-healing]] — protein-gated per-region repair lands (now `sim/TissueRepair`: pure, no Player, under JUnit) and protein is *spent*, not merely checked; wounds now CLOSE when a region reaches full health, and the rate lives in IHConfig. Repair does not require a wound — a deliberate **non-requirement**, not a gap, because gating on wounds makes every `DamageProfile.NONE` source (starvation, drowning, poison, magic, freezing below frostbite, `NONE` config overrides) a PERMANENT HP deficit. See D-018.
- [x] Nutrition & Real Healing — Nutrition values data-driven via datapack, with a config table as the default/fallback [[features/nutrition-and-healing]] — **landed:** `NutritionDataLoader extends SimpleJsonResourceReloadListener`, registered via `AddReloadListenerEvent`; the Java table is the fallback.
- [x] Physical Development (Musculature, Skeleton, Age) — Exercising grows the muscle group actually used, and raises injury resistance [[features/physical-development]] — running grows CHEST/LEGS conditioning (`KinesisEvents`) and melee grows ARMS strength (`CombatEvents`); resistance is `sim.Absorption` (D-066), spent before health, capped per region, regenerating. **D-010 sub-question open:** whether an absorbed hit leaves a visible contusion; absorption is currently silent
- [x] Physical Development (Musculature, Skeleton, Age) — Musculature feeds BOTH stamina drain efficiency and melee attack damage [[features/physical-development]] — drain efficiency is `sim.Kinesis.drainEfficiency` (untrained 1.0 → elite 0.6); melee is `sim.CombatForce` gated by `physicalDevelopment.strengthDamageBonus` (0.5). Both `// musculature stub` comments in `KinesisModifiers` are gone (drain implemented; the regen stub was deleted on purpose)
- [x] Physical Development (Musculature, Skeleton, Age) — `Skeleton` capability: bone density, matures with age, gates fracture chance [[features/physical-development]] — **resolved by transfer (2026-10-14):** fracture chance is [[injury-types-and-bleeding]]'s, per this spec's own Scope. No `Skeleton` capability is built; with the fracture read gone it would have no consumer, and an unread capability is the dead scaffolding Phase 1 deleted
- [x] Physical Development (Musculature, Skeleton, Age) — Age is **config-driven, not a capability** (no in-game aging unless explicitly requested later) [[features/physical-development]] — `physicalDevelopment.enableAge` + `ageYears`, read through `sim.Age`; it gates the musculature ceiling and the absorption-regen rate. Default (`ageYears=30`, inside the 18-40 peak window) is a no-op
- [x] Physical Development (Musculature, Skeleton, Age) — `CombatEvents` coupling becomes bidirectional [[features/physical-development]] — `onPlayerAttack` reads strength back as well as training it; the exhausted penalty still composes multiplicatively. ARMS training is now melee-only (an arrow's `getDirectEntity` is the arrow, not the shooter); bow draw still pays stamina
- [x] Nutrition & Real Healing — Every panel row maps onto a clinical 0-100 scale via a per-row safe floor and safe ceiling, so a full store never renders as excess (D-030) [[features/nutrition-and-healing]] — **landed:** each `BloodPanel.Row` now carries its own `safeFloor` and `safeCeiling` (defaults 0.1/1.0; macros at their own deficiency onset 0.2/0.1/0.05; micros at `DEFICIENCY_ONSET`; sodium at its per-instance toxicity ceiling); `sim/DisplayScale.toReadout(fraction, floor, ceiling)` maps floor→10, ceiling→70, and ramps to 100 only past a ceiling below 1.0, so a full non-toxic store reads 70 and never red. `DisplayScaleTest` pins the three anchors and the regression.
- [x] Nutrition & Real Healing — Radiation reads as tiers on the alienation gauge and muscle wasting on the protein row's tooltip; neither occupies a bar (D-033) [[features/nutrition-and-healing]] — **landed:** `BloodPanel` carries an `int radiationTier` (0..4), computed by `sim/RadiationExposure.gaugeTier` from committed damage plus effective pending dose — one segment per `EFFECT_THRESHOLD`, capped at `MAX_GAUGE_TIER`. The tier travels on both NBT and wire with an absent-field default of 0, `NutrientScreen.drawAlienation` lights that many `forbar` segments, and `BloodTakingNeedleItem` captures the body's `Injury` at draw time. Atrophy-on-protein-tooltip was already done. `RadiationExposureTest` pins the anchors.
- [x] Nutrition & Real Healing — A row's bar goes red above its ceiling only when that nutrient is genuinely toxic in excess, so water-soluble vitamins stay white when full [[features/nutrition-and-healing]] — **landed:** the excess branch is reachable only when `safeCeiling < 1.0`, which is exactly `Row.toxicInExcess()`. Every macro and every vitamin carries ceiling 1.0, so none of them can go red at the top; sodium is the one row that can (~0.6). `BloodPanelCodecTest` pins that the wire preserves a non-default ceiling and that a legacy sample without the band defaults to 1.0 rather than 0.
- [x] Atmosphere, Acclimatization & Decompression — Air quality as a per-location function of altitude, replacing vanilla's flat model [[features/atmosphere-and-acclimatization]]
- [x] Atmosphere, Acclimatization & Decompression — Oxygen partial pressure falls with altitude; hypoxia effects above a threshold [[features/atmosphere-and-acclimatization]]
- [x] Atmosphere, Acclimatization & Decompression — Acclimatization: per-player state that raises the tolerated ceiling over days [[features/atmosphere-and-acclimatization]]
- [x] Atmosphere, Acclimatization & Decompression — Nitrogen sickness / decompression sickness from ascent rate, with a decompression timer [[features/atmosphere-and-acclimatization]]
- [x] Atmosphere, Acclimatization & Decompression — Works standalone; soft-compatible with Pollution of the Realms when present [[features/atmosphere-and-acclimatization]]
- [x] Energy & Fatigue — **Stamina** is the fast anaerobic pool (glucose-fed): explosive work only, and it is what allows *true* sprint speed. [[features/energy-and-fatigue]]
- [x] Energy & Fatigue — **Endurance** is the slow aerobic reserve (fat-fed, beta-oxidation): carries sub-maximal work. Its capacity scales with conditioning from ~10 min to ~one Better Days day of continuous jog, with a **hard upper bound** no fitness can pass. [[features/energy-and-fatigue]]
- [x] Energy & Fatigue — **Speed is the readout of which fuel is active**, not a potion icon: anaerobic → full sprint; aerobic → jog (≈ −15% at unfit, easing toward ≈ −3% at elite); both empty → exhausted (0.70 speed modifier, replacing the old Slowness potion). [[features/energy-and-fatigue]]
- [x] Energy & Fatigue — **Recovery is additive, never gated.** Stamina regens from rest **+ water + glucose**; endurance from rest **+ eating + sleeping well**. No single one is a blocker. [[features/energy-and-fatigue]]
- [x] Energy & Fatigue — **Central `Fatigue`** is its own body-wide system: a debuff that accumulates from sleep debt, insufficient rest, dehydration and sustained exertion, and does not clear by simply standing still. [[features/energy-and-fatigue]]
- [x] Energy & Fatigue — `Musculature` per-group conditioning trains by use and decays by disuse; **running reads `CHEST` + `LEGS`**. [[features/energy-and-fatigue]]
- [x] Energy & Fatigue — One shared drain helper replaces the three `drainStaminaThenEndurance` copies (`KinesisEvents`, `CombatEvents`, `ParCoolActionHandler`), which disagreed on the spill ratio — now `sim.Kinesis.spend`. [[features/energy-and-fatigue]]
- [x] Hospital Content (Health & Disease absorption) — Absorb the static + animated Health and Disease block/item assets with an MIT credit line [[features/hospital-content]]
- [ ] Hospital Content (Health & Disease absorption) — Reimplement its nutrition, disease and treatment mechanics against the six-region body — mechanics landed (see status note); open: the surgical-treatment path [[features/hospital-content]]
- [ ] Hospital Content (Health & Disease absorption) — Wire the surgery/examination blocks to the new sim instead of vanilla health [[features/hospital-content]]
- [ ] Hospital Content (Health & Disease absorption) — Every content block and item is individually removable — see Modularity [[features/hospital-content]]
- [ ] Hospital Content (Health & Disease absorption) — GeckoLib adopted as a dependency (approved) for the animated assets [[features/hospital-content]]
- [ ] Hospital Content (Health & Disease absorption) — `JEDIGD` + MCreator MIT notice and CREDITS entry in this repo [[features/hospital-content]]
- [ ] Hospital Content (Health & Disease absorption) — Core sim package contains no reference to any block, item or screen [[features/hospital-content]]
- [x] Hydration & Thirst — **Hydration is total body water** (ICF + ECF + plasma): slow, and homeostatic — loss slows [[features/hydration-and-thirst]]
- [x] Hydration & Thirst — **Thirst is its own fast, small pool** — a separate reservoir from hydration. Drinking fills [[features/hydration-and-thirst]]
- [x] Hydration & Thirst — **Hydration deficit drives the thirst signal** (rising osmolality), tempered by the fast [[features/hydration-and-thirst]]
- [x] Hydration & Thirst — **Rest does not cure thirst at all.** Nothing but drinking moves it. [[features/hydration-and-thirst]]
- [x] Hydration & Thirst — Absorption into hydration is hydration/osmolality-driven. **Electrolyte (sodium/potassium) [[features/hydration-and-thirst]]
- [x] Hydration & Thirst — The HUD shows the fast pool / drive; the reservoir belongs on the nutrition panel `MOISTURE` [[features/hydration-and-thirst]]
- [x] Injury Types & Bleeding — Damage source -> injury profile routing table, data-driven [[features/injury-types-and-bleeding]]
- [x] Injury Types & Bleeding — Cut / puncture / blunt / burn / fall-sprain / internal wound types [[features/injury-types-and-bleeding]]
- [x] Injury Types & Bleeding — External bleeding: per-wound bleed rate, escalating severity [[features/injury-types-and-bleeding]]
- [x] Injury Types & Bleeding — Internal bleeding: no visible wound, presents only as escalating symptoms [[features/injury-types-and-bleeding]]
- [x] Injury Types & Bleeding — Medical items: bandage, clotting agent, tourniquet (bleeding) + splint (fracture) [[features/injury-types-and-bleeding]]
- [x] Injury Types & Bleeding — Fracture from falls and explosions; sprain as a non-zero limb wound flag [[features/injury-types-and-bleeding]]
- [x] Injury Types & Bleeding — Fracture healing is slow and real-world shaped, not a timer [[features/injury-types-and-bleeding]]
- [x] Nutrition & Real Healing — Nutrition is a draining tank with its own capability, not a stateless read of vanilla `FoodData` [[features/nutrition-and-healing]]
- [x] Nutrition & Real Healing — Protein / carbohydrate / fat tracked separately per food item [[features/nutrition-and-healing]]
- [x] Nutrition & Real Healing — All vanilla healing neutralised via flat LivingHealEvent cancel (D-007) [[features/nutrition-and-healing]]
- [x] Nutrition & Real Healing — Healing is time-based and gated on available protein, applied to individual regions — `sim/TissueRepair.healPass` (pure, `TissueRepairTest`), wired in `NutritionEvents`; protein is *spent*, wounds close at full. The open sub-question (repair does not require a wound) is a deliberate **non-requirement**, not a gap — gating on wounds makes every `DamageProfile.NONE` source a permanent deficit (D-018) [[features/nutrition-and-healing]]
- [x] Nutrition & Real Healing — Nutrition values data-driven via datapack, with a config table as the default/fallback [[features/nutrition-and-healing]]
- [x] Nutrition & Real Healing — Vanilla `FoodData` is no longer authoritative for sleep quality or saturation endurance; it is used only as the eating-detection cursor. `KinesisEvents.sleepQuality` and the saturation endurance bonus now read from the mod's own fuel pools. See Note. [[features/nutrition-and-healing]]
- [x] Nutrition & Real Healing — Sodium is two-sided: a floor (hyponatraemia) and a toxicity ceiling (hypernatraemia), not the deficiency-only ramp (D-031) [[features/nutrition-and-healing]]
- [x] Nutrition & Real Healing — Dietary fibre is a rolling intake average against a target, never a body store (D-032) [[features/nutrition-and-healing]]
- [x] Nutrition & Real Healing — Fibre falls back to tag-derived category defaults for foods with no table row, marked estimated so D-026's contract holds [[features/nutrition-and-healing]]
- [x] Nutrition & Real Healing — Every panel row maps onto a clinical 0-100 scale via a per-row safe floor and safe ceiling, so a full store never renders as excess (D-030) [[features/nutrition-and-healing]]
- [x] Nutrition & Real Healing — The nutrition panel keeps the Health & Disease 1:1 layout (320x210 plate, seven slots) as **three** tabbed pages — bulk nutrition, minerals, vitamins — with the LED bank as the page indicator; **D-038 amends D-033's two tabs** [[features/nutrition-and-healing]]
- [x] Nutrition & Real Healing — Radiation reads as tiers on the alienation gauge and muscle wasting on the protein row's tooltip; neither occupies a bar (D-033) [[features/nutrition-and-healing]]
- [x] Nutrition & Real Healing — A row's bar goes red above its ceiling only when that nutrient is genuinely toxic in excess, so water-soluble vitamins stay white when full [[features/nutrition-and-healing]]
- [x] Physical Development (Musculature, Skeleton, Age) — `Musculature` capability, per-group: `CHEST`, `LEGS`, `CORE`, `ARMS` — **conditioning + strength**, not a scalar. (Fatigue is NOT here; it is central, see [[features/energy-and-fatigue]].) [[features/physical-development]]
- [x] Physical Development (Musculature, Skeleton, Age) — `Skeleton`: **resolved by transfer, not built here.** "Gates fracture chance" belongs to [[injury-types-and-bleeding]] — this spec's own Scope already says fracture generation is out — so there is no `Skeleton` capability. With the fracture read gone it would have no consumer, and an unread capability is the dead scaffolding Phase 1 deleted. Built there, if that feature ever wants a bone-density caller. [[features/physical-development]]
- [x] Physical Development (Musculature, Skeleton, Age) — Age is **config-driven, not a capability** (no in-game aging unless explicitly requested later) — `physicalDevelopment.enableAge` + `ageYears`, read through `sim.Age`; it gates the musculature ceiling and the absorption-regen rate. [[features/physical-development]]
- [x] Physical Development (Musculature, Skeleton, Age) — Exercising grows the muscle group actually used, and raises injury resistance — growth is `KinesisEvents` (CHEST/LEGS conditioning) and `CombatEvents` (ARMS strength); injury resistance is `sim.Absorption` (D-066). [[features/physical-development]]
- [x] Physical Development (Musculature, Skeleton, Age) — Musculature feeds BOTH stamina drain efficiency and melee attack damage — drain efficiency is `sim.Kinesis.drainEfficiency` (untrained = 1.0, elite = 0.6); melee is `sim.CombatForce` with `physicalDevelopment.strengthDamageBonus`. [[features/physical-development]]
- [x] Physical Development (Musculature, Skeleton, Age) — Running endurance scales with `CHEST` + `LEGS` conditioning, per [[features/energy-and-fatigue]]. [[features/physical-development]]
- [x] Physical Development (Musculature, Skeleton, Age) — `CombatEvents` coupling becomes bidirectional — it now reads strength back as well as training it, and the exhausted penalty still composes multiplicatively. [[features/physical-development]]
- [ ] Psychological Trauma — `Trauma` capability with a bounded severity value [[features/psychological-trauma]]
- [ ] Psychological Trauma — Severity increases on each death by a configurable amount [[features/psychological-trauma]]
- [ ] Psychological Trauma — Severity DECAYS while the player lives well — this is not optional, see Notes [[features/psychological-trauma]]
- [ ] Psychological Trauma — Effects scale with severity, not as a binary flag [[features/psychological-trauma]]
- [ ] Psychological Trauma — Trauma is per-player and persists across respawns and across dimensions [[features/psychological-trauma]]
- [ ] Psychological Trauma — Gated on `enableTrauma` [[features/psychological-trauma]]

## hardening
- [ ] Surface, HUD & Mod Compatibility — Body-part HUD becomes the PRIMARY readout; the vanilla bar is demoted to secondary [[features/surface-and-compat]]
- [ ] Surface, HUD & Mod Compatibility — `DebugHudEvents` extended with nutrition, region health, bleed state, acclimatization [[features/surface-and-compat]]
- [ ] Surface, HUD & Mod Compatibility — Thin Air: air quality contribution, soft dep [[features/surface-and-compat]]
- [ ] Surface, HUD & Mod Compatibility — Health and Disease: block assets reused (MIT, credit line required) [[features/surface-and-compat]]
- [ ] Surface, HUD & Mod Compatibility — createair: Create integration [[features/surface-and-compat]]
- [ ] Surface, HUD & Mod Compatibility — Pollution of the Realms: soft dep [[features/surface-and-compat]]
- [ ] Surface, HUD & Mod Compatibility — Clash policy decided and documented for First Aid (explicitly NOT supported) [[features/surface-and-compat]]

## ship
- [ ] Balance pass against real physiology
- [ ] Config surface audited and defaulted
- [ ] Release packaging

## Notes
- RESOLVED (2026-10-09): Steward `repo_path`/`workspace_path` were misspelled `ImmersiveHeatlh`;
  corrected to this repo, the partial daemon vault retired (moved to backup), and a disk→DB sync
  run. The DB now carries all 11 specs across the canonical five phases (incl. `hardening`), which
  a prior 4-phase todo sync had collapsed — it had renamed the `hardening` row to `ship` and
  deleted the real `ship` (its DoD "deployable and backed up" was restored). `decisions.md`
  (D-001…D-050) is intact.
- RESOLVED: the phase DoD *is* patchable — `PATCH /pm/phases/{id}` accepts `definition_of_done`;
  the earlier "POST/GET only" note was wrong. The stale `foundation` DoD ("survives death/clone",
  reversed by D-006) can now be corrected in place.
- DECISION NEEDED: confirm the "legs capped at 4/8" reading recorded in `features/injury-data-model`
- DECISION NEEDED: does absorbed damage leave a visible contusion, or is absorption fully silent? (cheap either way — config toggle)
- DECISION NEEDED: does golden-apple absorption buff survive? (it is not healing, so `LivingHealEvent` does not touch it)
- DECISION NEEDED: the blood panel shows Nutrition COMPOSITION, not blood volume (**D-019**). Blood volume is unmodelled, so the blood-taking needle has NO cost — it yields a sample for free. If volume is wanted it is a new capability field and its own decision, and the needle changes then. The panel composition must be a sim-side value object with no Item/Block refs so the Phase 4 HUD renders the same thing.
- REPAIR: hospital-content's layering DoD greps the `sim` package only, which is the wrong boundary — core physiology is in `capabilities/`, `nutrition/`, `physiology/`, `damage/`, `events/` and `sim`. See D-023.
- RESOLVED: nutrition has a downside in both directions. **D-062** wired the three dead
  predicates as deficiency diseases (`protein_deficiency`, `carbohydrate_deficiency`,
  `fat_deficiency`) through the D-060 ledger, so the tank draining to zero now slows and
  weakens the body instead of sitting there; **D-065** added the upside failure — energy
  past the pools' capacity becomes fat (`Nutrition.addNutrition` returns the surplus), and
  both BMI extremes act through it too (`underweight`, `obesity`). The starvation phases
  stay the terminal path. Nothing left open; D-024 was always about persistence across
  death, not consequences.
- DECISION NEEDED: which Psychological Trauma effects actually land — the 5th (combat penalty) is excluded by default

## Completed this session — blood panel and screen (D-025, D-026)

- `sim/BloodPanel`: snapshot value object, pure Java, zero Minecraft imports.
- `content/BloodPanelCodec`: the `FriendlyByteBuf` translation, deliberately not on the
  value object (D-025).
- `content/PathologicalExamMenu`: zero-slot menu; `quickMoveStack` throws because it must
  stay unreachable.
- `content/ModMenus`: first menu registration in this mod.
- `client/PathologicalExamScreen`: native reimplementation per D-022. Draws with `fill()`;
  upstream `textures/gui` is empty so there was no art to extract.
- `IHBlock.use` + `MenuFactory`: only the examination table has one; the other six geo blocks
  still `PASS` the click through.
- 13 lang keys for panel labels.
- Test count now 93, all green; `./gradlew build` passes.

## ImmersiveCore integration (landed)

- **IH depends on ImmersiveCore** (sibling project) via mavenLocal publish:
  `compileOnly fg.deobf("com.haephestus.immersivecore:immersivecore:0.1.0")` — Core's
  identity metadata was Gear-stale and ImmersiveIds could not compile; both fixed in the
  Core repo (commit 7fa652d), see D-043. Dev runs consume the staged mapped jar from
  run/mods (stageCoreRuntimeJar, D-045) because the FG dev client does not remap raw
  mavenLocal jars; run/mods is an unstaged dev artifact.
- **Bleeding publishing**: `ImmersiveEventBus.post(new BleedingEvent(...))` each END
  tick; intensity = fraction of bleeding-capable wounds. BleedingEvent extends
  ConditionEvent for downstream ImmersiveZombies consumption.
- **Stamina bridge**: `CoreApi.registerStaminaProvider` + the capability shim
  `declareProvider` (intent mapping only; full Core-token exposure is a later slice).
- **16 Survival Instinct items** wired to their real classes (`content.instinct`) and
  reachable in the creative tabs (D-046): the four food items in `hospital`, the twelve
  medical shells in `staged`; tab drift is enforced at client setup. They carry flat
  `item/generated` assets and lang keys ported from upstream (D-047) — the MCreator
  pseudo-3D `custom/*` models were not ported (GeckoLib would be the route if wanted). The
  four food items carry vanilla `Foods.*` nutrition; IH-tabulated nutrient/hydration rows
  are a separate slice. 50 gameplay items remain unported (staged, per D-020).

## Still open

- **RESOLVED (D-069): FoodData is ignored except as the eating-detection cursor.** Vanilla
  food-level increases act only as the tick that advances when the player successfully eats an
  item. `KinesisEvents.sleepQuality` and the saturation endurance bonus now read from the mod's
  own fuel pools (`Nutrition`), so the vanilla hunger bar is decorative and does not drive any
  ImmersiveHealth mechanic. The decision makes the mod's nutrition system the single source of
  truth and avoids the double-accounting bug where vanilla hunger would silently disagree with
  the mod's tanks. Decided, not deferred.
- **Malnutrition syndromes: wired for three, data-only for the rest (D-044).** Muscle
  weakness, metabolic depression and anaemia/hypoxia now aggregate their causes as a
  syndrome entity and express as WEAKNESS/SLOWNESS (D-044, slider
  `micronutrientSymptomStrength`). B1 and B12 neuropathy stay data-only — vanilla has no
  honest nerve-damage effect — and the remaining stores (calcium, zinc, iodine, vitamins
  A/C/D/E) stay display-data: rickets, goitre, scurvy and the rest are clinical-state
  work, not borrowed vanilla effects. Tier C is deferred to a disease model.
- **`LETHAL_DAMAGE_PER_TICK` rate needs a balance pass.** `0.005` is applied to all six
  regions, so aggregate damage is ~`0.03` HP/tick and the comment claiming `0.005` across
  20 HP is wrong.
- **Micronutrient figures cover the vanilla table** for the original trace nutrients plus
  vitamin C (D-039), vitamin A (D-040), vitamin D and vitamin E (D-041) and the six minerals
  (D-042) — the placeholder era is over, every row on both nutrient pages resolves to a real
  store. Vitamin D is mostly an outdoor mechanic, not a food column (salmon pair only); vitamin
  E is berries-only; iodine is flagged like E — sea fish and egg only — so a fish-free diet
  reads deficient in E and iodine by design until Farmer's Delight / butchery datapack food
  lands. Calcium is the hard mineral: no vanilla serving clears a 20% onset, so its deficiency
  lights early and the datapack channel (dairy, bones, greens) is the intended fix.
- **Sunlight D is integration-only.** The day/open-sky/not-raining credit lives in
  `NutritionEvents` and needs a live Level, so it is documented rather than JUnit-tested.
- **No GUI texture of our own.** The panel is drawn by hand pending art.
- Healing subtask stays unchecked — the wound gate was deliberately declined, and ticking it
  is a user call.

## Disease model — symptom applier, panel readout, water-borne pair (this session, D-048)

- **1A — one symptom applier.** `DiseaseEvents` is now the only place a syndrome becomes a mob
  effect. `DiseaseEngine.seededSyndromes` was added and `syndromes()` composes seeded + deficiency
  through one sink; `NutritionEvents` lost its duplicate deficiency pass and helpers. Two enable
  gates so `enableNutrition` and `enableDiseases` are independent. Config gained `ENABLE_DISEASES`
  and `DISEASE_SYMPTOM_STRENGTH`. Seeded progression runs even at symptom strength 0.
- **2B — panel derives from the model.** `BloodPanel` carries a `Map<String,Double>` of active
  syndromes (keyed by id, not `Syndrome`, to avoid the `sim` <-> `sim.disease` package cycle) on
  both NBT and buffer codec paths; `BloodTakingNeedleItem` reads it from the engine at draw time;
  `ScanReading` maps SEPSIS / RESPIRATORY / MUSCULOSKELETAL to panel flags. Placeholder lie-mappings
  (`atrophy -> Benigntumor`, `terminal -> upper-respiratory`) were deleted.
- **Water-borne pair.** `Cholera` and `Dysentery` are `Cause.BACTERIAL` seeded diseases that accept
  `Exposure.Kind.CONTAMINATED_DRINK`, are systemic (null region), and present different syndrome
  signatures. `Exposure.contaminatedDrink(...)` added; `DiseaseEvents.exposeContaminatedDrink`
  wired into both drink paths. Exposure emission is deliberately decoupled from the nausea roll —
  the disease's own seed chance is the gate (see D-048 for why the coupled first cut was reverted).
- Tests: **219 total, 0 failures** (+4 for the water-borne pair; `registryPartitions` updated 3 -> 5
  seeded). `./gradlew compileJava test` green.
- **Still open in this slice:** the panel does not yet surface GASTROINTESTINAL / HAEMORRHAGIC /
  METABOLIC_DEPRESSION as flag rows; per-exposure seed chances are untested balance; a sip vs a full
  charge both carry magnitude 1.0 (no dose); no amoebic/`PARASITIC` exemplar.

## Hospital machine screens (this session, D-056)

- **Completes D-054's "for all items" owed list.** The five machine screens now port as plates +
  real slot inventories: `extract` (7 slots), `thickenergui` (4), `purify` (16), `tube` (8),
  `chairbox` (25). Earlier in the list: boxes (D-053), board (D-054), and the pre-existing
  `scan`/`nutrient` plates.
- **New content:** `VanillaContainerBlock`/`VanillaContainerBlockEntity` (container shell for the
  three vanilla-model machines), `MenuTypes` + five registrations.
- **New client:** `client/menu/{ContainerMenu,ContainerMenuFactory,MachineLayout,MachineLayouts,
  MenuSlot,GuardedSlot}` and `client/screens/{ContainerPlateScreen,MachineScreens}` — one menu class
  and one screen class parameterised by data, not five of each.
- **Registrations changed:** `ModBlockEntities.VANILLA_CONTAINER` added; `IH_CONTAINER` now serves
  the extractor + purifier box; `ModBlocks` routes thickener/holder/chair to `VanillaContainerBlock`
  and extractor/purifybox to `containerGeo`.
- **Deliberate omissions (recorded in D-056):** the extractor's progress lights and the thickener's
  tank sprite/level/capacity readouts — they read machine state (per-block `extracttime`, a
  `FLUID_HANDLER`) this mod does not model. The purifier's static "purifying" label IS ported. The
  implant chair is wired to its own menu (upstream never opened it — the block runs a sit procedure;
  recorded as a divergence). One item gate omitted: the thickener's protoplasm input slot (no
  protoplasm item exists here).
- Tests: **375 total, 0 failures** (+7: `MachineMenuLayoutTest` geometry x5, `MachineScreenResourcesTest`
  assets/label x2). `./gradlew compileJava test` green.
- **Still open:** the machine logic behind the omitted overlays (extraction timer, fluid tank) is a
  separate slice; the three vanilla-model machines' drop-on-break behaviour should be confirmed in a
  live world.

## 2026-10-20 — recipe-derived nutrition for Farmer's Delight + Butchery (D-075)
- New `nutrition.MealDeriver` (pure) + `nutrition.DerivedNutrition` (runtime): cooked/assembled foods
  derive their nutrition row from recipe ingredients; meals divide by servings; vitamin C ×0.7 when
  heat-processed; one unmodelled column or dataless food ingredient voids honestly. Wired at
  `AddReloadListenerEvent` (manager + registry access rebind, cache drop).
- Built-in substrate rows: FD crops/dough/bacon/cuts/milk/broth + pie and cake slices (block-cut, no
  recipe); Butchery offal/minces/sausages full rows + exotics as macro-only analogues; vanilla
  mushrooms + pufferfish added (they are recipe ingredients with no row).
- `Values` gained a `derived` flag; tooltip marks derived rows; precedence datapack > table > derived.
- Tests: **581 total, 0 failures** (+9 `MealDeriverTest`). `./gradlew compileJava test` green.
- **Still open:** live-run validation (food eat + tooltip in a world with FD/Butchery installed);
  drink-path items (FD juices, Butchery blood bottle) pass through DrinkEffects, not this table;
  Butchery cleaver output quantities (per-cut grams) are analogue-based, not per-cutbook.

## 2026-10-20 (2) — D-075a fixes from first live test
- Ingredient resolution derives RECURSIVELY (cooked intermediates in sandwiches), cycle-guarded per
  thread; lookup self-heals an unbound manager; FD pot type resolved from either recipe-type
  registry, both outcomes logged. Tests: 581, green.
- **Live verification still pending**: user to re-run world and check newest.log for
  "Recipe derivation bound..." / "Farmer's Delight cooking-pot recipes will derive nutrition." If
  tooltips still bare but both lines are present, suspect they ran a stale jar (deriver wasn't in
  the build they launched).

## 2026-10-20 (3) — D-075b/c: cutting board scanned, voiding edibles given rows, heat matrix
- Second live test: ten FD items bare. Fixed the causes, not symptoms:
  - `farmersdelight:cutting` recipes now scanned (feast slicing + meat carving are JSON; decompiled
    `CuttingBoardRecipe#getResultItem` returns the primary result, by-products correctly ignored).
  - Substrate rows for edibles that voided recipes: dried_kelp, kelp, raw chicken, cooked_mutton;
    FD ham (loot-modifier item — needs a hand row, derivation cannot see looting); honey_bottle
    upgraded macro-only → full measured row (it was voiding micros of every sweetened recipe).
  - Heat matrix (D-075c): thiamin ×0.8, folate ×0.7, vitamin A ×1.15 on cooking; C stays ×0.7;
    macros and minerals deliberately unscaled (per-serving concentration + broth retained).
- Tests: **585 total, 0 failures** (MealDeriverTest 13). `./gradlew compileJava test` green.
- **Live verification pending**: user re-runs world; newest.log should now also print
  "farmersdelight:cutting recipes will derive nutrition." Expected derivations: all feast servings,
  slices (kelp_roll_slice, smoked_ham, gleaming_salad...), rice_roll_medley_block chain, ham chain.


## 2026-10-21 (1) — D-076: eat-path fixed; meals now attributed by the Finish event
- User live report: eating moved neither macros nor micros. Root cause: the FoodData-cursor
  mechanism attributed meals to the main-hand item AFTER the stack was shrunk — last-unit/offhand
  meals credited nothing, silently.
- Replaced with LivingEntityUseItemEvent.Finish (same hook the drink path uses), non-foods and
  configured drinks gated out; cursor deleted from Nutrition (+2 NBT tests); hit-region health,
  composition deficit, micronutrient credit logic unchanged.
- Tests: **583 total, 0 failures**; build green.
- Live verification pending: eat a single FD serving (e.g. kelp_roll_slice, shepherds_pie item)
  and re-open the nutrient panel — macros/micros should now move; last-item-in-hand and offhand
  eating are finally covered. Panel shows a snapshot: reopen after eating.

## 2026-10-21 (2) — D-077: zombification (Core/IZ infection packet, 3-day course, antiserum cure)
- Zombification disease (severity = the incubation clock; presents day 1..3 through
  Weakness/Inflammation/Gastro/Neurological), seeded only by Core's committed packet
  (`PlayerInfectedEvent`, pathogen-config-gated); incubation from config (3 days default), IH and
  Core clocks pinned together.
- Cure loop: rotten flesh x3 -> powder -> powder + high-dose syringe + glass bottle -> Zombicide
  Antiserum Syringe (new TreatmentClass.ANTIDOTE). Antibiotics/antivirals are enforced no-ops; the
  serum cures the IH case AND Core's disease capability; terminal InfectionEvent cancelled for
  non-infectable bodies.
- Tests: 589 (+6 Zombification pins). LIVE VERIFICATION PENDING: (a) confirm the pathogen id IZ
  actually sends (default  default 'immersivehealth:infection' is Core's convenience ctor; check
  newest.log for the seed line); (b) full loop in world: bite -> 3-day ramp -> serum cures->
- Known open: Core's DISEASE capability provider-mod-id assumed 'immersivecore' (a wrong id would
  skip the cure() call silently - hasZombification cancellation is the safety net anyway).

## 2026-10-21 (3) — D-078: bottle doses metered, Core gate verified
- Refillable medications (BOTTLE/TUB/TUBE, typed) now spend `ContainerDoses` doses: 4 per
  container, empty = fail message + no delivery, tooltip shows n/4. Absent tag = full for
  medications, absent = 0 for the coagulant pipeline (both reads documented in ContainerDoses).
- `immersivecore` provider id verified (mods.toml + decompiled `get()` = ModList gate + resolve).
  `cureZombification` warns when an IH cure cannot resolve Core's `IDiseaseCapability`.
- Tests: 589 green (no new tests: ItemStack needs registry bootstrap in the test JVM, probe
  confirmed). Live: (a) a fresh bottle shows 4/4, each use delivers + decrements, at 0 it
  refuses; (b) antibiotic/antiviral bottle uses behave as before (own class semantics);
  (c) watch the log for the Core-IDiseaseCapability warning during a serum cure — expected only
  if the capability is genuinely absent (no IZ), not otherwise.
- Still open: radiation pipeline orphaned; enableTrauma knob unread; deferred features (arm
  fractures, surgery, sleep debt, micronutrient C-tier).

## 2026-10-28 — D-079: hemorrhage pacing (shock ladder + death); D-080: wash + plaster
- `sim.Hemorrhage` (pure): ATLS classes on blood volume lost (15/30/40%), damage rates as
  args, defaults as constants. `BleedingEvents.shockSpend` runs every tick, spends
  chest+head at the class rate, kills through `Injury#isDead` + vanilla `hurt`. Bleed rate
  0.03 → 0.0012 L/tick (Class II ~30 s, III ~60 s, IV ~83 s, drain ~3.5 min, untreated).
  The ladder reads total body water deficit → severe dehydration also climbs it (intended;
  documented in the class javadoc).
- Wash: `BloodiedBandageItem.useOn` at a wash station (tag `immersivehealth:wash_stations`
  with 52 refurb_furniture sink/bath ids + water cauldrons + any water-fluid block) →
  shrink 1 bloodied, drop 1 clean bandage. Drop-in-water detection deliberately not done
  (ambiguity + noise); right-click is the gesture.
- Plaster: `Dressing.PLASTER`, 0.3 absorbency, consumed on use, recipe paper+2 string→3,
  16×16 texture generated, model/lang/recipe/tag in. Dressings no longer refuse deep
  wounds — they absorb up to capacity and the rest bleeds through (pinned tests enforced
  this; the refusal was wrong, the read side already knew it).
- Stacks: bandage/bloodied/tourniquet/plaster → 16.
- Tests: 596 green (7 new HemorrhageTest pins; 2 WoundCare pins restored to contract).
- Live checks for the user: (a) existing config still has bleedRateLitresPerTick=0.03 —
  edit it to 0.0012 or delete the line to get the new default; (b) gunshot → panel shows
  the class climb, death near Class IV ~85 s untreated; (c) wash a bandage at a sink/
  cauldron; (d) plaster on a scrape, on a deep wound (should apply, keep bleeding through).
- Still open: radiation pipeline orphaned; enableTrauma knob unread; deferred features
  (arm fractures, surgery, sleep debt, micronutrient C-tier).

## 2026-10-28 — D-081 Phase 1: two-pool limb damage (flesh vs skeletal) — COMPLETE
- Pools: flesh HEAD 10 / CHEST 15 / limbs 8×4 (=57); bone HEAD 6 / CHEST 8 / limbs 6×4
  (=38). Health bar proportional (BodyMirror). `DamageProfile.boneScale` splits hits
  (mob melee 0.1 = the zombie rule; fall 0.7; explosion 0.9; burn 0).
- Fracture = bone 0 (any region, incl. ribs/skull — not lethal alone). Maim = limb flesh
  0 + intact bone (derived; mutually exclusive with fracture). Skull exception: one blow
  ≥ 2/3 skull bone kills via Result.isLethal (event layer kills; isDead stays flesh-
  derived). Tourniquet necrosis maims.
- BoneStress (crack deepens 2%/use × 0.2 pool; fracture compounds 5%/use: +0.3 bleed,
  half callus) + BoneStressEvents (swing → arm; sprint → legs, 1 roll/leg/20 ticks) +
  config knobs. BoneHealing: vitals heal unsplinted at 0.25×; unite restores BONE only
  (return = flesh contribution = mirror-sync signal, NOT a union signal).
- Snapshot/codec carry bone fields; FracturePenalties charges maimed legs full unsplinted.
- Tests: 605 green. New bone-path + skull pins, BoneStressTest ×6; all old 20-HP pins
  rewritten (severity math now pool-fraction-derived).
- Live checks for the user: (a) zombie hits drain little and do NOT fracture; (b) two
  chest hits no longer kill (~15 flesh pool, proportional bar); (c) long fall fractures
  legs (boneScale 0.7); (d) splint a leg fracture → it heals; skull/ribs heal slowly
  unsplinted; (e) sprint/swing long enough on a cracked bone and it may deepen.
- Next: Phase 2 = register IH as Core ILoadProvider (full inv + armor weight), stress
  accumulator. Phase 3 = arm enforcement (held-item drop, EntityItemPickupEvent cancel,
  ParCool TryToStart cancel) — verify Carry On jar first. Core-side gate extension is a
  separate-repo follow-up.
