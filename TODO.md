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
- [x] NBT round-trip actually verified — 18 JUnit tests in `src/test`, all passing. **Caught a real save-breaking bug** (see D-013 / regional-damage-pipeline).
- [ ] `PlayerLoggedOutEvent` clears per-player maps — still open, but low value: `Injury` is a capability on the player, so it dies with the player and cannot leak. Verify then delete or implement.
- [ ] Injury Data Model — `BodyRegion` enum exists with exactly 6 regions and carries its own health share [[features/injury-data-model]]
- [ ] Injury Data Model — `Injury` capability holds per-region `(current, max, fracture, woundFlags)` and is registered + attached to `Player` [[features/injury-data-model]]
- [ ] Injury Data Model — NBT round-trips (serialize -> deserialize -> identical values) [[features/injury-data-model]]
- [ ] Injury Data Model — `PlayerEvent.Clone` copies state on death; `PlayerLoggedOutEvent` clears per-player maps [[features/injury-data-model]]
- [ ] Injury Data Model — Gated behind `enableInjuries` in `IHConfig` [[features/injury-data-model]]
- [ ] Injury Data Model — Dead `physiology/kinesis/**` scaffolding deleted; `StaminaHandler`/`EnduranceHandler` reduced to plain value holders or replaced [[features/injury-data-model]]
- [ ] Injury Data Model — `KinesisModifiers` stops claiming a single seam is sufficient [[features/injury-data-model]]

## core feature
- [x] Damage routing cascade (item class -> damage tag -> msgId -> config) — tag rung limited to environment only, 1.20.1 has no weapon tags (D-015)
- [ ] Regional Damage Pipeline — All damage to a player is intercepted at `LivingHurtEvent`, routed into a `BodyRegion`, and vanilla is neutralised [[features/regional-damage-pipeline]]
- [ ] Regional Damage Pipeline — Hit location resolved by raycast from attacker to victim, with a fallback for non-positional sources [[features/regional-damage-pipeline]]
- [ ] Regional Damage Pipeline — `setHealth`/`heal` write-back produces the aggregate so the vanilla bar reads `sum(region health)` [[features/regional-damage-pipeline]]
- [x] Regional Damage Pipeline — Vital region at 0 -> death; non-vital at 0 -> fracture, not death [[features/regional-damage-pipeline]]
- [ ] Regional Damage Pipeline — Projectile and indirect sources raycast from the projectile, not the shooter [[features/regional-damage-pipeline]]

