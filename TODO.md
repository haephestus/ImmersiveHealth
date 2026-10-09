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
- [ ] `PlayerLoggedOutEvent` clears per-player maps — still open, but low value: `Injury` is a capability on the player, so it dies with the player and cannot leak. Verify then delete or implement.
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
- [ ] Regional Damage Pipeline — `setHealth`/`heal` write-back produces the aggregate so the vanilla bar reads `sum(region health)` — damage path done via `syncAggregate`; the *heal* half needs a tick loop that does not exist yet [[features/regional-damage-pipeline]]
- [x] Regional Damage Pipeline — Vital region at 0 -> death; non-vital at 0 -> fracture, not death [[features/regional-damage-pipeline]]
- [x] Regional Damage Pipeline — Projectile and indirect sources raycast from the projectile, not the shooter [[features/regional-damage-pipeline]]
- [x] Regional Damage Pipeline — `IS_FREEZING` stacks into `FROSTBITE` through a persisted per-region cold accumulator [[features/regional-damage-pipeline]]
- [x] Regional Damage Pipeline — `IS_LIGHTNING` applies burn + neurological in one hit (`DamageProfile` carries a wound set) [[features/regional-damage-pipeline]]

## features
- [x] Nutrition & Real Healing — Nutrition is a draining tank with its own capability, not a stateless read of vanilla `FoodData` [[features/nutrition-and-healing]] — `Nutrition` + `NutritionProvider`, registered/attached; the transient `lastFoodLevel` intake cursor lives on the capability, so there is no per-player static map to leak
- [ ] Nutrition & Real Healing — Protein / carbohydrate / fat tracked separately per food item [[features/nutrition-and-healing]] — `NutritionValues` ships a built-in table keyed by namespaced item id; the **datapack override is not built**, so still open
- [ ] Nutrition & Real Healing — Healing is time-based and gated on available protein, applied to individual regions [[features/nutrition-and-healing]] — protein-gated per-region repair lands (now `sim/TissueRepair`: pure, no Player, under JUnit) and protein is *spent*, not merely checked; wounds now CLOSE when a region reaches full health, and the rate lives in IHConfig. The only remaining reason it reads open is that repair does not require a wound — now recorded as a deliberate non-requirement rather than a gap, because gating on wounds makes every `DamageProfile.NONE` source (starvation, drowning, poison, magic, freezing below frostbite, `NONE` config overrides) a PERMANENT HP deficit. See D-018. Whether to tick this is the user's call.
- [ ] Nutrition & Real Healing — Nutrition values data-driven via datapack, with a config table as the default/fallback [[features/nutrition-and-healing]] — default table exists, `SimpleJsonResourceReloadListener` does not
- [ ] Atmosphere, Acclimatization & Decompression — Air quality as a per-location function of altitude, replacing vanilla's flat model [[features/atmosphere-and-acclimatization]]
- [ ] Atmosphere, Acclimatization & Decompression — Oxygen partial pressure falls with altitude; hypoxia effects above a threshold [[features/atmosphere-and-acclimatization]]
- [ ] Atmosphere, Acclimatization & Decompression — Acclimatization: per-player state that raises the tolerated ceiling over days [[features/atmosphere-and-acclimatization]]
- [ ] Atmosphere, Acclimatization & Decompression — Nitrogen sickness / decompression sickness from ascent rate, with a decompression timer [[features/atmosphere-and-acclimatization]]
- [ ] Atmosphere, Acclimatization & Decompression — Works standalone; soft-compatible with Pollution of the Realms when present [[features/atmosphere-and-acclimatization]]
- [x] Energy & Fatigue — **Stamina** is the fast anaerobic pool (glucose-fed): explosive work only, and it is what [[features/energy-and-fatigue]]
- [x] Energy & Fatigue — **Endurance** is the slow aerobic reserve (fat-fed, beta-oxidation): carries sub-maximal [[features/energy-and-fatigue]]
- [x] Energy & Fatigue — **Speed is the readout of which fuel is active**, not a potion icon: [[features/energy-and-fatigue]]
- [x] Energy & Fatigue — **Recovery is additive, never gated.** Stamina regens from rest **+ water + glucose**; [[features/energy-and-fatigue]]
- [x] Energy & Fatigue — **Central `Fatigue`** is its own body-wide system: a debuff that accumulates from sleep [[features/energy-and-fatigue]]
- [x] Energy & Fatigue — `Musculature` per-group conditioning trains by use and decays by disuse; **running reads [[features/energy-and-fatigue]]
- [x] Energy & Fatigue — One shared drain helper replaces the three `drainStaminaThenEndurance` copies [[features/energy-and-fatigue]]
- [ ] Hospital Content (Health & Disease absorption) — Absorb the static + animated Health and Disease block/item assets with an MIT credit line [[features/hospital-content]]
- [ ] Hospital Content (Health & Disease absorption) — Reimplement its nutrition, disease and treatment mechanics against the six-region body [[features/hospital-content]]
- [ ] Hospital Content (Health & Disease absorption) — Wire the surgery/examination blocks to the new sim instead of vanilla health [[features/hospital-content]]
- [ ] Hospital Content (Health & Disease absorption) — Every content block and item is individually removable — see Modularity [[features/hospital-content]]
- [ ] Hospital Content (Health & Disease absorption) — GeckoLib adopted as a dependency (approved) for the animated assets [[features/hospital-content]]
- [ ] Hospital Content (Health & Disease absorption) — `JEDIGD` + MCreator MIT notice and CREDITS entry in this repo [[features/hospital-content]]
- [ ] Hospital Content (Health & Disease absorption) — Core sim package contains no reference to any block, item or screen [[features/hospital-content]]
- [x] Hydration & Thirst — **Hydration is total body water** (ICF + ECF + plasma): slow, and homeostatic — loss slows [[features/hydration-and-thirst]]
- [x] Hydration & Thirst — **Thirst is its own fast, small pool** — a separate reservoir from hydration. Drinking fills [[features/hydration-and-thirst]]
- [x] Hydration & Thirst — **Hydration deficit drives the thirst signal** (rising osmolality), tempered by the fast [[features/hydration-and-thirst]]
- [x] Hydration & Thirst — **Rest does not cure thirst at all.** Nothing but drinking moves it. [[features/hydration-and-thirst]]
- [ ] Hydration & Thirst — Absorption into hydration is hydration/osmolality-driven. **Electrolyte (sodium/potassium) [[features/hydration-and-thirst]]
- [x] Hydration & Thirst — The HUD shows the fast pool / drive; the reservoir belongs on the nutrition panel `MOISTURE` [[features/hydration-and-thirst]]
- [ ] Injury Types & Bleeding — Damage source -> injury profile routing table, data-driven [[features/injury-types-and-bleeding]]
- [ ] Injury Types & Bleeding — Cut / puncture / blunt / burn / fall-sprain / internal wound types [[features/injury-types-and-bleeding]]
- [ ] Injury Types & Bleeding — External bleeding: per-wound bleed rate, escalating severity [[features/injury-types-and-bleeding]]
- [ ] Injury Types & Bleeding — Internal bleeding: no visible wound, presents only as escalating symptoms [[features/injury-types-and-bleeding]]
- [ ] Injury Types & Bleeding — Medical items: bandage, clotting agent, tourniquet (bleeding) + splint (fracture) [[features/injury-types-and-bleeding]]
- [ ] Injury Types & Bleeding — Fracture from falls and explosions; sprain as a non-zero limb wound flag [[features/injury-types-and-bleeding]]
- [ ] Injury Types & Bleeding — Fracture healing is slow and real-world shaped, not a timer [[features/injury-types-and-bleeding]]
- [x] Nutrition & Real Healing — Nutrition is a draining tank with its own capability, not a stateless read of vanilla `FoodData` [[features/nutrition-and-healing]]
- [ ] Nutrition & Real Healing — Protein / carbohydrate / fat tracked separately per food item [[features/nutrition-and-healing]]
- [x] Nutrition & Real Healing — All vanilla healing neutralised via flat LivingHealEvent cancel (D-007) [[features/nutrition-and-healing]]
- [ ] Nutrition & Real Healing — Healing is time-based and gated on available protein, applied to individual regions [[features/nutrition-and-healing]]
- [ ] Nutrition & Real Healing — Nutrition values data-driven via datapack, with a config table as the default/fallback [[features/nutrition-and-healing]]
- [ ] Nutrition & Real Healing — Vanilla `FoodData` no longer authoritative; decide and document whether it mirrors or is ignored [[features/nutrition-and-healing]]
- [ ] Nutrition & Real Healing — Sodium is two-sided: a floor (hyponatraemia) and a toxicity ceiling (hypernatraemia), not the deficiency-only ramp (D-031) [[features/nutrition-and-healing]]
- [ ] Nutrition & Real Healing — Dietary fibre is a rolling intake average against a target, never a body store (D-032) [[features/nutrition-and-healing]]
- [ ] Nutrition & Real Healing — Fibre falls back to tag-derived category defaults for foods with no table row, marked estimated so D-026's contract holds [[features/nutrition-and-healing]]
- [ ] Nutrition & Real Healing — Every panel row maps onto a clinical 0-100 scale via a per-row safe floor and safe ceiling, so a full store never renders as excess (D-030) [[features/nutrition-and-healing]]
- [ ] Nutrition & Real Healing — The nutrition panel is two tabbed pages — bulk nutrition and trace elements — keeping the Health & Disease 1:1 layout [[features/nutrition-and-healing]]
- [ ] Nutrition & Real Healing — Radiation reads as tiers on the alienation gauge and muscle wasting on the protein row's tooltip; neither occupies a bar (D-033) [[features/nutrition-and-healing]]
- [ ] Nutrition & Real Healing — A row's bar goes red above its ceiling only when that nutrient is genuinely toxic in excess, so water-soluble vitamins stay white when full [[features/nutrition-and-healing]]
- [x] Physical Development (Musculature, Skeleton, Age) — `Musculature` capability, per-group: `CHEST`, `LEGS`, `CORE`, `ARMS` — **conditioning + [[features/physical-development]]
- [ ] Physical Development (Musculature, Skeleton, Age) — `Skeleton` capability: bone density, matures with age, gates fracture chance [[features/physical-development]]
- [ ] Physical Development (Musculature, Skeleton, Age) — Age is **config-driven, not a capability** (no in-game aging unless explicitly requested later) [[features/physical-development]]
- [ ] Physical Development (Musculature, Skeleton, Age) — Exercising grows the muscle group actually used, and raises injury resistance [[features/physical-development]]
- [ ] Physical Development (Musculature, Skeleton, Age) — Musculature feeds BOTH stamina drain efficiency and melee attack damage [[features/physical-development]]
- [x] Physical Development (Musculature, Skeleton, Age) — Running endurance scales with `CHEST` + `LEGS` conditioning, per [[features/energy-and-fatigue]] [[features/physical-development]]
- [ ] Physical Development (Musculature, Skeleton, Age) — `CombatEvents` coupling becomes bidirectional (currently it only ever reduces damage) [[features/physical-development]]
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
- REPAIR: Steward `repo_path` is misspelled `ImmersiveHeatlh` in project metadata. The
  directory now exists (materialized 2026-10-09) and holds a *second, partial* vault: a
  template-stub `decisions.md`, only the three settled specs (energy-and-fatigue,
  hydration-and-thirst, physical-development), and a daemon-derived `todo.md`. The real vault
  is this repo's `.steward/` (11 specs + the full D-001…D-050 decisions). Until `repo_path` is
  corrected and a disk→DB sync run, the daemon's DB does not know the eight legacy specs or the
  decision history, so Steward's plan is derived from a 3-feature view. Needs a user call: fix
  the path and migrate, or keep the daemon vault separate.
- REPAIR: no phase-update endpoint exists (POST/GET only), so the stored `foundation` DoD
  still reads "survives death/clone", which D-006 reversed. Corrected text lives in
  `roadmap.md` until the endpoint exists.
- DECISION NEEDED: confirm the "legs capped at 4/8" reading recorded in `features/injury-data-model`
- DECISION NEEDED: does absorbed damage leave a visible contusion, or is absorption fully silent? (cheap either way — config toggle)
- DECISION NEEDED: does golden-apple absorption buff survive? (it is not healing, so `LivingHealEvent` does not touch it)
- DECISION NEEDED: the blood panel shows Nutrition COMPOSITION, not blood volume (**D-019**). Blood volume is unmodelled, so the blood-taking needle has NO cost — it yields a sample for free. If volume is wanted it is a new capability field and its own decision, and the needle changes then. The panel composition must be a sim-side value object with no Item/Block refs so the Phase 4 HUD renders the same thing.
- REPAIR: hospital-content's layering DoD greps the `sim` package only, which is the wrong boundary — core physiology is in `capabilities/`, `nutrition/`, `physiology/`, `damage/`, `events/` and `sim`. See D-023.
- DECISION NEEDED: should nutrition have a downside at all? `isProteinDeficient`, `isCarbohydrateDepleted` and `isFatDepleted` have ZERO callers — the tank drains to zero and sits there. Nothing starves you, nothing slows you, no symptoms. Until that is answered D-008 passes trivially, because there is no nutrition-side failure mode to spiral into. See D-024.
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

- **FoodData mirror-vs-ignore is undecided.** Vanilla food-level increases currently act as
  the intake trigger, but D-023 still records the panel data source as gated on this.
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