## features
- [ ] Atmosphere, Acclimatization & Decompression — Air quality as a per-location function of altitude, replacing vanilla's flat model [[features/atmosphere-and-acclimatization]]
- [ ] Atmosphere, Acclimatization & Decompression — Oxygen partial pressure falls with altitude; hypoxia effects above a threshold [[features/atmosphere-and-acclimatization]]
- [ ] Atmosphere, Acclimatization & Decompression — Acclimatization: per-player state that raises the tolerated ceiling over days [[features/atmosphere-and-acclimatization]]
- [ ] Atmosphere, Acclimatization & Decompression — Nitrogen sickness / decompression sickness from ascent rate, with a decompression timer [[features/atmosphere-and-acclimatization]]
- [ ] Atmosphere, Acclimatization & Decompression — Works standalone; soft-compatible with Pollution of the Realms when present [[features/atmosphere-and-acclimatization]]
- [ ] Hospital Content (Health & Disease absorption) — Absorb the static + animated Health and Disease block/item assets with an MIT credit line [[features/hospital-content]]
- [ ] Hospital Content (Health & Disease absorption) — Reimplement its nutrition, disease and treatment mechanics against the six-region body [[features/hospital-content]]
- [ ] Hospital Content (Health & Disease absorption) — Wire the surgery/examination blocks to the new sim instead of vanilla health [[features/hospital-content]]
- [ ] Hospital Content (Health & Disease absorption) — Every content block and item is individually removable — see Modularity [[features/hospital-content]]
- [ ] Hospital Content (Health & Disease absorption) — GeckoLib adopted as a dependency (approved) for the animated assets [[features/hospital-content]]
- [ ] Hospital Content (Health & Disease absorption) — `JEDIGD` + MCreator MIT notice and CREDITS entry in this repo [[features/hospital-content]]
- [ ] Hospital Content (Health & Disease absorption) — Core sim package contains no reference to any block, item or screen [[features/hospital-content]]
- [ ] Injury Types & Bleeding — Damage source -> injury profile routing table, data-driven [[features/injury-types-and-bleeding]]
- [ ] Injury Types & Bleeding — Cut / puncture / blunt / burn / fall-sprain / internal wound types [[features/injury-types-and-bleeding]]
- [ ] Injury Types & Bleeding — External bleeding: per-wound bleed rate, escalating severity [[features/injury-types-and-bleeding]]
- [ ] Injury Types & Bleeding — Internal bleeding: no visible wound, presents only as escalating symptoms [[features/injury-types-and-bleeding]]
- [ ] Injury Types & Bleeding — Medical items: bandage, clotting agent, tourniquet (bleeding) + splint (fracture) [[features/injury-types-and-bleeding]]
- [ ] Injury Types & Bleeding — Fracture from falls and explosions; sprain as a non-zero limb wound flag [[features/injury-types-and-bleeding]]
- [ ] Injury Types & Bleeding — Fracture healing is slow and real-world shaped, not a timer [[features/injury-types-and-bleeding]]
- [ ] Nutrition & Real Healing — Nutrition is a draining tank with its own capability, not a stateless read of vanilla `FoodData` [[features/nutrition-and-healing]]
- [ ] Nutrition & Real Healing — Protein / carbohydrate / fat tracked separately per food item [[features/nutrition-and-healing]]
- [ ] Nutrition & Real Healing — All vanilla healing neutralised via flat LivingHealEvent cancel (D-007) [[features/nutrition-and-healing]]
- [ ] Nutrition & Real Healing — Healing is time-based and gated on available protein, applied to individual regions [[features/nutrition-and-healing]]
- [ ] Nutrition & Real Healing — Nutrition values data-driven via datapack, with a config table as the default/fallback [[features/nutrition-and-healing]]
- [ ] Nutrition & Real Healing — Vanilla `FoodData` no longer authoritative; decide and document whether it mirrors or is ignored [[features/nutrition-and-healing]]
- [ ] Physical Development (Musculature, Skeleton, Age) — `Musculature` capability, per-group: `ARMS`, `LEGS`, `CORE` — conditioning + fatigue, not a scalar [[features/physical-development]]
- [ ] Physical Development (Musculature, Skeleton, Age) — `Skeleton` capability: bone density, matures with age, gates fracture chance [[features/physical-development]]
- [ ] Physical Development (Musculature, Skeleton, Age) — Age is **config-driven, not a capability** (no in-game aging unless explicitly requested later) [[features/physical-development]]
- [ ] Physical Development (Musculature, Skeleton, Age) — Exercising grows the muscle group actually used, and raises injury resistance [[features/physical-development]]
- [ ] Physical Development (Musculature, Skeleton, Age) — Musculature feeds BOTH stamina drain efficiency and melee attack damage [[features/physical-development]]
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

## Tasks
- Scratch todos live here (promote real work into a phase)
- REPAIR: steward repo_path is misspelled `ImmersiveHealtlh`, that dir does not exist; no local `.steward/` can materialise
- REPAIR: Steward daemon has no phase-update endpoint (POST/GET only) — the foundation DoD still reads "survives death/clone", which D-006 reversed. Corrected text lives in `roadmap.md` until the endpoint exists.
- **DECISION NEEDED (blocking):** region health shares total 40 HP, not 20 — the health bar is wrong until this is fixed. See D-013 for options A/B/C.
- DECISION NEEDED: confirm the "legs capped at 4/8" reading recorded in `features/injury-data-model`
- DECISION NEEDED: does absorbed damage leave a visible contusion, or is absorption fully silent? (cheap either way — config toggle)
- DECISION NEEDED: does golden-apple absorption buff survive? (it is not healing, so `LivingHealEvent` does not touch it)
- DECISION NEEDED: which Psychological Trauma effects actually land — the 5th (combat penalty) is excluded by default
